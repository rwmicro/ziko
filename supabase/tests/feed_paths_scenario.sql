-- Scénario Fil, carnet, avis, parcours, missions et défis à deux.
-- À lancer sur une base locale, jamais sur Supabase.
\set ON_ERROR_STOP 1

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
    perform set_config('request.jwt.claim.sub', u, false);
end $$;

-- a = Ana (française, apprend l'indonésien A2), b = Budi (indonésien, apprend le français A2),
-- c = Citra (indonésienne, pas partenaire), d = Dewi (indonésienne, n'accepte que les profils vérifiés)
insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000000a1'), ('00000000-0000-0000-0000-0000000000b1'),
 ('00000000-0000-0000-0000-0000000000c1'), ('00000000-0000-0000-0000-0000000000d1');
insert into public.profiles (id, first_name, birth_date, city, time_zone) values
 ('00000000-0000-0000-0000-0000000000a1', 'Ana', '1995-01-01', 'Lyon', 'Europe/Paris'),
 ('00000000-0000-0000-0000-0000000000b1', 'Budi', '1996-02-02', 'Bandung', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000000c1', 'Citra', '1997-03-03', 'Jakarta', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000000d1', 'Dewi', '1998-04-04', 'Medan', 'Asia/Jakarta');
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000000a1', 'fr', true, null),
 ('00000000-0000-0000-0000-0000000000a1', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-0000000000b1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000000b1', 'fr', false, 'A2'),
 ('00000000-0000-0000-0000-0000000000c1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000000c1', 'fr', false, 'A1'),
 ('00000000-0000-0000-0000-0000000000d1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000000d1', 'fr', false, 'A1');
update public.profiles set contact_policy = 'verified' where id = '00000000-0000-0000-0000-0000000000d1';
insert into public.conversations (id, requested_by, status) values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000a1', 'accepted');
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000a1'),
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000b1');

\echo 'Qui peut m''écrire : Dewi n''accepte que les profils vérifiés'
insert into public.conversations (id, requested_by) values
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000a1');
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000a1');
select pg_temp.refused($$insert into public.conversation_members (conversation_id, user_id) values ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000d1')$$);
update public.profiles set is_verified = true where id = '00000000-0000-0000-0000-0000000000a1';
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000d1');

create temp table ids as select slug, id from public.notes union all select slug, id from public.missions;
grant select on ids to authenticated;

set role authenticated;

\echo 'Les tables sont fermées'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.refused($$select * from public.posts$$);
select pg_temp.refused($$insert into public.posts (author_id, language, body) values ('00000000-0000-0000-0000-0000000000a1', 'id', 'x')$$);
select pg_temp.refused($$select * from public.notebook_entries$$);
select pg_temp.refused($$select * from public.notes$$);
update public.user_languages set level = 'C1' where user_id = '00000000-0000-0000-0000-0000000000b1';
select pg_temp.check((select level from public.user_languages where user_id = '00000000-0000-0000-0000-0000000000b1' and not is_native) = 'A2', 'le niveau des autres ne bouge pas');

\echo 'Ana publie en indonésien ; une langue qu''elle ne parle pas est refusée'
select public.create_post('00000000-0000-0000-0000-00000000aa01', 'id', 'text', 'Saya sudah makan nasi goreng kemarin.');
select pg_temp.refused($$select public.create_post(null, 'es', 'text', 'Hola')$$);
select pg_temp.refused($$select public.create_post(null, 'id', 'photo', 'x', '00000000-0000-0000-0000-0000000000b1/x.jpg')$$);
select public.create_post('00000000-0000-0000-0000-00000000aa02', 'id', 'text', 'Hanya untuk partner.', p_partners_only => true);

\echo 'Budi la voit dans « À corriger », Citra ne voit pas la publication réservée aux partenaires'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b1');
select pg_temp.check((select count(*) from public.feed('to_correct')) = 2, 'Budi a deux publications à corriger');
select pg_temp.check((select count(*) from public.feed('partners')) = 2, 'les deux dans « Mes partenaires »');
select pg_temp.as_user('00000000-0000-0000-0000-0000000000c1');
select pg_temp.check((select count(*) from public.feed('to_correct')) = 1, 'Citra n''en voit qu''une');

\echo 'Budi corrige et aime ; on ne corrige pas sa propre publication'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b1');
select public.correct_post('00000000-0000-0000-0000-00000000aa01', 'Saya sudah makan nasi goreng kemarin.', 'Kemarin saya makan nasi goreng.');
select pg_temp.check(public.like_post('00000000-0000-0000-0000-00000000aa01', true) = 1, 'un j''aime');
select pg_temp.check((select count(*) from public.feed('to_correct')) = 1, 'la publication corrigée quitte « À corriger »');
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.refused($$select public.correct_post('00000000-0000-0000-0000-00000000aa01', 'a', 'b')$$);
select pg_temp.check((select corrections from public.feed('mine') where id = '00000000-0000-0000-0000-00000000aa01') = 1, 'Ana voit la correction');
select pg_temp.check((select last_correction ->> 'author' from public.feed('mine') where id = '00000000-0000-0000-0000-00000000aa01') = 'Budi', 'et qui l''a faite');
select pg_temp.check((select count(*) from public.post_corrections_of('00000000-0000-0000-0000-00000000aa01')) = 1, 'liste des corrections');

\echo 'Citra signale et bloque Ana : la publication disparaît pour elle'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000c1');
select public.report_post('00000000-0000-0000-0000-00000000aa01', 'mockery', null, true);
select pg_temp.check((select count(*) from public.feed('to_correct')) = 0, 'plus rien à corriger venant d''Ana');
select pg_temp.refused($$select public.report_post('00000000-0000-0000-0000-00000000aa01', 'nope')$$);

\echo 'Carnet : garder, réviser, compter'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.add_to_notebook('madrugar', 'id', 'se lever tôt', null, 'call', 'Budi');
select public.add_to_notebook('Madrugar', 'id', 'se lever très tôt');
select public.add_to_notebook('seru banget', 'id', 'c''était génial', null, 'correction', 'Budi');
select pg_temp.check((select count(*) from public.my_notebook()) = 2, 'un même mot n''est gardé qu''une fois');
select public.review_word((select id from public.my_notebook() where term = 'seru banget'), true);
select pg_temp.check((select count(*) from public.my_notebook(true)) = 1, 'un mot reste à revoir');
select pg_temp.check((public.profile_summary('00000000-0000-0000-0000-0000000000a1') ->> 'words')::int = 2, 'deux mots au carnet');

\echo 'Avis : seulement entre partenaires'
select public.leave_review('00000000-0000-0000-0000-0000000000b1', 5, 'Patient et drôle');
select pg_temp.refused($$select public.leave_review('00000000-0000-0000-0000-0000000000c1', 5)$$);
select pg_temp.check((public.profile_summary('00000000-0000-0000-0000-0000000000b1') ->> 'reviews')::int = 1, 'Budi a un avis');

\echo 'Parcours A2 d''Ana : notes et missions'
select pg_temp.check((public.my_path() ->> 'total')::int = 8, 'huit étapes en A2');
select pg_temp.check((select count(*) from public.notes_for_me()) >= 5, 'les notes pour Ana');
select public.mark_note_read((select id from ids where slug = 'id-sudah-belum'));
select public.mark_note_step((select id from ids where slug = 'id-sudah-belum'));
select pg_temp.check((public.my_path() ->> 'done')::int = 1, 'une étape faite');
select pg_temp.check((public.note_detail((select id from ids where slug = 'id-kamu-anda')) ->> 'can_improve')::boolean = false, 'Ana n''est pas native en indonésien');
select public.start_mission((select id from ids where slug = 'id-akhir-pekan'), '00000000-0000-0000-0000-0000000000b1');
select pg_temp.refused($$select public.start_mission((select id from ids where slug = 'id-akhir-pekan'), '00000000-0000-0000-0000-0000000000c1')$$);

reset role;
\echo 'Ana écrit dans la discussion : les expressions se cochent'
insert into public.messages (id, conversation_id, sender_id, body) values
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000a1', 'Hari Sabtu saya ke pantai, seru banget!'),
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000b1', 'Wah asyik!');
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.check(jsonb_array_length(public.mission_detail((select id from ids where slug = 'id-akhir-pekan')) -> 'attempt' -> 'found') = 2, 'deux expressions placées');

\echo 'Budi valide la mission, puis le passage en B1'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b1');
select pg_temp.check((select count(*) from public.partner_missions('00000000-0000-0000-0000-0000000000f1')) = 1, 'Budi voit la mission d''Ana');
select public.validate_mission((select attempt_id from public.partner_missions('00000000-0000-0000-0000-0000000000f1')));
select pg_temp.check(public.validate_level('00000000-0000-0000-0000-0000000000a1', 'id') = 'B1', 'Ana passe en B1');
select pg_temp.refused($$select public.validate_level('00000000-0000-0000-0000-0000000000a1', 'fr')$$);
select pg_temp.as_user('00000000-0000-0000-0000-0000000000c1');
select pg_temp.refused($$select public.validate_level('00000000-0000-0000-0000-0000000000a1', 'id')$$);

\echo 'Améliorer une note : deux natifs approuvent'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.refused($$select public.propose_note_change((select id from ids where slug = 'id-kamu-anda'), '[{"type":"p","text":"x"}]', '{accuracy}')$$);
select public.propose_note_change((select id from ids where slug = 'fr-avoir-la-flemme'),
    '[{"type":"p","text":"Avoir la flemme : malas."}]', '{accuracy}', 'Plus juste');
reset role;
insert into auth.users (id) values ('00000000-0000-0000-0000-0000000000e1');
insert into public.profiles (id, first_name, birth_date) values ('00000000-0000-0000-0000-0000000000e1', 'Élise', '1990-05-05');
insert into public.user_languages (user_id, language_code, is_native, level) values ('00000000-0000-0000-0000-0000000000e1', 'fr', true, null);
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000e1');
select pg_temp.check((select count(*) from public.proposals_to_review()) = 1, 'Élise peut relire');
select pg_temp.check(public.vote_proposal((select id from public.proposals_to_review()), true) = 'pending', 'une voix ne suffit pas');
reset role;
insert into auth.users (id) values ('00000000-0000-0000-0000-0000000000e2');
insert into public.profiles (id, first_name, birth_date) values ('00000000-0000-0000-0000-0000000000e2', 'Fred', '1991-06-06');
insert into public.user_languages (user_id, language_code, is_native, level) values ('00000000-0000-0000-0000-0000000000e2', 'fr', true, null);
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000e2');
select pg_temp.check(public.vote_proposal((select id from public.proposals_to_review()), true) = 'accepted', 'deux voix : publiée');
select pg_temp.check((public.note_detail((select id from ids where slug = 'fr-avoir-la-flemme')) ->> 'contributors')::int = 1, 'Ana devient contributrice');

\echo 'Défis à deux et semaine'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.check((public.my_duo() -> 'duo' ->> 'partner') = 'Budi', 'la série à deux est avec Budi');
select pg_temp.check((public.my_duo() -> 'duo' ->> 'messages')::int = 2, 'deux messages cette semaine');
select pg_temp.check((public.my_duo() -> 'duo' ->> 'me_today')::boolean, 'Ana a écrit aujourd''hui');
select pg_temp.check(jsonb_array_length(public.my_week() -> 'days') = 7, 'sept jours');
select pg_temp.check((select count(*) from public.my_blocked_users()) = 0, 'Ana n''a bloqué personne');
