-- More friends: names that can be found, requests, blocking, privacy, messages, trades, parties of up to four,
-- duels and the results of the daily contests. Everything from before stays as it is, so older games keep working.
--
-- Two rules hold for every function below. A blocked player learns nothing: for them the other one does not exist.
-- And what somebody hides is removed here and not in the game, so it never leaves the server.

-- ---- A public identity. The tag is the player ID: given to everybody, never changed. A handle is chosen, or not.

alter table game.player add column tag text;
update game.player set tag = game.new_code(8);
alter table game.player alter column tag set not null;
alter table game.player alter column tag set default game.new_code(8);
create unique index player_tag on game.player (tag);
alter table game.player add column handle text check (handle ~ '^[a-z][a-z0-9_]{2,15}$');
create unique index player_handle on game.player (handle text_pattern_ops);
alter table game.player add column handle_at timestamptz;
alter table game.player add column about text not null default '' check (char_length(about) <= 140);
alter table game.player add column sheet jsonb check (pg_column_size(sheet) <= 6000);
-- Who may find this player by name, see the profile, and see whether they are playing.
alter table game.player add column sees_name text not null default 'everyone' check (sees_name in ('everyone', 'nobody'));
alter table game.player add column sees_profile text not null default 'friends' check (sees_profile in ('everyone', 'friends', 'nobody'));
alter table game.player add column sees_presence text not null default 'friends' check (sees_presence in ('friends', 'nobody'));

create table game.friendship (
    player_a uuid not null references game.player on delete cascade,
    player_b uuid not null references game.player on delete cascade,
    since timestamptz not null default now(),
    primary key (player_a, player_b),
    check (player_a < player_b)
);
create index friendship_b on game.friendship (player_b);

create table game.friend_request (
    sender uuid not null references game.player on delete cascade,
    receiver uuid not null references game.player on delete cascade,
    note text not null default '' check (char_length(note) <= 80),
    sent_at timestamptz not null default now(),
    -- Somebody who said no is left alone for a while, and the sender does not learn it.
    declined_at timestamptz,
    primary key (sender, receiver),
    check (sender <> receiver)
);
create index friend_request_receiver on game.friend_request (receiver);

create table game.block (
    blocker uuid not null references game.player on delete cascade,
    blocked uuid not null references game.player on delete cascade,
    since timestamptz not null default now(),
    primary key (blocker, blocked)
);
create index block_blocked on game.block (blocked);

create table game.message (
    seq bigint generated always as identity primary key,
    id uuid not null unique,
    sender uuid not null references game.player on delete cascade,
    receiver uuid not null references game.player on delete cascade,
    text text not null check (char_length(text) between 1 and 280),
    sent_at timestamptz not null default now(),
    seen boolean not null default false
);
create index message_pair on game.message (least(sender, receiver), greatest(sender, receiver), seq);
create index message_unread on game.message (receiver, sender) where not seen;
create index message_sender on game.message (sender);

-- For whoever runs the server. Nobody can read these through the game.
create table game.report (
    id uuid primary key,
    reporter uuid not null references game.player on delete cascade,
    reported uuid not null references game.player on delete cascade,
    reason text not null check (reason in ('insult', 'unwanted', 'name', 'other')),
    message text,
    sent_at timestamptz not null default now()
);
create index report_reporter on game.report (reporter);
create index report_reported on game.report (reported);

create table game.trade (
    id uuid primary key,
    sender uuid not null references game.player on delete cascade,
    receiver uuid not null references game.player on delete cascade,
    item text not null check (item ~ '^[a-z0-9._-]{1,60}$'),
    count integer not null check (count between 1 and 999),
    wants text not null check (wants ~ '^[a-z0-9._-]{1,60}$'),
    wanted integer not null check (wanted between 1 and 999),
    state text not null default 'open' check (state in ('open', 'done', 'declined', 'withdrawn')),
    created_at timestamptz not null default now(),
    changed_at timestamptz not null default now()
);
create index trade_sender on game.trade (sender, changed_at);
create index trade_receiver on game.trade (receiver, changed_at);

create table game.contest_entry (
    player_id uuid not null references game.player on delete cascade,
    day integer not null,
    kind text not null check (kind in ('fishing', 'tracking', 'words')),
    points integer not null check (points between 0 and 1000),
    entered_at timestamptz not null default now(),
    primary key (player_id, day, kind)
);

