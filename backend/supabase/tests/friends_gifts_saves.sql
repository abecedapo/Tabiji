-- Plays the functions for friends, gifts and saves as anonymous phones would. Everything is rolled back at the end.
-- Run in the Supabase SQL editor or with psql. The last row must say 'all checks passed'.
begin;
create temp table result (note text) on commit drop;
grant all on result to anon;
set local role anon;
do $$
declare
    a json; b json; c json; d json; r json; s json; j json; v_code text;
    ai uuid; bi uuid; ci uuid; ak text; bk text; ck text; g uuid := gen_random_uuid();
begin
    a := public.guest_register('Ana'); b := public.guest_register('Bor'); c := public.guest_register('Cene');
    ai := a->>'player_id'; bi := b->>'player_id'; ci := c->>'player_id'; ak := a->>'secret'; bk := b->>'secret'; ck := c->>'secret';

    -- Friendship
    r := public.duo_sync(ai, ak, '{"name":"Ana"}', '{}', '{}', 0);
    assert r->>'duo' is null and json_array_length(r->'gifts') = 0, 'alone';
    v_code := public.duo_invite(ai, ak)->>'code';
    assert v_code = public.duo_invite(ai, ak)->>'code' and char_length(v_code) = 6, 'the same code again';
    begin perform public.duo_join(ai, ak, v_code); raise 'joined'; exception when others then assert sqlerrm = 'own_code', sqlerrm; end;
    begin perform public.duo_join(bi, bk, 'NOPE22'); raise 'joined'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;
    begin perform public.duo_join(bi, ak, v_code); raise 'joined'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    perform public.duo_join(bi, bk, lower(v_code));
    perform public.duo_join(bi, bk, v_code);
    begin perform public.duo_join(ci, ck, v_code); raise 'joined'; exception when others then assert sqlerrm = 'session_full', sqlerrm; end;
    begin perform public.duo_invite(bi, bk); raise 'invited'; exception when others then assert sqlerrm = 'already_paired', sqlerrm; end;

    -- Steps and votes
    r := public.duo_sync(ai, ak, '{"name":"Ana Nova","level":3}', '{start.boar,boar.elder}', '{"boar.choice":"promise"}', 0);
    assert json_array_length(r#>'{duo,steps}') = 2 and (r#>>'{duo,steps,0,mine}')::boolean, 'own steps come back as mine';
    assert r#>>'{duo,name}' = 'Bor' and r#>>'{duo,card}' is null, 'the friend has not reported yet';
    r := public.duo_sync(bi, bk, '{"name":"Bor"}', '{boar.elder,boar.smith}', '{}', 0);
    assert json_array_length(r#>'{duo,steps}') = 3 and r#>>'{duo,steps,2,step}' = 'boar.smith' and (r#>>'{duo,steps,2,seq}')::int = 3, 'numbered, each step once';
    assert r#>>'{duo,name}' = 'Ana Nova' and r#>>'{duo,card,level}' = '3' and r#>>'{duo,votes,0,option}' = 'promise', 'the card and the vote arrive';
    r := public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{"boar.choice":"clasp"}', 3);
    assert json_array_length(r#>'{duo,steps}') = 0, 'only news';
    r := public.duo_sync(ai, ak, '{"name":"Ana"}', '{}', '{"boar.choice":"clasp"}', 3);
    assert r#>>'{duo,votes,0,option}' = 'clasp', 'a vote can change';
    begin perform public.duo_sync(ai, ak, '{}', array['Robert''); drop'], '{}', 0); raise 'stored'; exception when check_violation then null; end;

    -- Gifts
    perform public.gift_send(ai, ak, g, 'remedy', 2, 'for the boar'); perform public.gift_send(ai, ak, g, 'remedy', 2, 'for the boar');
    begin perform public.gift_send(ci, ck, gen_random_uuid(), 'remedy', 1, ''); raise 'sent'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    begin perform public.gift_send(ai, ak, gen_random_uuid(), 'remedy', 0, ''); raise 'sent'; exception when check_violation then null; end;
    r := public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 3);
    assert json_array_length(r->'gifts') = 1 and not (r#>>'{gifts,0,taken}')::boolean and not (r#>>'{gifts,0,mine}')::boolean, 'one gift, not two';
    perform public.gift_take(ci, ck, g);
    assert not (public.duo_sync(ai, ak, '{}', '{}', '{}', 3)#>>'{gifts,0,taken}')::boolean, 'a stranger cannot open it';
    perform public.gift_take(bi, bk, g); perform public.gift_take(bi, bk, g);
    assert (public.duo_sync(ai, ak, '{}', '{}', '{}', 3)#>>'{gifts,0,taken}')::boolean, 'the sender sees it opened';
    assert json_array_length(public.duo_sync(ci, ck, '{}', '{}', '{}', 0)->'gifts') = 0, 'nobody else sees it';

    -- Meeting for a fight
    begin perform public.coop_meet(ci, ck, 2, '{}', 'boar'); raise 'met'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    s := public.coop_meet(ai, ak, 2, '{"level":3}', 'boar');
    assert (s->>'seat')::int = 0 and s->>'foe' = 'boar', 'the first one waits';
    assert public.coop_meet(ai, ak, 2, '{"level":3}', 'boar')->>'session_id' = s->>'session_id', 'asking again keeps waiting';
    assert public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 3)#>>'{duo,calls_to}' = 'boar', 'the friend hears the call';
    begin perform public.coop_meet(bi, bk, 1, '{}', 'boar'); raise 'met'; exception when others then assert sqlerrm = 'other_version', sqlerrm; end;
    j := public.coop_meet(bi, bk, 2, '{"level":1}', 'boar');
    assert (j->>'seat')::int = 1 and j->>'session_id' = s->>'session_id' and j->>'seed' = s->>'seed', 'the second one joins';
    r := public.coop_poll(bi, bk, (s->>'session_id')::uuid, 0);
    assert (r->>'playing')::boolean and r#>>'{members,0,fighter,level}' = '3', 'everyone sees everyone''s strength';
    assert public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 3)#>>'{duo,calls_to}' is null, 'nobody is waiting any more';

    -- The way of version 0.3 still works
    s := public.coop_create(ai, ak, 1, 2);
    j := public.coop_join(bi, bk, s->>'code', 1);
    assert (j->>'seat')::int = 1, 'an older game can still play with its own version';

    -- Saves
    assert public.save_get(ai, ak, 0) is null, 'nothing saved yet';
    r := public.save_put(ai, ak, 0, 'Ana, level 1', '{"version":1}');
    assert (r->>'ok')::boolean and (r->>'revision')::int = 1, 'first save';
    r := public.save_put(ai, ak, 0, 'Ana, level 1', '{"version":1}');
    assert (r->>'ok')::boolean and (r->>'revision')::int = 1, 'the same save after a lost answer';
    r := public.save_put(ai, ak, 1, 'Ana, level 2', '{"version":1,"xp":100}');
    assert (r->>'revision')::int = 2, 'second save';
    r := public.save_put(ai, ak, 1, 'Ana, level 1', '{"version":1,"xp":5}');
    assert not (r->>'ok')::boolean and r->>'label' = 'Ana, level 2', 'an older device does not overwrite';
    assert public.save_get(ai, ak, 0)->>'data' = '{"version":1,"xp":100}' and public.save_get(ai, ak, 2)->>'data' is null, 'data only when it is new';
    begin perform public.save_get(ai, bk, 0); raise 'read'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;

    -- A second device
    v_code := public.device_invite(ai, ak)->>'code';
    d := public.device_claim(lower(v_code));
    assert (d->>'player_id')::uuid = ai and d->>'secret' <> ak, 'the same player with another secret';
    assert (public.save_get(ai, d->>'secret', 0)->>'revision')::int = 2 and (public.save_get(ai, ak, 0)->>'revision')::int = 2, 'both devices may read';
    begin perform public.device_claim(v_code); raise 'claimed'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;

    -- The end of a friendship keeps wrapped gifts
    perform public.gift_send(ai, ak, gen_random_uuid(), 'berries', 1, '');
    perform public.duo_leave(ai, ak);
    r := public.duo_sync(bi, bk, '{"name":"Bor"}', '{}', '{}', 3);
    assert r->>'duo' is null and json_array_length(r->'gifts') = 2, 'the gift is still there';
    begin perform count(*) from game.gift; raise 'read'; exception when insufficient_privilege then null; end;
    insert into result values ('all checks passed');
end $$;
reset role;
select note from result;
rollback;
