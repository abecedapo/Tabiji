-- Friends, blocking, privacy, messages, trades, parties and contests, as anonymous phones would use them.
-- Everything is rolled back at the end. The last row must say 'all checks passed'.
begin;
create temp table result (note text) on commit drop;
grant all on result to anon;
set local role anon;
do $$
declare
    p json; r json; s json; v_code text; i int; m uuid := gen_random_uuid(); t uuid := gen_random_uuid(); u uuid := gen_random_uuid(); d int := floor(extract(epoch from now()) / 86400)::int;
    ai uuid; bi uuid; ci uuid; di uuid; ei uuid; ak text; bk text; ck text; dk text; ek text;
begin
    p := public.guest_register('Ana'); ai := p->>'player_id'; ak := p->>'secret';
    p := public.guest_register('Bor'); bi := p->>'player_id'; bk := p->>'secret';
    p := public.guest_register('Cene'); ci := p->>'player_id'; ck := p->>'secret';
    p := public.guest_register('Dan'); di := p->>'player_id'; dk := p->>'secret';
    p := public.guest_register('Eva'); ei := p->>'player_id'; ek := p->>'secret';
    perform public.duo_sync(bi, bk, '{"name":"Bor","level":7,"place":"harbour"}', '{}', '{}', 0);
    perform public.circle_sync(bi, bk, '{"region":"Salt Coast","numbers":{"fish":4}}');

    -- Nobody without the right secret gets anywhere
    begin perform public.circle_sync(ai, bk, '{}'); raise 'in'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    begin perform public.people_find(ai, bk, 'bor'); raise 'in'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    begin perform public.message_send(ai, bk, m, bi, 'x'); raise 'in'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    begin perform 1 from game.message; raise 'read'; exception when insufficient_privilege then null; end;
    begin perform game.profile(bi, ai); raise 'read'; exception when insufficient_privilege then null; end;

    -- Names
    begin perform public.handle_set(bi, bk, 'b'); raise 'set'; exception when others then assert sqlerrm = 'bad_name', sqlerrm; end;
    begin perform public.handle_set(bi, bk, 'admin'); raise 'set'; exception when others then assert sqlerrm = 'bad_name', sqlerrm; end;
    perform public.handle_set(bi, bk, ' Bor_K '); perform public.handle_set(bi, bk, 'bor_k');
    begin perform public.handle_set(ci, ck, 'BOR_K'); raise 'set'; exception when others then assert sqlerrm = 'name_taken', sqlerrm; end;
    perform public.handle_set(ci, ck, 'borx');

    -- Finding: by the beginning of a name, by the whole ID, and never by accident
    r := public.people_find(ai, ak, '@bor_');
    assert json_array_length(r) = 1 and r#>>'{0,name}' = 'Bor', 'an underline is no joker';
    assert json_array_length(public.people_find(ai, ak, 'bor')) = 2 and json_array_length(public.people_find(ai, ak, 'bo')) = 0 and json_array_length(public.people_find(ai, ak, 'b%')) = 0, 'three letters at least';
    assert r#>>'{0,card}' is null and r#>>'{0,sheet}' is null and r#>>'{0,tag}' is null and r#>>'{0,idle_seconds}' is null, 'a stranger sees a name and nothing else';
    perform public.profile_set(bi, bk, 'I fish.', 'nobody', 'everyone', 'friends');
    assert json_array_length(public.people_find(ai, ak, 'bor_k')) = 0, 'hidden from the search';
    v_code := public.circle_sync(bi, bk, '{"region":"Salt Coast"}')#>>'{me,tag}';
    r := public.people_find(ai, ak, lower(substr(v_code, 1, 4) || '-' || substr(v_code, 5)));
    assert json_array_length(r) = 1 and r#>>'{0,about}' = 'I fish.' and r#>>'{0,card,level}' = '7', 'the ID always works, and an open profile is open';
    assert r#>>'{0,card,place}' is null and r#>>'{0,sheet,region}' is null and r#>>'{0,idle_seconds}' is null, 'but where somebody is stays between friends';
    assert json_array_length(public.people_find(bi, bk, v_code)) = 0, 'nobody finds themselves';
    begin perform public.profile_set(bi, bk, '', 'all', 'friends', 'friends'); raise 'set'; exception when check_violation then null; end;

    -- Asking and answering
    begin perform public.friend_ask(ai, ak, ai, ''); raise 'asked'; exception when others then assert sqlerrm = 'own_code', sqlerrm; end;
    perform public.friend_ask(ai, ak, bi, 'From school'); perform public.friend_ask(ai, ak, bi, 'From school');
    r := public.circle_sync(bi, bk, '{"region":"Salt Coast"}');
    assert json_array_length(r->'asks') = 1 and r#>>'{asks,0,note}' = 'From school' and not (r#>>'{asks,0,mine}')::boolean and json_array_length(r->'friends') = 0, 'one request';
    begin perform public.message_send(ai, ak, m, bi, 'Hello'); raise 'sent'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    perform public.friend_reply(ci, ck, ai, true);
    assert json_array_length(public.circle_sync(ai, ak, '{}')->'friends') = 0, 'nobody answers for somebody else';
    perform public.friend_reply(bi, bk, ai, true); perform public.friend_reply(bi, bk, ai, true);
    r := public.circle_sync(ai, ak, '{}');
    assert json_array_length(r->'friends') = 1 and r#>>'{friends,0,card,place}' = 'harbour' and r#>>'{friends,0,sheet,region}' = 'Salt Coast' and (r#>>'{friends,0,idle_seconds}')::int < 5 and r#>>'{friends,0,tag}' = v_code, 'friends see each other';
    assert json_array_length(r->'asks') = 0, 'the request is gone';
    -- Both ask each other
    perform public.friend_ask(ai, ak, ci, ''); perform public.friend_ask(ci, ck, ai, '');
    assert json_array_length(public.circle_sync(ci, ck, '{}')->'friends') = 1, 'two requests are one friendship';
    -- A no is quiet, and holds for a while
    perform public.friend_ask(di, dk, ai, 'Hi'); perform public.friend_reply(ai, ak, di, false); perform public.friend_ask(di, dk, ai, 'Hi again');
    assert json_array_length(public.circle_sync(ai, ak, '{}')->'asks') = 0 and json_array_length(public.circle_sync(di, dk, '{}')->'asks') = 1, 'the one who asked does not learn it';

    -- Privacy between friends
    perform public.profile_set(bi, bk, 'I fish.', 'everyone', 'nobody', 'nobody');
    r := public.circle_sync(ai, ak, '{}');
    select x into p from json_array_elements(r->'friends') x where x->>'id' = bi::text;
    assert p->>'name' = 'Bor' and p->>'card' is null and p->>'sheet' is null and p->>'about' = '' and p->>'idle_seconds' is null, 'closed means closed';
    perform public.profile_set(bi, bk, 'I fish.', 'everyone', 'friends', 'nobody');
    select x into p from json_array_elements(public.circle_sync(ai, ak, '{}')->'friends') x where x->>'id' = bi::text;
    assert p#>>'{card,level}' = '7' and p#>>'{card,place}' is null and p#>>'{sheet,region}' is null and p->>'idle_seconds' is null, 'hiding when one plays also hides where';
    assert json_array_length(public.circle_sync(ei, ek, '{}')->'friends') = 0, 'a stranger has no friends in here';

    -- Messages
    perform public.message_send(ai, ak, m, bi, '  Boat tomorrow?  '); perform public.message_send(ai, ak, m, bi, 'Boat tomorrow?');
    select x into p from json_array_elements(public.circle_sync(bi, bk, '{}')->'friends') x where x->>'id' = ai::text;
    assert (p->>'unread')::int = 1, 'one unread message';
    r := public.messages_get(bi, bk, ai, 0);
    assert json_array_length(r) = 1 and r#>>'{0,text}' = 'Boat tomorrow?' and not (r#>>'{0,mine}')::boolean, 'it arrived once';
    assert json_array_length(public.messages_get(bi, bk, ai, (r#>>'{0,seq}')::bigint)) = 0, 'only news';
    select x into p from json_array_elements(public.circle_sync(bi, bk, '{}')->'friends') x where x->>'id' = ai::text;
    assert (p->>'unread')::int = 0, 'read';
    begin perform public.messages_get(ci, ck, bi, 0); raise 'read'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    begin for i in 1..25 loop perform public.message_send(ai, ak, gen_random_uuid(), bi, 'spam'); end loop; raise 'sent'; exception when others then assert sqlerrm = 'too_many', sqlerrm; end;

    -- Gifts and trades
    perform public.gift_give(ai, ak, u, bi, 'remedy', 2, 'here'); perform public.gift_give(ai, ak, u, bi, 'remedy', 2, 'here');
    begin perform public.gift_give(ci, ck, gen_random_uuid(), bi, 'remedy', 1, ''); raise 'sent'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    assert json_array_length(public.duo_sync(bi, bk, '{"name":"Bor","level":7,"place":"harbour"}', '{}', '{}', 0)->'gifts') = 1 and public.circle_sync(bi, bk, '{}')#>>array['givers', u::text] = 'Ana', 'a gift without travelling together';
    perform public.trade_offer(ai, ak, t, bi, 'branch.oak', 3, 'coins', 20); perform public.trade_offer(ai, ak, t, bi, 'branch.oak', 3, 'coins', 20);
    begin perform public.trade_offer(ci, ck, gen_random_uuid(), bi, 'x', 1, 'y', 1); raise 'sent'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    begin perform public.trade_offer(ai, ak, gen_random_uuid(), bi, 'x', 0, 'y', 1); raise 'sent'; exception when check_violation then null; end;
    begin perform public.trade_end(ai, ak, t, 'done'); raise 'done'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    assert public.trade_end(ci, ck, t, 'done')->>'state' = 'withdrawn' and public.circle_sync(ai, ak, '{}')#>>'{trades,0,state}' = 'open', 'a third one has no part in it';
    assert public.trade_end(bi, bk, t, 'done')->>'state' = 'done' and public.trade_end(bi, bk, t, 'done')->>'state' = 'done' and public.trade_end(ai, ak, t, 'withdrawn')->>'state' = 'done', 'the first answer counts';

    -- A party of three out of four, and then a duel
    perform public.friend_ask(ai, ak, ei, ''); perform public.friend_reply(ei, ek, ai, true);
    begin perform public.party_open(ai, ak, 4, '{}', 'guardian', 4, array[di]); raise 'called'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    s := public.party_open(ai, ak, 4, '{"level":9}', 'guardian', 4, array[bi, ci, ei]);
    assert (s->>'gathering')::boolean and public.circle_sync(bi, bk, '{}')#>>'{calls,0,foe}' = 'guardian' and json_array_length(public.circle_sync(di, dk, '{}')->'calls') = 0, 'only the invited hear it';
    begin perform public.party_join(di, dk, (s->>'session_id')::uuid, 4, '{}'); raise 'joined'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;
    begin perform public.coop_join(di, dk, s->>'code', 4); raise 'joined'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;
    begin perform public.party_join(bi, bk, (s->>'session_id')::uuid, 3, '{}'); raise 'joined'; exception when others then assert sqlerrm = 'other_version', sqlerrm; end;
    begin perform public.party_start(ai, ak, (s->>'session_id')::uuid); raise 'started'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    perform public.party_join(ci, ck, (s->>'session_id')::uuid, 4, '{}'); perform public.party_join(bi, bk, (s->>'session_id')::uuid, 4, '{}'); r := public.party_join(ei, ek, (s->>'session_id')::uuid, 4, '{}');
    assert (r->>'seat')::int = 3 and not (public.coop_poll(ei, ek, (s->>'session_id')::uuid, 0)->>'playing')::boolean, 'full, and still waiting for the host';
    begin perform public.coop_act(ei, ek, (s->>'session_id')::uuid, 1, 'ATTACK'); raise 'moved'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    perform public.party_leave(ci, ck, (s->>'session_id')::uuid);
    begin perform public.party_start(bi, bk, (s->>'session_id')::uuid); raise 'started'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    r := public.party_start(ai, ak, (s->>'session_id')::uuid);
    assert (r->>'size')::int = 3 and not (r->>'gathering')::boolean, 'three came';
    r := public.coop_poll(ei, ek, (s->>'session_id')::uuid, 0);
    assert (r->>'playing')::boolean and (r->>'seat')::int = 2 and (r->>'size')::int = 3 and r#>>'{members,1,name}' = 'Bor', 'seats without a hole';
    begin perform public.party_join(ci, ck, (s->>'session_id')::uuid, 4, '{}'); raise 'joined'; exception when others then assert sqlerrm = 'session_full', sqlerrm; end;
    perform public.party_leave(ai, ak, (s->>'session_id')::uuid);
    assert (public.coop_poll(bi, bk, (s->>'session_id')::uuid, 0)->>'playing')::boolean, 'a party that has begun goes on';
    s := public.party_open(bi, bk, 1, '{}', 'duel', 2, array[ai]);
    assert not (s->>'gathering')::boolean and public.circle_sync(ai, ak, '{}')#>>'{calls,0,name}' = 'Bor', 'a duel is a call as well';
    perform public.party_join(ai, ak, (s->>'session_id')::uuid, 1, '{}');
    assert (public.coop_poll(bi, bk, (s->>'session_id')::uuid, 0)->>'playing')::boolean and json_array_length(public.circle_sync(ai, ak, '{}')->'calls') = 1 and json_array_length(public.circle_sync(ei, ek, '{}')->'calls') = 0, 'and begins with the second one, who can come back to it';

    -- Contests
    perform public.contest_enter(ai, ak, d, 'fishing', 180); perform public.contest_enter(ai, ak, d, 'fishing', 250); perform public.contest_enter(ai, ak, d + 40, 'fishing', 250);
    r := public.circle_sync(bi, bk, '{}');
    assert json_array_length(r->'entries') = 1 and r#>>'{entries,0,points}' = '180', 'the first result counts';
    assert json_array_length(public.circle_sync(di, dk, '{}')->'entries') = 0, 'strangers do not see it';

    -- Blocking
    perform public.trade_offer(ai, ak, gen_random_uuid(), bi, 'branch.oak', 1, 'coins', 1);
    s := public.party_open(bi, bk, 1, '{}', 'duel', 2, array[ai]);
    perform public.person_block(bi, bk, ai, true); perform public.person_block(bi, bk, ai, true);
    r := public.circle_sync(ai, ak, '{}');
    assert json_array_length(r->'calls') = 0, 'an open call ends as well';
    assert not exists (select 1 from json_array_elements(r->'friends') x where x->>'id' = bi::text) and not exists (select 1 from json_array_elements(r->'trades') x where x->>'state' = 'open'), 'the friendship and open trades are over';
    assert json_array_length(public.people_find(ai, ak, v_code)) = 0 and json_array_length(public.people_find(ai, ak, 'bor_k')) = 0 and json_array_length(public.people_find(bi, bk, r#>>'{me,tag}')) = 0, 'they do not find each other';
    perform public.friend_ask(ai, ak, bi, 'please');
    r := public.circle_sync(bi, bk, '{}');
    assert json_array_length(r->'asks') = 0 and json_array_length(r->'blocked') = 1 and json_array_length(r->'entries') = 0, 'and nothing arrives';
    begin perform public.message_send(ai, ak, gen_random_uuid(), bi, 'please'); raise 'sent'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    begin perform public.gift_give(ai, ak, gen_random_uuid(), bi, 'remedy', 1, ''); raise 'sent'; exception when others then assert sqlerrm = 'no_friend', sqlerrm; end;
    perform public.person_block(bi, bk, ai, false);
    assert json_array_length(public.people_find(ai, ak, v_code)) = 1 and json_array_length(public.circle_sync(bi, bk, '{}')->'friends') = 0, 'taking it back brings nobody back';

    -- Reports
    u := gen_random_uuid(); perform public.person_report(bi, bk, u, ai, 'insult', m); perform public.person_report(bi, bk, u, ai, 'insult', m);
    begin perform public.person_report(bi, bk, gen_random_uuid(), ai, 'boring', null); raise 'sent'; exception when check_violation then null; end;

    -- Travelling together makes friends, and the end of a friendship ends the travelling
    v_code := public.duo_invite(di, dk)->>'code'; perform public.duo_join(ei, ek, v_code);
    r := public.circle_sync(di, dk, '{}');
    assert (r#>>'{friends,0,companion}')::boolean, 'the companion is a friend';
    perform public.duo_leave(di, dk);
    r := public.circle_sync(di, dk, '{}');
    assert json_array_length(r->'friends') = 1 and not (r#>>'{friends,0,companion}')::boolean, 'and stays one';
    v_code := public.duo_invite(di, dk)->>'code'; perform public.duo_join(ei, ek, v_code); perform public.friend_end(ei, ek, di);
    assert public.duo_sync(di, dk, '{"name":"Dan"}', '{}', '{}', 0)->>'duo' is null, 'no companion without a friendship';

    -- The way back
    v_code := public.recovery_make(ai, ak)->>'code';
    begin perform public.recovery_use('NOPE'); raise 'in'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;
    p := public.recovery_use(lower(substr(v_code, 1, 5) || '-' || substr(v_code, 6)));
    assert (p->>'player_id')::uuid = ai and public.circle_sync(ai, p->>'secret', '{}')#>>'{me,recovery}' = 'true', 'a new device for the same player';
    perform public.recovery_make(ai, ak);
    begin perform public.recovery_use(v_code); raise 'in'; exception when others then assert sqlerrm = 'code_not_found', sqlerrm; end;
    perform public.circle_sync(ai, ak, '{}');

    -- Leaving for good takes everything along
    perform public.friend_ask(ci, ck, ei, ''); perform public.friend_reply(ei, ek, ci, true); perform public.message_send(ci, ck, gen_random_uuid(), ei, 'Bye'); perform public.trade_offer(ei, ek, gen_random_uuid(), ci, 'x', 1, 'y', 1);
    v_code := public.duo_invite(ci, ck)->>'code'; perform public.duo_join(ei, ek, v_code);
    begin perform public.account_delete(ci, ek); raise 'gone'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    perform public.account_delete(ci, ck);
    begin perform public.circle_sync(ci, ck, '{}'); raise 'in'; exception when others then assert sqlerrm = 'not_allowed', sqlerrm; end;
    r := public.circle_sync(ei, ek, '{}');
    assert not exists (select 1 from json_array_elements(r->'friends') x where x->>'id' = ci::text) and json_array_length(r->'trades') = 0 and public.duo_sync(ei, ek, '{"name":"Eva"}', '{}', '{}', 0)->>'duo' is null, 'nothing is left of somebody who went';
    assert json_array_length(public.people_find(ei, ek, 'borx')) = 0, 'and nobody finds them';

    insert into result values ('all checks passed');
end $$;
select note from result;
rollback;
