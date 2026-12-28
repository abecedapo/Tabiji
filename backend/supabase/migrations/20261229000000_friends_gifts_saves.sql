-- Lasting friendships, shared quests, gifts, saves in the cloud and a second device.
-- As before, phones can only call the public functions, and each one checks the player's secret first.

alter table game.player add column card jsonb;
alter table game.player add column seen_at timestamptz not null default now();

-- ---- A second device: every device has its own secret for the same player.

create table game.device (
    secret_hash bytea primary key,
    player_id uuid not null references game.player on delete cascade,
    created_at timestamptz not null default now()
);
create index device_player on game.device (player_id);

create table game.device_code (
    code_hash bytea primary key,
    player_id uuid not null unique references game.player on delete cascade,
    expires_at timestamptz not null
);

create or replace function game.authenticate(p_player uuid, p_secret text) returns void
language plpgsql stable security definer set search_path = '' as $$
declare v_hash bytea := extensions.digest(p_secret, 'sha256');
begin
    if not exists (select 1 from game.player where id = p_player and secret_hash = v_hash)
        and not exists (select 1 from game.device where player_id = p_player and secret_hash = v_hash) then
        raise exception 'not_allowed';
    end if;
end $$;

-- Letters and digits that cannot be mistaken for each other.
create function game.new_code(p_length int) returns text
language sql volatile security definer set search_path = '' as $$
    select string_agg(substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + get_byte(b.bytes, i) % 31, 1), '')
    from (select extensions.gen_random_bytes(p_length) as bytes) b, generate_series(0, p_length - 1) i
$$;

