-- Plays the public functions as an anonymous phone would. Everything is rolled back at the end.
-- Run in the Supabase SQL editor or with psql. The last row must say 'all checks passed'.
begin;
create temp table result (note text) on commit drop;
grant all on result to anon;
set local role anon;
do $$
declare
    a json; b json; c json; s json; j json; p json; n int;
begin
    a := public.guest_register('Ana'); b := public.guest_register('  '); c := public.guest_register('Cene');
    s := public.coop_create((a->>'player_id')::uuid, a->>'secret', 1, 2);
    assert char_length(s->>'code') = 6 and (s->>'seat')::int = 0, 'create';
    p := public.coop_poll((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 0);
    assert not (p->>'playing')::boolean, 'waits for the friend';

    begin perform public.coop_act((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 1, 'ATTACK');
        raise 'acted alone'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    begin perform public.coop_join((b->>'player_id')::uuid, b->>'secret', s->>'code', 2);
        raise 'joined'; exception when others then assert sqlerrm = 'other_version', sqlerrm; end;
    begin perform public.coop_join((b->>'player_id')::uuid, b->>'secret', 'NOPE', 1);
        raise 'joined'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;

    j := public.coop_join((b->>'player_id')::uuid, b->>'secret', lower(s->>'code'), 1);
    assert (j->>'seat')::int = 1 and j->>'seed' = s->>'seed', 'join';
    j := public.coop_join((b->>'player_id')::uuid, b->>'secret', s->>'code', 1);
    assert (j->>'seat')::int = 1, 'joining twice keeps the seat';
    begin perform public.coop_join((c->>'player_id')::uuid, c->>'secret', s->>'code', 1);
        raise 'joined'; exception when others then assert sqlerrm = 'session_full', sqlerrm; end;

    -- A stranger, and a member with the wrong secret, get nothing.
    begin perform public.coop_poll((c->>'player_id')::uuid, c->>'secret', (s->>'session_id')::uuid, 0);
        raise 'polled'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    begin perform public.coop_poll((a->>'player_id')::uuid, c->>'secret', (s->>'session_id')::uuid, 0);
        raise 'polled'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    begin execute 'select count(*) from game.player' into n;
        raise 'read'; exception when insufficient_privilege then null; end;

    perform public.coop_act((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 1, 'ATTACK');
    perform public.coop_act((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 1, 'BREAK');
    perform public.coop_act((b->>'player_id')::uuid, b->>'secret', (s->>'session_id')::uuid, 1, 'GUARD');
    p := public.coop_poll((b->>'player_id')::uuid, b->>'secret', (s->>'session_id')::uuid, 0);
    assert json_array_length(p->'actions') = 2, 'the first choice wins';
    assert p->'actions'->0->>'choice' = 'ATTACK' and (p->'actions'->1->>'seq')::int = 2, 'numbered';
    assert p->'members'->1->>'name' = 'Traveller' and (p->>'playing')::boolean, 'members';
    p := public.coop_poll((b->>'player_id')::uuid, b->>'secret', (s->>'session_id')::uuid, 2);
    assert json_array_length(p->'actions') = 0, 'only news';
    assert not public.coop_fill((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 1), 'too early to fill';

    perform public.coop_check((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 1, '0123456789abcdef');
    perform public.coop_check((a->>'player_id')::uuid, a->>'secret', (s->>'session_id')::uuid, 1, 'ffffffffffffffff');
    p := public.coop_poll((b->>'player_id')::uuid, b->>'secret', (s->>'session_id')::uuid, 0);
    assert p->'checks'->0->>'checksum' = 'ffffffffffffffff', 'a repaired phone replaces its report';

    insert into result values ((s->>'session_id') || ' ' || (a->>'player_id') || ' ' || (a->>'secret'));
end $$;
reset role;
-- Pretend 31 seconds pass with only one choice in round 2, then ask to fill.
insert into game.session_action (session_id, seq, round, seat, choice, created_at)
select split_part(note, ' ', 1)::uuid, 3, 2, 0, 'ATTACK', now() - interval '31 seconds' from result;
update game.session set last_seq = 3 where id = (select split_part(note, ' ', 1)::uuid from result);
set local role anon;
do $$
declare r text[]; p json;
begin
    select string_to_array(note, ' ') into r from result;
    assert public.coop_fill(r[2]::uuid, r[3], r[1]::uuid, 2), 'fills after 30 seconds';
    p := public.coop_poll(r[2]::uuid, r[3], r[1]::uuid, 3);
    assert json_array_length(p->'actions') = 1 and (p->'actions'->0->>'automatic')::boolean
        and (p->'actions'->0->>'seat')::int = 1 and p->'actions'->0->>'choice' = 'GUARD', 'guards for the missing one';
    update result set note = 'all checks passed';
end $$;
reset role;
select note from result;
rollback;
