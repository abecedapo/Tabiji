-- Rolls everything back. Run it after the migrations, as an administrator: it switches to the role of a phone by itself.
begin;
create temporary table result (note text) on commit drop;
grant insert on result to anon;
set local role anon;
do $$
declare
    a json := public.guest_register('Ana'); b json := public.guest_register('Bor'); c json := public.guest_register('Cene');
    ai uuid := (a->>'player_id')::uuid; bi uuid := (b->>'player_id')::uuid; ci uuid := (c->>'player_id')::uuid;
    ak text := a->>'secret'; bk text := b->>'secret'; ck text := c->>'secret';
    h uuid := gen_random_uuid(); s json; r json;
begin
    -- What somebody learned
    assert public.study_get(ai, ak, 0) is null, 'nothing learned yet';
    r := public.study_put(ai, ak, 0, '{"version":1}');
    assert (r->>'ok')::boolean and (r->>'revision')::int = 1, 'the first time';
    r := public.study_put(ai, ak, 0, '{"version":1}');
    assert (r->>'ok')::boolean and (r->>'revision')::int = 1, 'again after a lost answer';
    r := public.study_put(ai, ak, 1, '{"version":1,"lessons":["h1"]}');
    assert (r->>'revision')::int = 2, 'more';
    r := public.study_put(ai, ak, 1, '{"version":1,"lessons":["k1"]}');
    assert not (r->>'ok')::boolean and (r->>'revision')::int = 2, 'a second device has to join both first';
    assert public.study_get(ai, ak, 1)->>'data' like '%h1%' and public.study_get(ai, ak, 2)->>'data' is null, 'data only when it is new';
    begin perform public.study_get(ai, bk, 0); raise 'read'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;

    -- Alone, nothing about a friend works
    begin perform public.help_ask(ai, ak, h, 'ぬ'); raise 'asked'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    perform public.timer_start(ai, ak, 15);
    assert public.duo_sync(ai, ak, '{"name":"Ana"}', '{}', '{}', 0)->>'duo' is null, 'still alone';

    -- An explanation
    perform public.duo_join(bi, bk, public.duo_invite(ai, ak)->>'code');
    perform public.help_ask(ai, ak, h, 'ぬ'); perform public.help_ask(ai, ak, h, 'ぬ'); perform public.help_ask(ai, ak, gen_random_uuid(), 'ぬ');
    r := public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 0);
    assert json_array_length(r#>'{duo,helps}') = 1 and r#>>'{duo,helps,0,card}' = 'ぬ' and not (r#>>'{duo,helps,0,mine}')::boolean, 'one question, not three';
    perform public.help_solve(ai, ak, h);
    perform public.help_answer(ai, ak, h, 'my own answer'); perform public.help_answer(ci, ck, h, 'from a stranger'); perform public.help_answer(bi, bk, h, '   ');
    r := public.duo_sync(ai, ak, '{"name":"Ana"}', '{}', '{}', 0);
    assert r#>>'{duo,helps,0,text}' is null and not (r#>>'{duo,helps,0,solved}')::boolean, 'only the friend can answer, and only an answer can work';
    perform public.help_answer(bi, bk, h, 'It has a loop, like noodles'); perform public.help_answer(bi, bk, h, 'too late');
    r := public.duo_sync(ai, ak, '{"name":"Ana"}', '{}', '{}', 0);
    assert r#>>'{duo,helps,0,text}' = 'It has a loop, like noodles' and (r#>>'{duo,helps,0,mine}')::boolean, 'the first answer stays';
    perform public.help_solve(bi, bk, h);
    assert not (public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 0)#>>'{duo,helps,0,solved}')::boolean, 'the helper cannot praise themselves';
    perform public.help_solve(ai, ak, h);
    assert (public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 0)#>>'{duo,helps,0,solved}')::boolean, 'it worked';
    for i in 1..10 loop perform public.help_ask(ai, ak, gen_random_uuid(), 'c' || i); end loop;
    begin perform public.help_ask(ai, ak, gen_random_uuid(), 'x'); raise 'asked'; exception when others then assert sqlerrm = 'too_many', sqlerrm; end;

    -- The timer
    begin perform public.timer_start(ai, ak, 90); raise 'started'; exception when check_violation then null; end;
    perform public.timer_start(ai, ak, 25); perform public.timer_start(bi, bk, 15);
    r := public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 0);
    assert (r#>>'{duo,timer,minutes}')::int = 25 and (r#>>'{duo,timer,left_seconds}')::int between 1490 and 1500 and not (r#>>'{duo,timer,mine}')::boolean, 'the second one joins';
    perform public.timer_stop(bi, bk);
    assert public.duo_sync(ai, ak, '{"name":"Ana"}', '{}', '{}', 0)#>>'{duo,timer}' is null, 'stopped for both';

    -- A puzzle
    s := public.coop_meet(ai, ak, 77, '{"level":1,"lessons":["h1"]}', 'reeds');
    assert public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 0)#>>'{duo,calls_to}' = 'reeds', 'the friend hears where';
    perform public.coop_meet(bi, bk, 77, '{"level":2}', 'reeds');
    perform public.coop_act(ai, ak, (s->>'session_id')::uuid, 1, '2');
    begin perform public.coop_act(bi, bk, (s->>'session_id')::uuid, 1, '9'); raise 'moved'; exception when check_violation then null; end;
    r := public.coop_poll(bi, bk, (s->>'session_id')::uuid, 0);
    assert r#>>'{actions,0,choice}' = '2' and r#>>'{members,0,fighter,lessons,0}' = 'h1', 'the move and the level arrive';

    begin perform count(*) from game.study; raise 'read'; exception when insufficient_privilege then null; end;
    begin perform count(*) from game.duo_help; raise 'read'; exception when insufficient_privilege then null; end;
    insert into result values ('all checks passed');
end $$;
reset role;
select note from result;
rollback;
