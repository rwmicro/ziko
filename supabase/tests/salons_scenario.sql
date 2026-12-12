-- Scénario des salons (Plus pour animer, scène de six, mains levées, épingles, rappels, blocage, jetons),
-- à lancer sur une base locale chargée avec les migrations. Ne pas lancer sur le projet Supabase.
\set ON_ERROR_STOP 1
insert into auth.users values
 ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'),
 ('00000000-0000-0000-0000-00000000000c'), ('00000000-0000-0000-0000-00000000000d'),
 ('00000000-0000-0000-0000-00000000000e');
insert into public.profiles (id, first_name, birth_date, time_zone, last_seen_at) values
 ('00000000-0000-0000-0000-00000000000a', 'Martin', '1999-03-14', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000b', 'Ayu', '2001-07-09', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000c', 'Budi', '1995-01-01', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000d', 'Sari', '1998-05-05', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000e', 'Kevin', '1997-02-02', 'Asia/Singapore', now());
-- Ayu a l'abonnement Plus ; Martin non.
insert into public.subscriptions (user_id, plan, platform, status, expires_at)
values ('00000000-0000-0000-0000-00000000000b', 'yearly', 'ios', 'active', now() + interval '1 year');
-- Kevin et Ayu se sont bloqués.
insert into public.blocks values ('00000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000e');

create function pg_temp.refused(sql text) returns text language plpgsql as $$
begin
    execute sql;
    raise exception 'NOT REFUSED: %', sql;
exception when others then
    if sqlerrm like 'NOT REFUSED%' then raise; end if;
    return 'refusé : ' || sqlerrm;
end $$;

create function pg_temp.check(ok boolean, what text) returns text language plpgsql as $$
begin
    if not coalesce(ok, false) then raise exception 'ÉCHEC : %', what; end if;
    return 'ok : ' || what;
end $$;

create function pg_temp.as_user(u text) returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-0000000000' || u, false);
end $$;

set role authenticated;

\echo 'Les tables restent fermées, les fonctions du serveur aussi'
select pg_temp.as_user('0a');
select pg_temp.refused('select * from public.salons');
select pg_temp.refused('select * from public.salon_members');
select pg_temp.refused('select * from public.salon_pins');
select pg_temp.refused('select * from public.salon_room_for(gen_random_uuid(), auth.uid())');
select pg_temp.refused('select public.expire_salons()');
select pg_temp.refused('select public.queue_salon_reminders()');

\echo 'Animer est réservé à Plus'
select pg_temp.refused($$select public.open_salon('lesson', 'Le subjonctif', 'fr')$$);

\echo 'Ayu prévoit un salon dans 8 minutes ; Martin demande un rappel'
select pg_temp.as_user('0b');
select pg_temp.refused($$select public.open_salon('party', 'Fête', 'id')$$);
select pg_temp.refused($$select public.open_salon('lesson', 'x', 'id')$$);
select pg_temp.refused($$select public.open_salon('lesson', 'Bahasa gaul', 'indonésien')$$);
select public.open_salon('lesson', 'Cuisiner un rendang', 'id', 'A2', now() + interval '8 minutes') as planned \gset
select pg_temp.as_user('0a');
select pg_temp.check((select not l.live and not l.mine from public.salons_list() l where l.id = :'planned'), 'Martin voit le salon prévu');
select public.set_salon_reminder(:'planned', true);
select pg_temp.check((select l.reminded from public.salons_list() l where l.id = :'planned'), 'rappel noté');
select pg_temp.refused(format('select public.join_salon(%L)', :'planned'));

\echo 'Kevin, bloqué par Ayu, ne voit rien'
select pg_temp.as_user('0e');
select pg_temp.check(not exists (select 1 from public.salons_list() l where l.id = :'planned'), 'invisible pour Kevin');
select pg_temp.refused(format('select public.set_salon_reminder(%L, true)', :'planned'));

\echo 'Rappel 10 minutes avant, une seule fois'
reset role;
select public.queue_salon_reminders();
select public.queue_salon_reminders();
select pg_temp.check((select count(*) = 1 from public.push_outbox
                       where kind = 'salon_soon' and user_id = '00000000-0000-0000-0000-00000000000a'), 'un rappel pour Martin');
set role authenticated;

\echo 'Ayu commence : Martin est prévenu, le salon passe en direct'
select pg_temp.as_user('0c');
select pg_temp.refused(format('select public.start_salon(%L)', :'planned'));
select pg_temp.as_user('0b');
select public.start_salon(:'planned');
select pg_temp.refused($$select public.open_salon('culture', 'Deux salons à la fois', 'id')$$);
reset role;
select pg_temp.check((select count(*) = 1 from public.push_outbox
                       where kind = 'salon_live' and user_id = '00000000-0000-0000-0000-00000000000a'), 'Martin est prévenu');