create function public.device_invite(p_player uuid, p_secret text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_code text := game.new_code(8);
begin
    perform game.authenticate(p_player, p_secret);
    delete from game.device_code where player_id = p_player or expires_at < now();
    insert into game.device_code (code_hash, player_id, expires_at)
    values (extensions.digest(v_code, 'sha256'), p_player, now() + interval '10 minutes');
    return json_build_object('code', v_code);
end $$;

-- The code works once.
create function public.device_claim(p_code text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_player uuid; v_secret text := encode(extensions.gen_random_bytes(24), 'hex');
begin
    delete from game.device_code
    where code_hash = extensions.digest(upper(btrim(p_code)), 'sha256') and expires_at > now()
    returning player_id into v_player;
    if v_player is null then raise exception 'code_not_found'; end if;
    insert into game.device (secret_hash, player_id) values (extensions.digest(v_secret, 'sha256'), v_player);
    return json_build_object('player_id', v_player, 'secret', v_secret);
end $$;

-- ---- Saves. The revision stops an older device from overwriting a newer save.

create table game.save (
    player_id uuid primary key references game.player on delete cascade,
    revision integer not null default 1,
    label text not null check (char_length(label) <= 80),
    data text not null check (char_length(data) <= 300000),
    saved_at timestamptz not null default now()
);

create function public.save_put(p_player uuid, p_secret text, p_base int, p_label text, p_data text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_old game.save;
begin
    perform game.authenticate(p_player, p_secret);
    perform 1 from game.player where id = p_player for update;
    select * into v_old from game.save where player_id = p_player;
    if v_old.player_id is null then
        insert into game.save (player_id, label, data) values (p_player, left(p_label, 80), p_data) returning * into v_old;
    elsif v_old.data = p_data then
        null; -- The same save again, after a lost answer.
    elsif v_old.revision <> p_base then
        return json_build_object('ok', false, 'revision', v_old.revision, 'label', v_old.label);
    else
        update game.save set revision = revision + 1, label = left(p_label, 80), data = p_data, saved_at = now()
        where player_id = p_player returning * into v_old;
    end if;
    return json_build_object('ok', true, 'revision', v_old.revision, 'label', v_old.label);
end $$;

-- Null when nothing was saved yet, and without data when the caller already has this revision.
create function public.save_get(p_player uuid, p_secret text, p_have int) returns json
language plpgsql stable security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    return (select json_build_object('revision', revision, 'label', label, 'data', case when revision = p_have then null else data end)
            from game.save where player_id = p_player);
end $$;

-- ---- Two friends. A player has at most one friend in this version.

create table game.duo (
    id uuid primary key default gen_random_uuid(),
    player_a uuid not null unique references game.player on delete cascade,
    player_b uuid not null unique references game.player on delete cascade,
    last_seq integer not null default 0,
    created_at timestamptz not null default now(),
    check (player_a <> player_b)
);

create table game.duo_code (
    code text primary key,
    player_id uuid not null unique references game.player on delete cascade,
    expires_at timestamptz not null
);

-- Finished steps since the friendship began, numbered like the choices of a fight.
create table game.duo_step (
    duo_id uuid not null references game.duo on delete cascade,
    seq integer not null,
    step text not null check (step ~ '^[a-z0-9._-]{1,60}$'),
    player_id uuid not null references game.player on delete cascade,
    created_at timestamptz not null default now(),
    primary key (duo_id, seq),
    unique (duo_id, step)
);
create index duo_step_player on game.duo_step (player_id);

create table game.duo_vote (
    duo_id uuid not null references game.duo on delete cascade,
    step text not null check (step ~ '^[a-z0-9._-]{1,60}$'),
    player_id uuid not null references game.player on delete cascade,
    choice text not null check (choice ~ '^[a-z0-9._-]{1,60}$'),
    primary key (duo_id, step, player_id)
);
create index duo_vote_player on game.duo_vote (player_id);

-- Gifts belong to the two players, not to the friendship, so an unopened one survives its end.
create table game.gift (
    id uuid primary key,
    sender uuid not null references game.player on delete cascade,
    receiver uuid not null references game.player on delete cascade,
    item text not null check (item ~ '^[a-z0-9._-]{1,60}$'),
    count integer not null check (count between 1 and 99),
    note text not null default '' check (char_length(note) <= 80),
    sent_at timestamptz not null default now(),
    taken_at timestamptz
);
create index gift_receiver on game.gift (receiver, sent_at desc);
create index gift_sender on game.gift (sender, sent_at desc);

alter table game.device enable row level security;
alter table game.device_code enable row level security;
alter table game.save enable row level security;
alter table game.duo enable row level security;
alter table game.duo_code enable row level security;
alter table game.duo_step enable row level security;
alter table game.duo_vote enable row level security;
alter table game.gift enable row level security;

create function game.friend_of(p_player uuid) returns uuid
language sql stable security definer set search_path = '' as $$
    select case when player_a = p_player then player_b else player_a end
    from game.duo where p_player in (player_a, player_b) limit 1
$$;

create function public.duo_invite(p_player uuid, p_secret text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_code text;
begin
    perform game.authenticate(p_player, p_secret);
    perform 1 from game.player where id = p_player for update;
    if game.friend_of(p_player) is not null then raise exception 'already_paired'; end if;
    delete from game.duo_code where expires_at < now() + interval '1 hour';
    select code into v_code from game.duo_code where player_id = p_player;
    if v_code is null then
        loop
            v_code := game.new_code(6);
            exit when not exists (select 1 from game.duo_code where code = v_code);
        end loop;
        insert into game.duo_code (code, player_id, expires_at) values (v_code, p_player, now() + interval '3 days');
    end if;
    return json_build_object('code', v_code);
end $$;

create function public.duo_join(p_player uuid, p_secret text, p_code text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_host uuid;
begin
    perform game.authenticate(p_player, p_secret);
    select player_id into v_host from game.duo_code where code = upper(btrim(p_code)) and expires_at > now();
    if v_host is null then
        raise exception 'code_not_found';
    end if;
    if v_host = p_player then raise exception 'own_code'; end if;
    -- Lock both players in a fixed order, so two people joining each other cannot block forever.
    perform 1 from game.player where id in (v_host, p_player) order by id for update;
    if game.friend_of(p_player) = v_host then return; end if;
    if game.friend_of(p_player) is not null then raise exception 'already_paired'; end if;
    if game.friend_of(v_host) is not null then raise exception 'session_full'; end if;
    insert into game.duo (player_a, player_b) values (v_host, p_player);
    -- The code stays valid for a repeated call and disappears with its time.
    delete from game.duo_code where player_id = p_player;
end $$;

create function public.duo_leave(p_player uuid, p_secret text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    delete from game.duo where p_player in (player_a, player_b);
    delete from game.duo_code where player_id = p_player;
end $$;

-- One call for everything between two friends: my news go in, the friend's news come out.
create function public.duo_sync(p_player uuid, p_secret text, p_card jsonb, p_steps text[], p_votes jsonb, p_after int) returns json
language plpgsql security definer set search_path = '' as $$
declare v_duo game.duo; v_friend uuid; v_step text; v_seq int;
begin
    perform game.authenticate(p_player, p_secret);
    if pg_column_size(p_card) > 8000 or coalesce(array_length(p_steps, 1), 0) > 500 then raise exception 'not_allowed'; end if;
    update game.player set seen_at = now(), card = p_card,
        name = left(coalesce(nullif(btrim(p_card->>'name'), ''), name), 20) where id = p_player;
    select * into v_duo from game.duo where p_player in (player_a, player_b) for update;
    if v_duo.id is not null then
        v_friend := case when v_duo.player_a = p_player then v_duo.player_b else v_duo.player_a end;
        foreach v_step in array coalesce(p_steps, '{}') loop
            continue when exists (select 1 from game.duo_step where duo_id = v_duo.id and step = v_step);
            update game.duo set last_seq = last_seq + 1 where id = v_duo.id returning last_seq into v_seq;
            insert into game.duo_step (duo_id, seq, step, player_id) values (v_duo.id, v_seq, v_step, p_player);
        end loop;
        insert into game.duo_vote (duo_id, step, player_id, choice)
        select v_duo.id, key, p_player, value from jsonb_each_text(coalesce(p_votes, '{}'))
        on conflict (duo_id, step, player_id) do update set choice = excluded.choice;
    end if;
    return json_build_object(
        'duo', case when v_duo.id is null then null else (
            select json_build_object(
                'id', v_duo.id,
                'name', f.name,
                'card', f.card,
                'idle_seconds', extract(epoch from now() - f.seen_at)::int,
                'steps', coalesce((select json_agg(json_build_object('seq', seq, 'step', step, 'mine', player_id = p_player) order by seq)
                    from game.duo_step where duo_id = v_duo.id and seq > p_after), '[]'::json),
                'votes', coalesce((select json_agg(json_build_object('step', step, 'option', choice))
                    from game.duo_vote where duo_id = v_duo.id and player_id = v_friend), '[]'::json),
                'calls_to', (select s.foe from game.session s where s.duo_id = v_duo.id and s.created_by = v_friend
                    and (select count(*) from game.session_member m where m.session_id = s.id) < s.size
                    and exists (select 1 from game.session_member m where m.session_id = s.id and m.seen_at > now() - interval '15 seconds')
                    order by s.created_at desc limit 1))
            from game.player f where f.id = v_friend) end,
        'gifts', coalesce((select json_agg(json_build_object(
                'id', id, 'item', item, 'count', count, 'note', note, 'mine', sender = p_player, 'taken', taken_at is not null) order by sent_at)
            from (select * from game.gift where receiver = p_player or sender = p_player order by sent_at desc limit 60) g), '[]'::json));
end $$;

create function public.gift_send(p_player uuid, p_secret text, p_gift uuid, p_item text, p_count int, p_note text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_friend uuid;
begin
    perform game.authenticate(p_player, p_secret);
    if exists (select 1 from game.gift where id = p_gift and sender = p_player) then return; end if;
    v_friend := game.friend_of(p_player);
    if v_friend is null then raise exception 'no_friend'; end if;
    if (select count(*) from game.gift where sender = p_player and taken_at is null) >= 40 then raise exception 'too_many'; end if;
    insert into game.gift (id, sender, receiver, item, count, note) values (p_gift, p_player, v_friend, p_item, p_count, left(coalesce(p_note, ''), 80));
end $$;

create function public.gift_take(p_player uuid, p_secret text, p_gift uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    update game.gift set taken_at = now() where id = p_gift and receiver = p_player and taken_at is null;
end $$;

-- ---- Fights: everyone brings their own strength, and friends meet without a code.

alter table game.session add column duo_id uuid references game.duo on delete set null;
alter table game.session add column foe text not null default 'boar' check (foe ~ '^[a-z0-9._-]{1,60}$');
create index session_duo on game.session (duo_id, created_at);
alter table game.session_member add column fighter jsonb check (pg_column_size(fighter) <= 8000);

create or replace function game.session_info(p_session uuid, p_seat smallint) returns json
language sql stable security definer set search_path = '' as $$
    select json_build_object(
        'session_id', id, 'code', code, 'seed', seed::text, 'size', size, 'seat', p_seat, 'foe', foe)
    from game.session where id = p_session
$$;

create function game.open_session(p_player uuid, p_rules_version int, p_size int, p_fighter jsonb, p_foe text, p_duo uuid) returns uuid
language plpgsql security definer set search_path = '' as $$
declare v_code text; v_id uuid;
begin
    if (select count(*) from game.session
        where created_by = p_player and created_at > now() - interval '1 hour') >= 30 then
        raise exception 'too_many';
    end if;
    delete from game.session where created_at < now() - interval '3 days';
    loop
        v_code := game.new_code(6);
        exit when not exists (select 1 from game.session where code = v_code);
    end loop;
    insert into game.session (code, seed, size, rules_version, created_by, foe, duo_id)
    values (v_code, ('x' || encode(extensions.gen_random_bytes(8), 'hex'))::bit(64)::bigint, p_size, p_rules_version, p_player, p_foe, p_duo)
    returning id into v_id;
    insert into game.session_member (session_id, seat, player_id, fighter) values (v_id, 0, p_player, p_fighter);
    return v_id;
end $$;

-- Games of version 0.3 call these without a fighter, so it has a default.
drop function public.coop_create(uuid, text, int, int);
create function public.coop_create(p_player uuid, p_secret text, p_rules_version int, p_size int, p_fighter jsonb default null) returns json
language plpgsql security definer set search_path = '' as $$
declare v_id uuid;
begin
    perform game.authenticate(p_player, p_secret);
    -- Two statements: within one, session_info would not see the new row yet.
    v_id := game.open_session(p_player, p_rules_version, p_size, p_fighter, 'boar', null);
    return game.session_info(v_id, 0::smallint);
end $$;

drop function public.coop_join(uuid, text, text, int);
create function public.coop_join(p_player uuid, p_secret text, p_code text, p_rules_version int, p_fighter jsonb default null) returns json
language plpgsql security definer set search_path = '' as $$
declare
    v_session game.session;
    v_seat smallint;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_session from game.session where code = upper(btrim(p_code)) for update;
    if v_session.id is null then raise exception 'code_not_found'; end if;
    select seat into v_seat from game.session_member where session_id = v_session.id and player_id = p_player;
    if v_seat is null then
        select count(*)::smallint into v_seat from game.session_member where session_id = v_session.id;
        if v_seat >= v_session.size then raise exception 'session_full'; end if;
        if v_session.rules_version <> p_rules_version then raise exception 'other_version'; end if;
        insert into game.session_member (session_id, seat, player_id, fighter) values (v_session.id, v_seat, p_player, p_fighter);
    end if;
    return game.session_info(v_session.id, v_seat);
end $$;

-- Joins the friend who is already waiting, or starts to wait for them. Both can press at once.
create function public.coop_meet(p_player uuid, p_secret text, p_rules_version int, p_fighter jsonb, p_foe text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_duo game.duo; v_session game.session; v_id uuid;
begin
    perform game.authenticate(p_player, p_secret);
    select * into v_duo from game.duo where p_player in (player_a, player_b) for update;
    if v_duo.id is null then raise exception 'no_friend'; end if;
    select s.* into v_session from game.session s
    where s.duo_id = v_duo.id and s.foe = p_foe and s.created_at > now() - interval '10 minutes'
        and (select count(*) from game.session_member m where m.session_id = s.id) < s.size
        and exists (select 1 from game.session_member m where m.session_id = s.id and m.seen_at > now() - interval '15 seconds')
    order by s.created_at desc limit 1;
    if v_session.id is null then
        v_id := game.open_session(p_player, p_rules_version, 2, p_fighter, p_foe, v_duo.id);
        return game.session_info(v_id, 0::smallint);
    end if;
    if v_session.created_by = p_player then return game.session_info(v_session.id, 0::smallint); end if;
    if v_session.rules_version <> p_rules_version then raise exception 'other_version'; end if;
    insert into game.session_member (session_id, seat, player_id, fighter) values (v_session.id, 1, p_player, p_fighter);
    return game.session_info(v_session.id, 1::smallint);
end $$;

create or replace function public.coop_poll(p_player uuid, p_secret text, p_session uuid, p_after int) returns json
language plpgsql security definer set search_path = '' as $$
declare
    v_seat smallint;
    v_round int;
    v_since timestamptz;
begin
    perform game.authenticate(p_player, p_secret);
    v_seat := game.seat_of(p_player, p_session);
    update game.session_member set seen_at = now() where session_id = p_session and seat = v_seat;
    select max(round) into v_round from game.session_action where session_id = p_session;
    select min(created_at) into v_since from game.session_action where session_id = p_session and round = v_round;
    return json_build_object(
        'playing', (select count(*) from game.session_member where session_id = p_session)
                 = (select size from game.session where id = p_session),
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

revoke execute on all functions in schema game from public, anon, authenticated;
do $$
declare f regprocedure;
begin
    foreach f in array array[
        'public.device_invite(uuid, text)', 'public.device_claim(text)',
        'public.save_put(uuid, text, int, text, text)', 'public.save_get(uuid, text, int)',
        'public.duo_invite(uuid, text)', 'public.duo_join(uuid, text, text)', 'public.duo_leave(uuid, text)',
        'public.duo_sync(uuid, text, jsonb, text[], jsonb, int)',
        'public.gift_send(uuid, text, uuid, text, int, text)', 'public.gift_take(uuid, text, uuid)',
        'public.coop_create(uuid, text, int, int, jsonb)', 'public.coop_join(uuid, text, text, int, jsonb)',
        'public.coop_meet(uuid, text, int, jsonb, text)', 'public.coop_poll(uuid, text, uuid, int)']::regprocedure[]
    loop
        execute format('revoke execute on function %s from public', f);
        execute format('grant execute on function %s to anon, authenticated', f);
    end loop;
end $$;
