-- Guest players and co-op sessions.
-- Tables live in a schema the public API does not expose. Phones can only call the functions below,
-- and each function checks the player's secret first.

create schema if not exists game;
revoke all on schema game from public, anon, authenticated;

create table game.player (
    id uuid primary key default gen_random_uuid(),
    secret_hash bytea not null,
    name text not null check (char_length(name) between 1 and 20),
    created_at timestamptz not null default now()
);

create table game.session (
    id uuid primary key default gen_random_uuid(),
    code text not null unique,
    seed bigint not null,
    size smallint not null check (size between 1 and 4),
    rules_version integer not null,
    last_seq integer not null default 0,
    created_by uuid not null references game.player on delete cascade,
    created_at timestamptz not null default now()
);
create index session_created_by on game.session (created_by, created_at);
create index session_created_at on game.session (created_at);

create table game.session_member (
    session_id uuid not null references game.session on delete cascade,
    seat smallint not null,
    player_id uuid not null references game.player on delete cascade,
    seen_at timestamptz not null default now(),
    primary key (session_id, seat),
    unique (session_id, player_id)
);
create index session_member_player on game.session_member (player_id);

create table game.session_action (
    session_id uuid not null references game.session on delete cascade,
    seq integer not null,
    round smallint not null check (round between 1 and 200),
    seat smallint not null,
    choice text not null check (choice in
        ('ATTACK', 'BREAK', 'GUARD', 'POTION', 'BRACE_LEFT', 'BRACE_RIGHT', 'BRACE_ABOVE')),
    automatic boolean not null default false,
    created_at timestamptz not null default now(),
    primary key (session_id, seq),
    unique (session_id, round, seat)
);

create table game.session_check (
    session_id uuid not null references game.session on delete cascade,
    round smallint not null check (round between 1 and 200),
    seat smallint not null,
    checksum text not null check (checksum ~ '^[0-9a-f]{16}$'),
    primary key (session_id, round, seat)
);

alter table game.player enable row level security;
alter table game.session enable row level security;
alter table game.session_member enable row level security;
alter table game.session_action enable row level security;
alter table game.session_check enable row level security;

-- Stops with 'not_allowed' unless the secret belongs to the player.
create function game.authenticate(p_player uuid, p_secret text) returns void
language plpgsql stable security definer set search_path = '' as $$
begin
    if not exists (
        select 1 from game.player
        where id = p_player and secret_hash = extensions.digest(p_secret, 'sha256')
    ) then
        raise exception 'not_allowed';
    end if;
end $$;

-- The caller's seat, or 'not_allowed'.
create function game.seat_of(p_player uuid, p_session uuid) returns smallint
language plpgsql stable security definer set search_path = '' as $$
declare v_seat smallint;
begin
    select seat into v_seat from game.session_member where session_id = p_session and player_id = p_player;
    if v_seat is null then raise exception 'not_allowed'; end if;
    return v_seat;
end $$;

create function game.session_info(p_session uuid, p_seat smallint) returns json
language sql stable security definer set search_path = '' as $$
    select json_build_object(
        'session_id', id, 'code', code, 'seed', seed::text, 'size', size, 'seat', p_seat)
    from game.session where id = p_session
$$;

