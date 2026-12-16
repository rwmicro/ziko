-- Scénario : quota de traduction, mots notés depuis une discussion, révision des corrections et note
-- née d'un salon. À lancer sur une base locale chargée avec les migrations. Ne pas lancer sur Supabase.
\set ON_ERROR_STOP 1
insert into auth.users values
 ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'),
 ('00000000-0000-0000-0000-00000000000c'), ('00000000-0000-0000-0000-00000000000d');
insert into public.profiles (id, first_name, birth_date, time_zone, last_seen_at) values
 ('00000000-0000-0000-0000-00000000000a', 'Martin', '1999-03-14', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000b', 'Ayu', '2001-07-09', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000c', 'Budi', '1995-01-01', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000d', 'Sari', '1998-05-05', 'Asia/Jakarta', now());
insert into public.user_languages values
 ('00000000-0000-0000-0000-00000000000a', 'fr', true, null),
 ('00000000-0000-0000-0000-00000000000a', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-00000000000b', 'id', true, null),
 ('00000000-0000-0000-0000-00000000000b', 'fr', false, 'B1'),
 ('00000000-0000-0000-0000-00000000000c', 'id', true, null),
 ('00000000-0000-0000-0000-00000000000d', 'id', true, null);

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

\echo 'Quota de traduction : réservé au serveur, 20 000 caractères par jour sans Plus'
select pg_temp.check(public.use_translation_quota('00000000-0000-0000-0000-00000000000a', 19000), 'premier lot accepté');
select pg_temp.check(not public.use_translation_quota('00000000-0000-0000-0000-00000000000a', 2000), 'dépassement refusé');
select pg_temp.check(public.use_translation_quota('00000000-0000-0000-0000-00000000000a', 1000), 'le reste passe');
select pg_temp.check(not public.use_translation_quota('00000000-0000-0000-0000-00000000000a', 0), 'zéro caractère refusé');
select pg_temp.check((select chars = 20000 from public.translation_usage
                       where user_id = '00000000-0000-0000-0000-00000000000a'), 'compteur du jour');

\echo 'Une discussion acceptée : Martin écrit, Ayu le corrige'
insert into public.conversations (id, requested_by, status)
values ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'accepted');
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a'),
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000b');
insert into public.messages (id, conversation_id, sender_id, body) values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000c1',
  '00000000-0000-0000-0000-00000000000a', 'Saya sudah makan nasi kemarin');
insert into public.messages (id, conversation_id, sender_id, kind, body, reply_to_id) values
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000c1',
  '00000000-0000-0000-0000-00000000000b', 'correction',
  '{"original":"Saya sudah makan nasi kemarin","corrected":"Kemarin saya makan nasi","note":"« sudah » + passé : on l''évite"}',
  '00000000-0000-0000-0000-0000000000f1');
-- Une publication de Martin, corrigée par Budi.
insert into public.posts (id, author_id, language, body) values
 ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-00000000000a', 'id', 'Aku suka sekali makan pedas');
insert into public.post_corrections (post_id, author_id, original, corrected) values
 ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-00000000000c',
  'Aku suka sekali makan pedas', 'Aku suka sekali makanan pedas');

set role authenticated;

\echo 'Les tables et le quota restent fermés'
select pg_temp.as_user('0a');
select pg_temp.refused('select * from public.translation_usage');
select pg_temp.refused($$select public.use_translation_quota(auth.uid(), 10)$$);
select pg_temp.refused($$select public.try_jsonb('{}')$$);

\echo 'Martin révise ses corrections : celle du chat et celle de sa publication'
select pg_temp.check((select count(*) = 2 from public.my_corrections()), 'deux corrections');
select pg_temp.check((select corrected = 'Kemarin saya makan nasi' and author = 'Ayu' and language = 'id'
                       and note like '%sudah%' from public.my_corrections() where id like 'm:%'), 'correction du chat');
select pg_temp.check((select author = 'Budi' and language = 'id' from public.my_corrections() where id like 'p:%'),
                     'correction de la publication');

\echo 'Ayu ne voit pas les corrections de Martin, et pas les siennes envoyées'
select pg_temp.as_user('0b');
select pg_temp.check(not exists (select 1 from public.my_corrections()), 'rien pour Ayu');

\echo 'Un mot noté depuis une discussion'
select pg_temp.as_user('0a');
select public.add_to_notebook('kemarin', 'id', 'hier', 'Kemarin saya makan nasi', 'chat', 'Ayu');
select pg_temp.check((select count(*) = 1 from public.my_notebook() where term = 'kemarin'), 'mot rangé');
select pg_temp.refused($$select public.add_to_notebook('x', 'id', null, null, 'nimporte', null)$$);

\echo 'Un salon fini devient une note : seulement par son animateur'
reset role;
insert into public.salons (id, host_id, kind, title, language, level, started_at, ended_at) values
 ('00000000-0000-0000-0000-0000000000e1', '00000000-0000-0000-0000-00000000000b', 'culture',
  'Le Nouvel An à Medan', 'id', 'A2', now() - interval '1 hour', now() - interval '5 minutes'),
 ('00000000-0000-0000-0000-0000000000e2', '00000000-0000-0000-0000-00000000000b', 'lesson',
  'Salon en cours', 'id', null, now() - interval '10 minutes', null);
set role authenticated;

select pg_temp.as_user('0a');
select pg_temp.refused($$select public.propose_salon_note('00000000-0000-0000-0000-0000000000e1', 'Nouvel An', '[{"type":"p","text":"x"}]', 'fr')$$);
select pg_temp.as_user('0b');
select pg_temp.refused($$select public.propose_salon_note('00000000-0000-0000-0000-0000000000e2', 'Pas fini', '[{"type":"p","text":"x"}]', 'fr')$$);
select pg_temp.refused($$select public.propose_salon_note('00000000-0000-0000-0000-0000000000e1', 'NA', '[{"type":"p","text":"x"}]', 'fr')$$);
select pg_temp.refused($$select public.propose_salon_note('00000000-0000-0000-0000-0000000000e1', 'Nouvel An', '[]', 'fr')$$);
select public.propose_salon_note('00000000-0000-0000-0000-0000000000e1', 'Le Nouvel An à Medan',
  '[{"type":"p","text":"On fête **Imlek** en famille."},{"type":"examples","rows":[{"text":"Gong xi fa cai","detail":"Bonne année"}]}]',
  'fr') as note \gset
select pg_temp.refused($$select public.propose_salon_note('00000000-0000-0000-0000-0000000000e1', 'Encore', '[{"type":"p","text":"x"}]', 'fr')$$);

\echo 'Pas publiée tant que deux natifs ne l''ont pas validée'
select pg_temp.as_user('0a');
select pg_temp.check(not exists (select 1 from public.notes_for_me() n where n.id = :'note'), 'invisible pour Martin');
select pg_temp.as_user('0c');
select pg_temp.check(exists (select 1 from public.proposals_to_review() p where p.note_id = :'note'), 'Budi doit la relire');
select pg_temp.check(public.vote_proposal((select p.id from public.proposals_to_review() p where p.note_id = :'note'), true) = 'pending', 'un oui');
select pg_temp.as_user('0d');
select pg_temp.check(public.vote_proposal((select p.id from public.proposals_to_review() p where p.note_id = :'note'), true) = 'accepted', 'deux oui');
select pg_temp.as_user('0a');
select pg_temp.check(exists (select 1 from public.notes_for_me() n where n.id = :'note'), 'publiée pour Martin');