-- A party gathers first and then starts with whoever came.
alter table game.session add column gathering boolean not null default false;
create table game.session_call (
    session_id uuid not null references game.session on delete cascade,
    player_id uuid not null references game.player on delete cascade,
    primary key (session_id, player_id)
);
create index session_call_player on game.session_call (player_id);

-- How often somebody did something lately.
create table game.tally (
    player_id uuid not null references game.player on delete cascade,
    what text not null,
    since timestamptz not null default now(),
    count integer not null default 1,
    primary key (player_id, what)
);

-- A long code that somebody writes down, for the day when the only device is gone.
create table game.recovery (
    player_id uuid primary key references game.player on delete cascade,
    code_hash bytea not null unique,
    made_at timestamptz not null default now()
);

alter table game.friendship enable row level security;
alter table game.friend_request enable row level security;
alter table game.block enable row level security;
alter table game.message enable row level security;
alter table game.report enable row level security;
alter table game.trade enable row level security;
alter table game.contest_entry enable row level security;
alter table game.session_call enable row level security;
alter table game.tally enable row level security;
alter table game.recovery enable row level security;

-- ---- Small helpers

-- Counts one more, and stops with 'too_many' above the limit.
create function game.allow(p_player uuid, p_what text, p_limit int, p_window interval) returns void
language plpgsql security definer set search_path = '' as $$
declare v_count int;
begin
    insert into game.tally as t (player_id, what) values (p_player, p_what)
    on conflict (player_id, what) do update set
        count = case when t.since < now() - p_window then 1 else t.count + 1 end,
        since = case when t.since < now() - p_window then now() else t.since end
    returning count into v_count;
    if v_count > p_limit then raise exception 'too_many'; end if;
end $$;

create function game.friends(p_one uuid, p_other uuid) returns boolean
language sql stable security definer set search_path = '' as $$
    select exists (select 1 from game.friendship where player_a = least(p_one, p_other) and player_b = greatest(p_one, p_other))
$$;

-- One of the two has blocked the other.
create function game.apart(p_one uuid, p_other uuid) returns boolean
language sql stable security definer set search_path = '' as $$
    select exists (select 1 from game.block where (blocker = p_one and blocked = p_other) or (blocker = p_other and blocked = p_one))
$$;

-- What [p_viewer] may know about [p_player]. The card loses its place for somebody who hides when they play.
create function game.profile(p_player uuid, p_viewer uuid) returns jsonb
language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'id', p.id, 'name', p.name, 'tag', case when f.yes then p.tag end, 'handle', p.handle,
        'about', case when v.yes then p.about else '' end,
        'card', case when v.yes then case when f.yes and p.sees_presence = 'friends' then p.card else p.card - 'place' end end,
        'sheet', case when v.yes then case when f.yes and p.sees_presence = 'friends' then p.sheet else p.sheet - 'region' end end,
        'idle_seconds', case when f.yes and p.sees_presence = 'friends' then extract(epoch from now() - p.seen_at)::int end)
    from game.player p,
        lateral (select game.friends(p_player, p_viewer) as yes) f,
        lateral (select p.sees_profile = 'everyone' or (p.sees_profile = 'friends' and f.yes) as yes) v
    where p.id = p_player
$$;