-- Adds a choice with the next number. The caller must hold the lock on the session row, so numbers
-- never have gaps and never appear out of order. A second choice for the same seat is ignored.
create function game.add_action(p_session uuid, p_round int, p_seat smallint, p_choice text, p_automatic boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare v_seq int;
begin
    if exists (select 1 from game.session_action
               where session_id = p_session and round = p_round and seat = p_seat) then
        return;
    end if;
    update game.session set last_seq = last_seq + 1 where id = p_session returning last_seq into v_seq;
    insert into game.session_action (session_id, seq, round, seat, choice, automatic)
    values (p_session, v_seq, p_round, p_seat, p_choice, p_automatic);
end $$;

create function public.guest_register(p_name text) returns json
language plpgsql security definer set search_path = '' as $$
declare
    v_secret text := encode(extensions.gen_random_bytes(24), 'hex');
    v_id uuid;
begin
    insert into game.player (secret_hash, name)
    values (extensions.digest(v_secret, 'sha256'), left(coalesce(nullif(btrim(p_name), ''), 'Traveller'), 20))
    returning id into v_id;
    return json_build_object('player_id', v_id, 'secret', v_secret);
end $$;

create function public.coop_create(p_player uuid, p_secret text, p_rules_version int, p_size int) returns json
language plpgsql security definer set search_path = '' as $$
declare
    c_letters constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
    v_code text;
    v_id uuid;
begin
    perform game.authenticate(p_player, p_secret);
    if (select count(*) from game.session
        where created_by = p_player and created_at > now() - interval '1 hour') >= 30 then
        raise exception 'too_many';
    end if;
    -- Test fights are short. Anything older than three days is finished or abandoned.
    delete from game.session where created_at < now() - interval '3 days';
    loop
        select string_agg(substr(c_letters, 1 + get_byte(b.bytes, i) % char_length(c_letters), 1), '')
        into v_code
        from (select extensions.gen_random_bytes(6) as bytes) b, generate_series(0, 5) i;
        exit when not exists (select 1 from game.session where code = v_code);
    end loop;
    insert into game.session (code, seed, size, rules_version, created_by)
    values (v_code, ('x' || encode(extensions.gen_random_bytes(8), 'hex'))::bit(64)::bigint,
            p_size, p_rules_version, p_player)
    returning id into v_id;
    insert into game.session_member (session_id, seat, player_id) values (v_id, 0, p_player);
    return game.session_info(v_id, 0::smallint);
end $$;

create function public.coop_join(p_player uuid, p_secret text, p_code text, p_rules_version int) returns json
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
        insert into game.session_member (session_id, seat, player_id) values (v_session.id, v_seat, p_player);
    end if;
    return game.session_info(v_session.id, v_seat);
end $$;

create function public.coop_poll(p_player uuid, p_secret text, p_session uuid, p_after int) returns json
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
                'seat', m.seat, 'name', p.name,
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

create function public.coop_act(p_player uuid, p_secret text, p_session uuid, p_round int, p_choice text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_seat smallint; v_size int;
begin
    perform game.authenticate(p_player, p_secret);
    v_seat := game.seat_of(p_player, p_session);
    select size into v_size from game.session where id = p_session for update;
    if (select count(*) from game.session_member where session_id = p_session) < v_size then
        raise exception 'not_allowed';
    end if;
    perform game.add_action(p_session, p_round, v_seat, p_choice, false);
end $$;

create function public.coop_check(p_player uuid, p_secret text, p_session uuid, p_round int, p_checksum text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    insert into game.session_check (session_id, round, seat, checksum)
    values (p_session, p_round, game.seat_of(p_player, p_session), p_checksum)
    on conflict (session_id, round, seat) do update set checksum = excluded.checksum;
end $$;

-- Guards for everyone who has not chosen, 30 seconds after the round's first choice.
create function public.coop_fill(p_player uuid, p_secret text, p_session uuid, p_round int) returns boolean
language plpgsql security definer set search_path = '' as $$
declare v_since timestamptz; v_missing smallint;
begin
    perform game.authenticate(p_player, p_secret);
    perform game.seat_of(p_player, p_session);
    perform 1 from game.session where id = p_session for update;
    select min(created_at) into v_since from game.session_action where session_id = p_session and round = p_round;
    if v_since is null or now() - v_since < interval '30 seconds' then return false; end if;
    for v_missing in select seat from game.session_member where session_id = p_session order by seat loop
        perform game.add_action(p_session, p_round, v_missing, 'GUARD', true);
    end loop;
    return true;
end $$;

revoke execute on all functions in schema game from public, anon, authenticated;
revoke execute on function
    public.guest_register(text),
    public.coop_create(uuid, text, int, int),
    public.coop_join(uuid, text, text, int),
    public.coop_poll(uuid, text, uuid, int),
    public.coop_act(uuid, text, uuid, int, text),
    public.coop_check(uuid, text, uuid, int, text),
    public.coop_fill(uuid, text, uuid, int)
from public;
grant execute on function
    public.guest_register(text),
    public.coop_create(uuid, text, int, int),
    public.coop_join(uuid, text, text, int),
    public.coop_poll(uuid, text, uuid, int),
    public.coop_act(uuid, text, uuid, int, text),
    public.coop_check(uuid, text, uuid, int, text),
    public.coop_fill(uuid, text, uuid, int)
to anon, authenticated;
