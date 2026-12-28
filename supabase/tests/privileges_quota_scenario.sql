-- Scénario : droits exacts sur les conversations, plafond des demandes IA, clés de transcription d'un
-- appel. À lancer sur une base locale chargée avec les migrations. Ne pas lancer sur Supabase.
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

-- a et b s'appellent ; c n'a rien à voir avec eux.
insert into auth.users (id) values
 ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'),
 ('00000000-0000-0000-0000-00000000000c');
insert into public.profiles (id, first_name, birth_date, time_zone) values
 ('00000000-0000-0000-0000-00000000000a', 'Martin', '1999-03-14', 'Europe/Paris'),
 ('00000000-0000-0000-0000-00000000000b', 'Ayu', '2001-07-09', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-00000000000c', 'Budi', '1995-01-01', 'Asia/Jakarta');
insert into public.conversations (id, requested_by, status) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'accepted'),
 ('00000000-0000-0000-0000-0000000000c2', '00000000-0000-0000-0000-00000000000c', 'accepted');
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a'),
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000b'),
 ('00000000-0000-0000-0000-0000000000c2', '00000000-0000-0000-0000-00000000000c');
insert into public.messages (id, conversation_id, sender_id, kind, body) values
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'text', 'secret');

\echo 'Entrer dans la conversation des autres, vider ou réécrire les messages : refusé'
set role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000c', false);
select pg_temp.refused($$update public.conversation_members set conversation_id = '00000000-0000-0000-0000-0000000000c1'$$);
select pg_temp.refused($$insert into public.conversation_members (conversation_id, user_id) values ('00000000-0000-0000-0000-0000000000c1', auth.uid())$$);
select pg_temp.refused('truncate public.messages');
select pg_temp.refused($$update public.messages set body = 'x'$$);
select pg_temp.refused('delete from public.conversations');
select pg_temp.refused('delete from public.profiles');
select pg_temp.refused('select birth_date from public.profiles');
select pg_temp.check((select count(*) from public.messages) = 0, 'c ne lit pas le message de a et b');

\echo 'Ce dont l''app a besoin marche toujours'
update public.profiles set city = 'Bandung' where id = auth.uid();
insert into public.user_availabilities (user_id, jour, debut, fin)
values (auth.uid(), 'lun', '19:00', '21:00');
select pg_temp.check((select count(*) from public.user_availabilities) = 1, 'c gère ses disponibilités');
select pg_temp.refused($$select public.use_ai_quota(auth.uid(), 1)$$);
select pg_temp.refused($$select public.use_call_transcription(gen_random_uuid(), auth.uid(), true)$$);
select pg_temp.refused('select * from public.call_transcription_usage');
reset role;

\echo 'Demandes IA : 150 par jour sans Plus, même pour une lettre'
select pg_temp.check((select bool_and(public.use_ai_quota('00000000-0000-0000-0000-00000000000c', 1)) from generate_series(1, 150)), '150 demandes passent');
select pg_temp.check(not public.use_ai_quota('00000000-0000-0000-0000-00000000000c', 1), 'la 151e est refusée');
select pg_temp.check(public.use_translation_quota('00000000-0000-0000-0000-00000000000c', 1), 'la traduction simple reste ouverte');
select pg_temp.check(not public.use_ai_quota('00000000-0000-0000-0000-00000000000a', 20001), 'la limite de caractères vaut aussi');

\echo 'Transcription : appel en cours, Plus pour l''un des deux, clés comptées'
insert into public.calls (id, conversation_id, caller_id, callee_id, status, answered_at) values
 ('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-0000000000c1',
  '00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b', 'active', now());
select pg_temp.check(public.use_call_transcription('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-00000000000c', true) = 'call_unavailable', 'c n''est pas dans l''appel');
select pg_temp.check(public.use_call_transcription('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-00000000000a', true) = 'plus_required', 'personne n''a Plus');
insert into public.subscriptions (user_id, platform, plan, status, expires_at)
values ('00000000-0000-0000-0000-00000000000b', 'gift', 'monthly', 'active', now() + interval '30 days');
select pg_temp.check((select bool_and(public.use_call_transcription('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-00000000000a', true) = 'ok') from generate_series(1, 40)), 'le Plus de b suffit : 40 clés');
select pg_temp.check(public.use_call_transcription('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-00000000000a', true) = 'transcription_quota', 'la 41e clé est refusée');
select pg_temp.check(public.use_call_transcription('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-00000000000a', false) = 'ok', 'sans clé (téléphone autonome), pas de limite');