select pg_temp.check((select room = 'salon-' || :'planned' and can_publish
                        from public.salon_room_for(:'planned', '00000000-0000-0000-0000-00000000000b')), 'Ayu a le micro');
select pg_temp.check(not exists (select 1 from public.salon_room_for(:'planned', '00000000-0000-0000-0000-00000000000a')),
                     'pas de jeton avant d''entrer');
set role authenticated;

\echo 'Martin, Budi et Sari entrent en écoute'
select pg_temp.as_user('0a');
select pg_temp.check(public.join_salon(:'planned') = 'listener', 'Martin écoute');
select pg_temp.as_user('0c');
select public.join_salon(:'planned');
select pg_temp.as_user('0d');
select public.join_salon(:'planned');
select pg_temp.as_user('0e');
select pg_temp.refused(format('select public.join_salon(%L)', :'planned'));
reset role;
select pg_temp.check((select not can_publish from public.salon_room_for(:'planned', '00000000-0000-0000-0000-00000000000a')),
                     'Martin n''a pas le micro');
set role authenticated;
select pg_temp.as_user('0a');
select pg_temp.check((select l.listeners = 4 and l.live from public.salons_list() l where l.id = :'planned'), 'quatre dans la salle');
select pg_temp.check((public.salon_poll(:'planned') -> 'me' ->> 'role') = 'listener', 'la salle dit « en écoute »');

\echo 'Seule l''animatrice invite, épingle et retire'
select pg_temp.refused(format('select public.invite_to_stage(%L, %L)', :'planned', '00000000-0000-0000-0000-00000000000c'));
select pg_temp.refused(format($$select public.pin_salon_word(%L, 'gue')$$, :'planned'));
select pg_temp.refused(format('select public.remove_from_salon(%L, %L)', :'planned', '00000000-0000-0000-0000-00000000000c'));

\echo 'Martin lève la main, Ayu l''invite, il monte sur scène'
select public.raise_hand(:'planned', true);
select pg_temp.as_user('0b');
select pg_temp.check((select bool_or((m ->> 'hand_raised_at') is not null)
                        from jsonb_array_elements(public.salon_poll(:'planned') -> 'members') m), 'Ayu voit la main levée');
select public.invite_to_stage(:'planned', '00000000-0000-0000-0000-00000000000a');
select pg_temp.as_user('0c');
select pg_temp.refused(format('select public.answer_stage_invite(%L, true)', :'planned'));
select pg_temp.as_user('0a');
select pg_temp.check((public.salon_poll(:'planned') -> 'me' ->> 'invited')::boolean, 'Martin voit l''invitation');
select pg_temp.check(public.answer_stage_invite(:'planned', true) = 'speaker', 'Martin monte');
reset role;
select pg_temp.check((select can_publish from public.salon_room_for(:'planned', '00000000-0000-0000-0000-00000000000a')),
                     'Martin a maintenant le micro');
select pg_temp.check((select can_publish from public.salon_member_state(:'planned', '00000000-0000-0000-0000-00000000000a',
                                                                         '00000000-0000-0000-0000-00000000000a')),
                     'il peut demander l''application de son propre rôle');
select pg_temp.check(not exists (select 1 from public.salon_member_state(:'planned', '00000000-0000-0000-0000-00000000000c',
                                                                          '00000000-0000-0000-0000-00000000000a')),
                     'Budi ne peut rien demander pour Martin');
set role authenticated;

\echo 'La scène compte six places au plus'
reset role;
insert into auth.users select ('00000000-0000-0000-0000-0000000001' || lpad(n::text, 2, '0'))::uuid from generate_series(1, 5) n;
insert into public.profiles (id, first_name, birth_date)
    select ('00000000-0000-0000-0000-0000000001' || lpad(n::text, 2, '0'))::uuid, 'Invité ' || n, '1990-01-01'
      from generate_series(1, 5) n;
insert into public.salon_members (salon_id, user_id, role)
    select :'planned', ('00000000-0000-0000-0000-0000000001' || lpad(n::text, 2, '0'))::uuid, 'speaker'
      from generate_series(1, 4) n;
insert into public.salon_members (salon_id, user_id) values (:'planned', '00000000-0000-0000-0000-000000000105');
set role authenticated;
select pg_temp.as_user('0b');
select pg_temp.refused(format('select public.invite_to_stage(%L, %L)', :'planned', '00000000-0000-0000-0000-000000000105'));
reset role;
delete from public.salon_members where user_id::text like '00000000-0000-0000-0000-0000000001%';
set role authenticated;