create function game.befriend(p_one uuid, p_other uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    insert into game.friendship (player_a, player_b) values (least(p_one, p_other), greatest(p_one, p_other)) on conflict do nothing;
    delete from game.friend_request where (sender = p_one and receiver = p_other) or (sender = p_other and receiver = p_one);
end $$;

-- Whoever travels together is a friend as well.
insert into game.friendship (player_a, player_b) select least(player_a, player_b), greatest(player_a, player_b) from game.duo on conflict do nothing;
create function game.duo_makes_friends() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
    delete from game.block where (blocker = new.player_a and blocked = new.player_b) or (blocker = new.player_b and blocked = new.player_a);
    perform game.befriend(new.player_a, new.player_b);
    return new;
end $$;
create trigger duo_makes_friends after insert on game.duo for each row execute function game.duo_makes_friends();

-- ---- The own profile

create function public.handle_set(p_player uuid, p_secret text, p_handle text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_new text := lower(btrim(p_handle)); v_old game.player;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_old from game.player where id = p_player for update;
    if v_old.handle = v_new then return; end if;
    if v_new !~ '^[a-z][a-z0-9_]{2,15}$' or v_new in ('admin', 'administrator', 'moderator', 'support', 'system', 'tabiji', 'official', 'everyone', 'nobody') then raise exception 'bad_name'; end if;
    -- A name can be corrected within an hour. After that it stays for a month.
    if v_old.handle is not null and v_old.handle_at < now() - interval '1 hour' and v_old.handle_at > now() - interval '30 days' then raise exception 'too_soon'; end if;
    perform game.allow(p_player, 'handle', 10, interval '1 hour');
    begin
        update game.player set handle = v_new, handle_at = case when v_old.handle_at > now() - interval '1 hour' then v_old.handle_at else now() end where id = p_player;
    exception when unique_violation then
        raise exception 'name_taken';
    end;
end $$;

create function public.profile_set(p_player uuid, p_secret text, p_about text, p_name text, p_profile text, p_presence text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    update game.player set about = left(btrim(coalesce(p_about, '')), 140), sees_name = p_name, sees_profile = p_profile, sees_presence = p_presence where id = p_player;
end $$;

-- ---- Finding people

-- By the beginning of a handle, or by the whole tag. Whoever does not want to be found by name is only found by the tag.
create function public.people_find(p_player uuid, p_secret text, p_text text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_text text := btrim(coalesce(p_text, '')); v_tag text := upper(regexp_replace(v_text, '[^A-Za-z0-9]', '', 'g')); v_handle text := lower(ltrim(v_text, '@'));
begin
    perform game.authenticate(p_player, p_secret);
    perform game.allow(p_player, 'find', 40, interval '1 minute');
    return coalesce((select json_agg(game.profile(x.id, p_player) || jsonb_build_object('tag', case when x.tag = v_tag then x.tag end, 'relation', case
            when game.friends(x.id, p_player) then 'friend'
            when exists (select 1 from game.friend_request r where r.sender = p_player and r.receiver = x.id) then 'asked'
            when exists (select 1 from game.friend_request r where r.sender = x.id and r.receiver = p_player and r.declined_at is null) then 'asks'
            else 'none' end) order by x.handle)
        from (select p.id, p.tag, p.handle from game.player p
            where p.id <> p_player and not game.apart(p.id, p_player)
                and (p.tag = v_tag or (p.sees_name = 'everyone' and char_length(v_handle) >= 3 and v_handle ~ '^[a-z0-9_]+$' and p.handle like replace(v_handle, '_', '\_') || '%'))
            order by p.handle limit 12) x), '[]'::json);
end $$;

-- Asking somebody who asks as well makes both friends at once.
create function public.friend_ask(p_player uuid, p_secret text, p_to uuid, p_note text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if p_to = p_player then raise exception 'own_code'; end if;
    perform 1 from game.player where id in (p_player, p_to) order by id for update;
    if game.friends(p_player, p_to) then return; end if;
    -- To somebody who is blocked it looks like any other request.
    if not exists (select 1 from game.player where id = p_to) or game.apart(p_player, p_to) then return; end if;
    -- Asking twice is asking once, and after a no only once a week.
    if exists (select 1 from game.friend_request where sender = p_player and receiver = p_to and (declined_at is null or declined_at > now() - interval '7 days')) then return; end if;
    if (select count(*) from game.friendship where p_player in (player_a, player_b)) >= 60 then raise exception 'too_many'; end if;
    if exists (select 1 from game.friend_request where sender = p_to and receiver = p_player) then
        perform game.befriend(p_player, p_to);
        return;
    end if;
    if (select count(*) from game.friend_request where sender = p_player and declined_at is null) >= 20 then raise exception 'too_many'; end if;
    perform game.allow(p_player, 'ask', 30, interval '1 day');
    insert into game.friend_request (sender, receiver, note) values (p_player, p_to, left(btrim(coalesce(p_note, '')), 80))
    on conflict (sender, receiver) do update set note = excluded.note, sent_at = now(), declined_at = null;
end $$;

create function public.friend_reply(p_player uuid, p_secret text, p_from uuid, p_yes boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    perform 1 from game.friend_request where sender = p_from and receiver = p_player for update;
    if not found then return; end if;
    if p_yes then
        if (select count(*) from game.friendship where p_player in (player_a, player_b)) >= 60 then raise exception 'too_many'; end if;
        perform game.befriend(p_player, p_from);
    else
        update game.friend_request set declined_at = now() where sender = p_from and receiver = p_player;
    end if;
end $$;

create function game.part(p_one uuid, p_other uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    delete from game.friendship where player_a = least(p_one, p_other) and player_b = greatest(p_one, p_other);
    delete from game.friend_request where (sender = p_one and receiver = p_other) or (sender = p_other and receiver = p_one);
    delete from game.duo where (player_a = p_one and player_b = p_other) or (player_a = p_other and player_b = p_one);
    delete from game.session_call c using game.session s where s.id = c.session_id and ((s.created_by = p_one and c.player_id = p_other) or (s.created_by = p_other and c.player_id = p_one));
    update game.trade set state = 'withdrawn', changed_at = now() where state = 'open' and ((sender = p_one and receiver = p_other) or (sender = p_other and receiver = p_one));
end $$;

-- Ends the friendship, and with it travelling together. A request can be taken back in the same way.
create function public.friend_end(p_player uuid, p_secret text, p_other uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    perform game.part(p_player, p_other);
end $$;

create function public.person_block(p_player uuid, p_secret text, p_other uuid, p_on boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if p_other = p_player then raise exception 'not_allowed'; end if;
    if p_on then
        insert into game.block (blocker, blocked) select p_player, id from game.player where id = p_other on conflict do nothing;
        perform game.part(p_player, p_other);
        delete from game.message where (sender = p_other and receiver = p_player) and not seen;
    else
        delete from game.block where blocker = p_player and blocked = p_other;
    end if;
end $$;

create function public.person_report(p_player uuid, p_secret text, p_report uuid, p_other uuid, p_reason text, p_message uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if exists (select 1 from game.report where id = p_report) then return; end if;
    perform game.allow(p_player, 'report', 10, interval '1 day');
    insert into game.report (id, reporter, reported, reason, message)
    values (p_report, p_player, p_other, p_reason, (select text from game.message where id = p_message and sender = p_other and receiver = p_player));
end $$;

-- ---- Messages, only between friends

create function public.message_send(p_player uuid, p_secret text, p_message uuid, p_to uuid, p_text text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if exists (select 1 from game.message where id = p_message) then return; end if;
    if not game.friends(p_player, p_to) then raise exception 'no_friend'; end if;
    if btrim(coalesce(p_text, '')) = '' then return; end if;
    perform game.allow(p_player, 'message', 20, interval '1 minute');
    perform game.allow(p_player, 'messages', 600, interval '1 day');
    insert into game.message (id, sender, receiver, text) values (p_message, p_player, p_to, left(btrim(p_text), 280));
    -- The newest two hundred stay, for three months.
    delete from game.message m where least(m.sender, m.receiver) = least(p_player, p_to) and greatest(m.sender, m.receiver) = greatest(p_player, p_to)
        and (m.sent_at < now() - interval '90 days' or m.seq < (select min(seq) from (select seq from game.message n
            where least(n.sender, n.receiver) = least(p_player, p_to) and greatest(n.sender, n.receiver) = greatest(p_player, p_to) order by seq desc limit 200) x));
end $$;

create function public.messages_get(p_player uuid, p_secret text, p_with uuid, p_after bigint) returns json
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if not game.friends(p_player, p_with) then raise exception 'no_friend'; end if;
    update game.message set seen = true where receiver = p_player and sender = p_with and not seen;
    return coalesce((select json_agg(json_build_object('seq', seq, 'id', id, 'mine', sender = p_player, 'text', text, 'ago_seconds', extract(epoch from now() - sent_at)::int) order by seq)
        from game.message where least(sender, receiver) = least(p_player, p_with) and greatest(sender, receiver) = greatest(p_player, p_with) and seq > p_after), '[]'::json);
end $$;

-- ---- Gifts to any friend, and trades

create function public.gift_give(p_player uuid, p_secret text, p_gift uuid, p_to uuid, p_item text, p_count int, p_note text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if exists (select 1 from game.gift where id = p_gift and sender = p_player) then return; end if;
    if not game.friends(p_player, p_to) then raise exception 'no_friend'; end if;
    if (select count(*) from game.gift where sender = p_player and taken_at is null) >= 40 then raise exception 'too_many'; end if;
    insert into game.gift (id, sender, receiver, item, count, note) values (p_gift, p_player, p_to, p_item, p_count, left(coalesce(p_note, ''), 80));
end $$;

create function public.trade_offer(p_player uuid, p_secret text, p_trade uuid, p_to uuid, p_item text, p_count int, p_wants text, p_wanted int) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if exists (select 1 from game.trade where id = p_trade) then return; end if;
    if not game.friends(p_player, p_to) then raise exception 'no_friend'; end if;
    if (select count(*) from game.trade where sender = p_player and state = 'open') >= 10 then raise exception 'too_many'; end if;
    perform game.allow(p_player, 'trade', 60, interval '1 day');
    insert into game.trade (id, sender, receiver, item, count, wants, wanted) values (p_trade, p_player, p_to, p_item, p_count, p_wants, p_wanted);
end $$;

-- The receiver can take it or not, the sender can withdraw it. Whatever comes first counts, and everybody is told what it was.
create function public.trade_end(p_player uuid, p_secret text, p_trade uuid, p_state text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_trade game.trade;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_trade from game.trade where id = p_trade and p_player in (sender, receiver) for update;
    if v_trade.id is null then return json_build_object('state', 'withdrawn'); end if;
    if v_trade.state = 'open' then
        if (p_player = v_trade.receiver and p_state in ('done', 'declined')) or (p_player = v_trade.sender and p_state = 'withdrawn') then
            v_trade.state := case when v_trade.created_at < now() - interval '7 days' then 'withdrawn' else p_state end;
            update game.trade set state = v_trade.state, changed_at = now() where id = p_trade;
        else
            raise exception 'not_allowed';
        end if;
    end if;
    return json_build_object('state', v_trade.state);
end $$;

-- ---- The contests of the day

create function public.contest_enter(p_player uuid, p_secret text, p_day int, p_kind text, p_points int) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    if abs(p_day - floor(extract(epoch from now()) / 86400)) > 2 then return; end if;
    delete from game.contest_entry where player_id = p_player and day < p_day - 14;
    insert into game.contest_entry (player_id, day, kind, points) values (p_player, p_day, p_kind, p_points) on conflict do nothing;
end $$;

-- ---- Parties and duels

create or replace function game.session_info(p_session uuid, p_seat smallint) returns json
language sql stable security definer set search_path = '' as $$
    select json_build_object(
        'session_id', id, 'code', code, 'seed', seed::text, 'size', size, 'seat', p_seat, 'foe', foe, 'gathering', gathering)
    from game.session where id = p_session
$$;

-- Calls friends together. A duel has two sides and begins as soon as the second one is there; a party begins when its host says so.
create function public.party_open(p_player uuid, p_secret text, p_rules_version int, p_fighter jsonb, p_foe text, p_size int, p_friends uuid[]) returns json
language plpgsql security definer set search_path = '' as $$
declare v_id uuid; v_friend uuid;
begin
    perform game.authenticate(p_player, p_secret);
    if p_size not between 2 and 4 or coalesce(array_length(p_friends, 1), 0) not between 1 and 12 then raise exception 'not_allowed'; end if;
    foreach v_friend in array p_friends loop
        if not game.friends(p_player, v_friend) then raise exception 'no_friend'; end if;
    end loop;
    -- One open call at a time.
    delete from game.session where created_by = p_player and gathering;
    delete from game.session s where s.created_by = p_player and exists (select 1 from game.session_call c where c.session_id = s.id)
        and (select count(*) from game.session_member m where m.session_id = s.id) < s.size;
    v_id := game.open_session(p_player, p_rules_version, p_size, p_fighter, p_foe, null);
    update game.session set gathering = p_size > 2 where id = v_id;
    insert into game.session_call (session_id, player_id) select distinct v_id, f from unnest(p_friends) f;
    return game.session_info(v_id, 0::smallint);
end $$;

create function public.party_join(p_player uuid, p_secret text, p_session uuid, p_rules_version int, p_fighter jsonb) returns json
language plpgsql security definer set search_path = '' as $$
declare v_session game.session; v_seat smallint;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_session from game.session where id = p_session for update;
    if v_session.id is null or not exists (select 1 from game.session_call where session_id = p_session and player_id = p_player) then raise exception 'code_not_found'; end if;
    select seat into v_seat from game.session_member where session_id = p_session and player_id = p_player;
    if v_seat is null then
        if v_session.rules_version <> p_rules_version then raise exception 'other_version'; end if;
        if (select count(*) from game.session_member where session_id = p_session) >= v_session.size
            or (v_session.size > 2 and not v_session.gathering) then raise exception 'session_full'; end if;
        select coalesce(max(seat), -1) + 1 into v_seat from game.session_member where session_id = p_session;
        insert into game.session_member (session_id, seat, player_id, fighter) values (p_session, v_seat, p_player, p_fighter);
    end if;
    return game.session_info(p_session, v_seat);
end $$;

create function public.party_leave(p_player uuid, p_secret text, p_session uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v_session game.session;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_session from game.session where id = p_session for update;
    if v_session.id is null or not exists (select 1 from game.session_call where session_id = p_session) then return; end if;
    if v_session.created_by = p_player and (v_session.gathering or (select count(*) from game.session_member where session_id = p_session) < v_session.size) then delete from game.session where id = p_session;
    elsif v_session.gathering then delete from game.session_member where session_id = p_session and player_id = p_player;
    end if;
end $$;

-- Begins with everybody who is really there. Seats are numbered again, because somebody may have left in between.
create function public.party_start(p_player uuid, p_secret text, p_session uuid) returns json
language plpgsql security definer set search_path = '' as $$
declare v_session game.session; v_member record; v_seat smallint := 0;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_session from game.session where id = p_session and created_by = p_player for update;
    if v_session.id is null then raise exception 'not_allowed'; end if;
    if v_session.gathering then
        delete from game.session_member where session_id = p_session and player_id <> p_player and seen_at < now() - interval '15 seconds';
        if (select count(*) from game.session_member where session_id = p_session) < 2 then raise exception 'no_friend'; end if;
        for v_member in select seat, player_id from game.session_member where session_id = p_session order by seat loop
            update game.session_member set seat = v_seat where session_id = p_session and player_id = v_member.player_id;
            v_seat := v_seat + 1;
        end loop;
        update game.session set size = v_seat, gathering = false where id = p_session;
    end if;
    return game.session_info(p_session, 0::smallint);
end $$;

-- A party that still gathers has not begun, however full it is. And nobody walks into it with a guessed code.
create or replace function public.coop_join(p_player uuid, p_secret text, p_code text, p_rules_version int, p_fighter jsonb default null) returns json
language plpgsql security definer set search_path = '' as $$
declare
    v_session game.session;
    v_seat smallint;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_session from game.session where code = upper(btrim(p_code)) for update;
    if v_session.id is null or exists (select 1 from game.session_call where session_id = v_session.id) then raise exception 'code_not_found'; end if;
    select seat into v_seat from game.session_member where session_id = v_session.id and player_id = p_player;
    if v_seat is null then
        select count(*)::smallint into v_seat from game.session_member where session_id = v_session.id;
        if v_seat >= v_session.size then raise exception 'session_full'; end if;
        if v_session.rules_version <> p_rules_version then raise exception 'other_version'; end if;
        insert into game.session_member (session_id, seat, player_id, fighter) values (v_session.id, v_seat, p_player, p_fighter);
    end if;
    return game.session_info(v_session.id, v_seat);
end $$;

create or replace function public.coop_poll(p_player uuid, p_secret text, p_session uuid, p_after int) returns json
language plpgsql security definer set search_path = '' as $$
declare
    v_seat smallint;
    v_round int;
    v_since timestamptz;
    v_session game.session;
begin
    perform game.authenticate(p_player, p_secret);
    v_seat := game.seat_of(p_player, p_session);
    update game.session_member set seen_at = now() where session_id = p_session and seat = v_seat;
    select * into v_session from game.session where id = p_session;
    select max(round) into v_round from game.session_action where session_id = p_session;
    select min(created_at) into v_since from game.session_action where session_id = p_session and round = v_round;
    return json_build_object(
        'playing', not v_session.gathering and (select count(*) from game.session_member where session_id = p_session) = v_session.size,
        'size', v_session.size, 'seat', v_seat,
        'members', (select json_agg(json_build_object(
                'seat', m.seat, 'name', p.name, 'fighter', m.fighter,
                'idle_seconds', extract(epoch from now() - m.seen_at)::int) order by m.seat)
            from game.session_member m join game.player p on p.id = m.player_id where m.session_id = p_session),
        'actions', coalesce((select json_agg(json_build_object(
                'seq', seq, 'round', round, 'seat', seat, 'choice', choice, 'automatic', automatic) order by seq)
            from game.session_action where session_id = p_session and seq > p_after), '[]'::json),
        'checks', coalesce((select json_agg(json_build_object(
                'round', round, 'seat', seat, 'checksum', checksum) order by round, seat)
            from game.session_check where session_id = p_session), '[]'::json),
        'open_round', coalesce(v_round, 0),
        'open_round_seconds', coalesce(floor(extract(epoch from now() - v_since))::int, 0));
end $$;

-- Nobody moves before the party has begun.
create or replace function public.coop_act(p_player uuid, p_secret text, p_session uuid, p_round int, p_choice text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_seat smallint; v_session game.session;
begin
    perform game.authenticate(p_player, p_secret);
    v_seat := game.seat_of(p_player, p_session);
    select * into v_session from game.session where id = p_session for update;
    if v_session.gathering or (select count(*) from game.session_member where session_id = p_session) < v_session.size then
        raise exception 'not_allowed';
    end if;
    perform game.add_action(p_session, p_round, v_seat, p_choice, false);
end $$;

-- ---- Everything about friends in one answer

create function public.circle_sync(p_player uuid, p_secret text, p_sheet jsonb) returns json
language plpgsql security definer set search_path = '' as $$
declare v_me game.player; v_duo uuid;
begin
    perform game.authenticate(p_player, p_secret);
    update game.player set seen_at = now(), sheet = p_sheet where id = p_player returning * into v_me;
    update game.trade set state = 'withdrawn', changed_at = now() where p_player in (sender, receiver) and state = 'open' and created_at < now() - interval '7 days';
    v_duo := game.friend_of(p_player);
    return json_build_object(
        'me', json_build_object('id', v_me.id, 'tag', v_me.tag, 'handle', v_me.handle, 'about', v_me.about, 'sees_name', v_me.sees_name, 'sees_profile', v_me.sees_profile, 'sees_presence', v_me.sees_presence,
            'recovery', exists (select 1 from game.recovery where player_id = p_player)),
        'friends', coalesce((select json_agg(game.profile(x.id, p_player) || jsonb_build_object(
                'companion', coalesce(x.id = v_duo, false),
                'unread', (select count(*) from game.message m where m.receiver = p_player and m.sender = x.id and not m.seen)) order by x.id)
            from (select case when player_a = p_player then player_b else player_a end as id from game.friendship where p_player in (player_a, player_b)) x), '[]'::json),
        'asks', coalesce((select json_agg(game.profile(x.other, p_player) || jsonb_build_object('note', x.note, 'mine', x.mine) order by x.sent_at desc)
            from (select case when sender = p_player then receiver else sender end as other, note, sender = p_player as mine, sent_at from game.friend_request
                where (sender = p_player) or (receiver = p_player and declined_at is null) order by sent_at desc limit 60) x), '[]'::json),
        -- Who a gift came from. The gifts themselves arrive with duo_sync, as they always did.
        'givers', coalesce((select json_object_agg(g.id, p.name) from (select id, sender from game.gift where receiver = p_player order by sent_at desc limit 60) g join game.player p on p.id = g.sender), '{}'::json),
        'blocked', coalesce((select json_agg(json_build_object('id', p.id, 'name', p.name, 'handle', p.handle) order by b.since) from game.block b join game.player p on p.id = b.blocked where b.blocker = p_player), '[]'::json),
        'calls', coalesce((select json_agg(json_build_object('session_id', s.id, 'host', s.created_by, 'name', p.name, 'foe', s.foe, 'size', s.size, 'version', s.rules_version,
                'members', (select count(*) from game.session_member m where m.session_id = s.id)) order by s.created_at desc)
            from game.session_call c join game.session s on s.id = c.session_id join game.player p on p.id = s.created_by
            where c.player_id = p_player and s.created_at > now() - interval '30 minutes'
                and (s.gathering or s.size = 2)
                -- Whoever is in it already sees it as well: if the answer to party_join got lost, that is the way back.
                and ((select count(*) from game.session_member m where m.session_id = s.id) < s.size or exists (select 1 from game.session_member m where m.session_id = s.id and m.player_id = p_player))
                and exists (select 1 from game.session_member m where m.session_id = s.id and m.player_id = s.created_by and m.seen_at > now() - interval '15 seconds')), '[]'::json),
        'entries', coalesce((select json_agg(json_build_object('player', e.player_id, 'day', e.day, 'kind', e.kind, 'points', e.points))
            from game.contest_entry e where game.friends(e.player_id, p_player) and e.day >= floor(extract(epoch from now()) / 86400) - 1), '[]'::json),
        'trades', coalesce((select json_agg(json_build_object('id', t.id, 'with', o.id, 'name', o.name, 'mine', t.sender = p_player,
                'item', t.item, 'count', t.count, 'wants', t.wants, 'wanted', t.wanted, 'state', t.state) order by t.created_at)
            from game.trade t join game.player o on o.id = case when t.sender = p_player then t.receiver else t.sender end
            where p_player in (t.sender, t.receiver) and (t.state = 'open' or t.changed_at > now() - interval '60 days')), '[]'::json));
end $$;

-- ---- A way back without the old device

create function public.recovery_make(p_player uuid, p_secret text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_code text := game.new_code(20);
begin
    perform game.authenticate(p_player, p_secret);
    perform game.allow(p_player, 'recovery', 10, interval '1 day');
    insert into game.recovery (player_id, code_hash) values (p_player, extensions.digest(v_code, 'sha256'))
    on conflict (player_id) do update set code_hash = excluded.code_hash, made_at = now();
    return json_build_object('code', v_code);
end $$;

-- It keeps working until a new one is made, and it locks no other device out.
create function public.recovery_use(p_code text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_player uuid; v_secret text := encode(extensions.gen_random_bytes(24), 'hex');
begin
    select player_id into v_player from game.recovery where code_hash = extensions.digest(upper(regexp_replace(coalesce(p_code, ''), '[^A-Za-z0-9]', '', 'g')), 'sha256');
    if v_player is null then raise exception 'code_not_found'; end if;
    insert into game.device (secret_hash, player_id) values (extensions.digest(v_secret, 'sha256'), v_player);
    return json_build_object('player_id', v_player, 'secret', v_secret);
end $$;

-- ---- Going for good

-- Everything that belongs to the player goes with the player: save, lessons, messages, friendships, trades and gifts.
create function public.account_delete(p_player uuid, p_secret text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    delete from game.player where id = p_player;
end $$;

revoke all on all tables in schema game from public, anon, authenticated;
revoke execute on all functions in schema game from public, anon, authenticated;
do $$
declare f regprocedure;
begin
    foreach f in array array[
        'public.handle_set(uuid, text, text)', 'public.profile_set(uuid, text, text, text, text, text)', 'public.people_find(uuid, text, text)',
        'public.friend_ask(uuid, text, uuid, text)', 'public.friend_reply(uuid, text, uuid, boolean)', 'public.friend_end(uuid, text, uuid)',
        'public.person_block(uuid, text, uuid, boolean)', 'public.person_report(uuid, text, uuid, uuid, text, uuid)',
        'public.message_send(uuid, text, uuid, uuid, text)', 'public.messages_get(uuid, text, uuid, bigint)',
        'public.gift_give(uuid, text, uuid, uuid, text, int, text)', 'public.trade_offer(uuid, text, uuid, uuid, text, int, text, int)', 'public.trade_end(uuid, text, uuid, text)',
        'public.contest_enter(uuid, text, int, text, int)',
        'public.party_open(uuid, text, int, jsonb, text, int, uuid[])', 'public.party_join(uuid, text, uuid, int, jsonb)', 'public.party_leave(uuid, text, uuid)', 'public.party_start(uuid, text, uuid)',
        'public.circle_sync(uuid, text, jsonb)', 'public.recovery_make(uuid, text)', 'public.recovery_use(text)', 'public.account_delete(uuid, text)']::regprocedure[]
    loop
        execute format('revoke execute on function %s from public', f);
        execute format('grant execute on function %s to anon, authenticated', f);
    end loop;
end $$;
