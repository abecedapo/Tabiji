-- Learning in the cloud, reading puzzles for two, explanations between friends and a shared timer.
-- Everything from before stays as it is, so version 0.4 of the game keeps working.

-- ---- Puzzles use the same numbered list as fights. A move is the position of a sign from the left.

alter table game.session_action drop constraint session_action_choice_check;
alter table game.session_action add constraint session_action_choice_check check (choice in
    ('ATTACK', 'BREAK', 'GUARD', 'POTION', 'BRACE_LEFT', 'BRACE_RIGHT', 'BRACE_ABOVE', '0', '1', '2', '3'));

-- ---- What a player has learned. Devices merge it themselves, the revision only stops lost updates.

create table game.study (
    player_id uuid primary key references game.player on delete cascade,
    revision integer not null default 1,
    data text not null check (char_length(data) <= 300000),
    saved_at timestamptz not null default now()
);
alter table game.study enable row level security;

create function public.study_put(p_player uuid, p_secret text, p_base int, p_data text) returns json
language plpgsql security definer set search_path = '' as $$
declare v_old game.study;
begin
    perform game.authenticate(p_player, p_secret);
    perform 1 from game.player where id = p_player for update;
    select * into v_old from game.study where player_id = p_player;
    if v_old.player_id is null then
        insert into game.study (player_id, data) values (p_player, p_data);
        return json_build_object('ok', true, 'revision', 1);
    end if;
    if v_old.data = p_data then return json_build_object('ok', true, 'revision', v_old.revision); end if;
    if v_old.revision <> p_base then return json_build_object('ok', false, 'revision', v_old.revision); end if;
    update game.study set data = p_data, revision = revision + 1, saved_at = now() where player_id = p_player;
    return json_build_object('ok', true, 'revision', v_old.revision + 1);
end $$;

create function public.study_get(p_player uuid, p_secret text, p_have int) returns json
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    return (select json_build_object('revision', revision, 'data', case when revision = p_have then null else data end)
        from game.study where player_id = p_player);
end $$;

-- ---- One friend explains a sign to the other. It is solved when the next try is right.

create table game.duo_help (
    id uuid primary key,
    duo_id uuid not null references game.duo on delete cascade,
    asker uuid not null references game.player on delete cascade,
    card text not null check (char_length(card) between 1 and 12),
    asked_at timestamptz not null default now(),
    answer text check (char_length(answer) between 1 and 140),
    solved boolean not null default false
);
create index duo_help_duo on game.duo_help (duo_id, asked_at desc);
create index duo_help_asker on game.duo_help (asker);
alter table game.duo_help enable row level security;

create function public.help_ask(p_player uuid, p_secret text, p_help uuid, p_card text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_duo uuid;
begin
    perform game.authenticate(p_player, p_secret);
    if exists (select 1 from game.duo_help where id = p_help) then return; end if;
    select id into v_duo from game.duo where p_player in (player_a, player_b);
    if v_duo is null then raise exception 'no_friend'; end if;
    -- The same question twice is one question.
    if exists (select 1 from game.duo_help where duo_id = v_duo and asker = p_player and card = p_card and answer is null) then return; end if;
    if (select count(*) from game.duo_help where asker = p_player and answer is null) >= 10
        or (select count(*) from game.duo_help where asker = p_player and asked_at > now() - interval '1 day') >= 60 then
        raise exception 'too_many';
    end if;
    insert into game.duo_help (id, duo_id, asker, card) values (p_help, v_duo, p_player, p_card);
end $$;

create function public.help_answer(p_player uuid, p_secret text, p_help uuid, p_text text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    update game.duo_help h set answer = left(btrim(p_text), 140)
    from game.duo d where h.id = p_help and h.duo_id = d.id and p_player in (d.player_a, d.player_b)
        and h.asker <> p_player and h.answer is null and btrim(p_text) <> '';
end $$;

create function public.help_solve(p_player uuid, p_secret text, p_help uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    update game.duo_help set solved = true where id = p_help and asker = p_player and answer is not null;
end $$;

-- ---- A timer for learning at the same time

alter table game.duo add column timer_minutes smallint check (timer_minutes in (15, 25));
alter table game.duo add column timer_ends timestamptz;
alter table game.duo add column timer_by uuid;

-- Starting while one is running joins it.
create function public.timer_start(p_player uuid, p_secret text, p_minutes int) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    update game.duo set timer_minutes = p_minutes, timer_ends = now() + make_interval(mins => p_minutes), timer_by = p_player
    where p_player in (player_a, player_b) and coalesce(timer_ends, '-infinity') < now();
end $$;

create function public.timer_stop(p_player uuid, p_secret text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform game.authenticate(p_player, p_secret);
    update game.duo set timer_ends = null where p_player in (player_a, player_b) and timer_ends > now();
end $$;

-- ---- The friend's news now include questions and the timer.

create or replace function public.duo_sync(p_player uuid, p_secret text, p_card jsonb, p_steps text[], p_votes jsonb, p_after int) returns json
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
                    order by s.created_at desc limit 1),
                'helps', coalesce((select json_agg(json_build_object('id', id, 'card', card, 'mine', asker = p_player, 'text', answer, 'solved', solved) order by asked_at)
                    from (select * from game.duo_help where duo_id = v_duo.id order by asked_at desc limit 40) h), '[]'::json),
                -- The end stays visible for a while, so nobody misses it.
                'timer', case when v_duo.timer_ends > now() - interval '10 minutes' then json_build_object(
                    'minutes', v_duo.timer_minutes, 'left_seconds', extract(epoch from v_duo.timer_ends - now())::int, 'mine', v_duo.timer_by = p_player) end)
            from game.player f where f.id = v_friend) end,
        'gifts', coalesce((select json_agg(json_build_object(
                'id', id, 'item', item, 'count', count, 'note', note, 'mine', sender = p_player, 'taken', taken_at is not null) order by sent_at)
            from (select * from game.gift where receiver = p_player or sender = p_player order by sent_at desc limit 60) g), '[]'::json));
end $$;

revoke all on game.study, game.duo_help from public, anon, authenticated;
do $$
declare f regprocedure;
begin
    foreach f in array array[
        'public.study_put(uuid, text, int, text)', 'public.study_get(uuid, text, int)',
        'public.help_ask(uuid, text, uuid, text)', 'public.help_answer(uuid, text, uuid, text)', 'public.help_solve(uuid, text, uuid)',
        'public.timer_start(uuid, text, int)', 'public.timer_stop(uuid, text)']::regprocedure[]
    loop
        execute format('revoke execute on function %s from public', f);
        execute format('grant execute on function %s to anon, authenticated', f);
    end loop;
end $$;