\echo 'Ayu épingle un mot, Martin le voit'
select pg_temp.as_user('0b');
select public.pin_salon_word(:'planned', 'gue / lo', 'je / tu, en familier à Jakarta');
select pg_temp.as_user('0a');
select pg_temp.check((public.salon_poll(:'planned') -> 'pins' -> 0 ->> 'term') = 'gue / lo', 'le mot épinglé arrive');

\echo 'Ayu fait redescendre Martin, puis retire Budi'
select pg_temp.as_user('0b');
select public.leave_stage(:'planned', '00000000-0000-0000-0000-00000000000a');
select public.remove_from_salon(:'planned', '00000000-0000-0000-0000-00000000000c');
select pg_temp.as_user('0a');
select pg_temp.check((public.salon_poll(:'planned') -> 'me' ->> 'role') = 'listener', 'Martin est redescendu');
select pg_temp.as_user('0c');
select pg_temp.check((public.salon_poll(:'planned') -> 'me' ->> 'removed')::boolean, 'Budi sait qu''il est retiré');
select pg_temp.refused(format('select public.join_salon(%L)', :'planned'));
select pg_temp.check(not exists (select 1 from public.salons_list() l where l.id = :'planned'), 'le salon disparaît de sa liste');
reset role;
select pg_temp.check((select removed from public.salon_member_state(:'planned', '00000000-0000-0000-0000-00000000000b',
                                                                     '00000000-0000-0000-0000-00000000000c')),
                     'la fonction Edge sait qu''il faut le sortir de la salle');
set role authenticated;

\echo 'Le temps passé se compte'
reset role;
update public.salon_members set last_seen_at = now() - interval '30 seconds'
 where salon_id = :'planned' and user_id = '00000000-0000-0000-0000-00000000000a';
set role authenticated;
select pg_temp.as_user('0a');
select public.salon_poll(:'planned');
select public.follow_salon_host('00000000-0000-0000-0000-00000000000b', true);
select public.leave_salon(:'planned');
select pg_temp.check((public.salon_recap(:'planned') ->> 'listened_seconds')::int >= 29, 'au moins 30 s d''écoute');
select pg_temp.check((public.salon_recap(:'planned') ->> 'following')::boolean, 'Martin suit Ayu');
select pg_temp.check(jsonb_array_length(public.salon_recap(:'planned') -> 'pins') = 1, 'le bilan reprend le mot épinglé');
select pg_temp.as_user('0d');
select pg_temp.refused(format('select public.salon_recap(%L)', gen_random_uuid()));

\echo 'Ayu part : le salon se termine'
select pg_temp.as_user('0b');
select public.leave_salon(:'planned');
select pg_temp.as_user('0a');
select pg_temp.check(not exists (select 1 from public.salons_list() l where l.id = :'planned'), 'plus dans la liste');
select pg_temp.refused(format('select public.join_salon(%L)', :'planned'));

\echo 'Un salon ouvert tout de suite prévient les personnes qui suivent Ayu'
select pg_temp.as_user('0b');
select public.open_salon('culture', 'Le Nouvel An chinois à Medan', 'fr', null) as live2 \gset
reset role;
select pg_temp.check((select count(*) = 1 from public.push_outbox
                       where kind = 'salon_live' and payload ->> 'salon_id' = :'live2'), 'Martin, qui la suit, est prévenu');

\echo 'Animatrice disparue depuis 2 minutes : le salon se ferme tout seul'
update public.salon_members set last_seen_at = now() - interval '3 minutes'
 where salon_id = :'live2' and user_id = '00000000-0000-0000-0000-00000000000b';
update public.salons set started_at = now() - interval '5 minutes' where id = :'live2';
set role authenticated;
select pg_temp.as_user('0a');
select pg_temp.check(not exists (select 1 from public.salons_list() l where l.id = :'live2'), 'salon fermé');

\echo 'Trois salons prévus au plus'
select pg_temp.as_user('0b');
select public.open_salon('conversation', 'Café des débutants 1', 'id', null, now() + interval '1 day');
select public.open_salon('conversation', 'Café des débutants 2', 'id', null, now() + interval '2 days');
select public.open_salon('conversation', 'Café des débutants 3', 'id', null, now() + interval '2 days');
select pg_temp.refused($$select public.open_salon('conversation', 'Café des débutants 4', 'id', null, now() + interval '3 days')$$);
reset role;

\echo 'Un mot épinglé va au carnet avec la source « salon »'
set role authenticated;
select pg_temp.as_user('0a');
select public.add_to_notebook('santai aja', 'id', 'détends-toi', null, 'salon', 'Bahasa gaul') is not null as ok \gset
select pg_temp.check(exists (select 1 from public.my_notebook() n
                             where n.term = 'santai aja' and n.source = 'salon' and n.source_name = 'Bahasa gaul'),
                     'mot au carnet, source salon');
reset role;
