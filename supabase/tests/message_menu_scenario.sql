-- Scénario : réagir, supprimer, garder. À lancer sur une base locale, jamais sur Supabase.
\set ON_ERROR_STOP 1
insert into auth.users (id, email)
select ('00000000-0000-0000-0000-00000000000' || x)::uuid, x || '@exemple.test' from unnest(array['a','b','c','d','e','f']) x;
insert into public.profiles (id, first_name, birth_date, time_zone, last_seen_at) values
 ('00000000-0000-0000-0000-00000000000a', 'Martin', '1999-03-14', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000b', 'Ayu', '2001-07-09', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000c', 'Budi', '1995-01-01', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000d', 'Lea', '1998-05-05', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000e', 'Tom', '1998-05-05', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000f', 'Zoe', '1998-05-05', 'Europe/Paris', now());
insert into public.user_languages
select id, 'fr', first_name not in ('Ayu', 'Budi'), case when first_name in ('Ayu', 'Budi') then 'B1' end::public.cefr_level from public.profiles
union all
select id, 'id', first_name in ('Ayu', 'Budi'), case when first_name not in ('Ayu', 'Budi') then 'A2' end::public.cefr_level from public.profiles;

create function pg_temp.refused(sql text, why text) returns text language plpgsql as $$
begin
    execute sql;
    raise exception 'NOT REFUSED: %', sql;
exception when others then
    if sqlerrm like 'NOT REFUSED%' then raise; end if;
    if sqlerrm not like '%' || why || '%' then raise exception 'NOT REFUSED pour la bonne raison (%) : %', why, sqlerrm; end if;
    return 'refusé : ' || sqlerrm;
end $$;
create function pg_temp.check(ok boolean, what text) returns text language plpgsql as $$
begin
    if not coalesce(ok, false) then raise exception 'ÉCHEC : %', what; end if;
    return 'ok : ' || what;
end $$;
create function pg_temp.as_user(u text) returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000' || u, false);
end $$;

insert into public.conversations (id, requested_by, status) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'accepted');
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a'),
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000b');
insert into public.messages (id, conversation_id, sender_id, body, created_at) values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'Le Répas etait bon', now()),
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'Vieux message', now() - interval '3 hours'),
 ('00000000-0000-0000-0000-0000000000f3', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000b', 'Secret 100%', now());
insert into public.messages (id, conversation_id, sender_id, kind, body, media_path, created_at) values
 ('00000000-0000-0000-0000-0000000000f4', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'photo', null, '00000000-0000-0000-0000-0000000000c1/p.jpg', now()),
 ('00000000-0000-0000-0000-0000000000f5', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'call_proposal', '{}', null, now());
insert into storage.objects (bucket_id, name) values ('chat-media', '00000000-0000-0000-0000-0000000000c1/p.jpg');
set role authenticated;

\echo 'Réagir : une par personne, seulement dans ma discussion'
select pg_temp.as_user('b');
select public.react_to_message('00000000-0000-0000-0000-0000000000f1', '😂');
select public.react_to_message('00000000-0000-0000-0000-0000000000f1', '❤️');
select pg_temp.as_user('a');
select public.react_to_message('00000000-0000-0000-0000-0000000000f1', '👏');
select pg_temp.check((select reactions = jsonb_build_object('00000000-0000-0000-0000-00000000000a', '👏', '00000000-0000-0000-0000-00000000000b', '❤️')
                      from public.messages where id = '00000000-0000-0000-0000-0000000000f1'), 'deux réactions');
select public.react_to_message('00000000-0000-0000-0000-0000000000f1', null);
select pg_temp.check((select reactions = jsonb_build_object('00000000-0000-0000-0000-00000000000b', '❤️')
                      from public.messages where id = '00000000-0000-0000-0000-0000000000f1'), 'réaction retirée');
select pg_temp.refused($$select public.react_to_message('00000000-0000-0000-0000-0000000000f1', 'coucou')$$, 'invalid reaction');
select pg_temp.as_user('c');
select pg_temp.refused($$select public.react_to_message('00000000-0000-0000-0000-0000000000f1', '👏')$$, 'reaction not allowed');

\echo 'Garder : pour moi seulement'
select pg_temp.refused($$select public.keep_message('00000000-0000-0000-0000-0000000000f1', true)$$, 'keep not allowed');
select pg_temp.as_user('b');
select public.keep_message('00000000-0000-0000-0000-0000000000f1', true);
select public.keep_message('00000000-0000-0000-0000-0000000000f1', true);
select public.keep_message('00000000-0000-0000-0000-0000000000f2', true);
select public.keep_message('00000000-0000-0000-0000-0000000000f2', false);
select pg_temp.check((select count(*) = 1 from public.my_kept_messages()), 'un message gardé');
select pg_temp.refused($$select * from public.kept_messages$$, 'permission denied');
select pg_temp.check((select jsonb_array_length(d -> 'messages_kept') = 1 and d -> 'reactions' -> 0 ->> 'reaction' = '❤️'
                      from public.export_my_data() d), 'dans mes données');
select pg_temp.as_user('a');
select pg_temp.check((select count(*) = 0 from public.my_kept_messages()), 'l''autre ne le sait pas');

\echo 'Supprimer : le mien, pour les deux'
select pg_temp.refused($$select public.delete_message('00000000-0000-0000-0000-0000000000f3')$$, 'delete not allowed');
select pg_temp.refused($$select public.delete_message('00000000-0000-0000-0000-0000000000f5')$$, 'delete not allowed');
select pg_temp.check(public.delete_message('00000000-0000-0000-0000-0000000000f1') is null, 'texte supprimé');
select pg_temp.check((select body = '' and reactions = '{}' and deleted_at is not null
                      from public.messages where id = '00000000-0000-0000-0000-0000000000f1'), 'plus de texte');
select pg_temp.refused($$select public.edit_message('00000000-0000-0000-0000-0000000000f1', 'retour')$$, 'edit not allowed');
select pg_temp.refused($$select public.react_to_message('00000000-0000-0000-0000-0000000000f1', '👏')$$, 'reaction not allowed');
select pg_temp.check(not public.can_remove_media('00000000-0000-0000-0000-0000000000c1/p.jpg'), 'fichier d''un message présent : intouchable');
select pg_temp.check(public.delete_message('00000000-0000-0000-0000-0000000000f4') like '%/p.jpg', 'photo : chemin à effacer');
select pg_temp.check(public.delete_message('00000000-0000-0000-0000-0000000000f4') like '%/p.jpg', 'rejoué sans erreur');
select pg_temp.check(public.can_remove_media('00000000-0000-0000-0000-0000000000c1/p.jpg'), 'l''auteur efface son fichier');
select pg_temp.as_user('b');
select pg_temp.check(not public.can_remove_media('00000000-0000-0000-0000-0000000000c1/p.jpg'), 'pas l''autre');
select pg_temp.check((select count(*) = 0 from public.my_kept_messages()), 'supprimé : plus gardé');

\echo 'Un signalement retrouve le texte supprimé et retient le fichier'
select public.report_user('00000000-0000-0000-0000-00000000000a', 'other', null, '00000000-0000-0000-0000-0000000000c1');
select pg_temp.as_user('a');
select pg_temp.check(not public.can_remove_media('00000000-0000-0000-0000-0000000000c1/p.jpg'), 'fichier retenu');
reset role;
select pg_temp.check((select shared_messages::text like '%Le Répas etait bon%' from public.reports), 'texte supprimé partagé');

\echo 'Réactions : la liste élargie, et rien d''autre'
set role authenticated;
select pg_temp.as_user('b');
select public.react_to_message('00000000-0000-0000-0000-0000000000f2', '👍');
select public.react_to_message('00000000-0000-0000-0000-0000000000f2', '🔥');
select pg_temp.refused($$select public.react_to_message('00000000-0000-0000-0000-0000000000f2', '🍕')$$, 'invalid reaction');

\echo 'Signaler un message : lui, et ce qui l''entoure'
reset role;
insert into public.messages (id, conversation_id, sender_id, body, created_at)
select ('00000000-0000-0000-0000-0000000001' || lpad(n::text, 2, '0'))::uuid, '00000000-0000-0000-0000-0000000000c1',
       '00000000-0000-0000-0000-00000000000a', 'suite ' || n, now() + n * interval '1 minute' from generate_series(1, 20) n;
insert into public.messages (id, conversation_id, sender_id, kind, body, media_path, created_at) values
 ('00000000-0000-0000-0000-0000000001ff', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a',
  'photo', null, '00000000-0000-0000-0000-0000000000c1/q.jpg', now() + interval '1 hour');
set role authenticated;
select pg_temp.as_user('b');
select pg_temp.refused($$select public.report_user('00000000-0000-0000-0000-00000000000a', 'spam', null, '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000f3')$$, 'invalid report');
select pg_temp.refused($$select public.report_user('00000000-0000-0000-0000-00000000000a', 'spam', null, null, '00000000-0000-0000-0000-0000000000f2')$$, 'invalid report');
select public.report_user('00000000-0000-0000-0000-00000000000a', 'harassment', null, '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-000000000105');
select public.report_user('00000000-0000-0000-0000-00000000000a', 'inappropriate', null, '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000001ff');
reset role;
select pg_temp.check((select jsonb_array_length(shared_messages) = 8
                         and shared_messages -> 5 ->> 'text' = 'suite 5' and shared_messages -> 7 ->> 'text' = 'suite 7'
                         and (select count(*) = 1 from jsonb_array_elements(shared_messages) e where (e ->> 'reported')::boolean)
                         and (shared_messages -> 5 ->> 'reported')::boolean
                      from public.reports where reason = 'harassment'), 'le message signalé et son contexte');
select pg_temp.check((select shared_messages -> -1 ->> 'text' = '[photo]' and (shared_messages -> -1 ->> 'reported')::boolean
                      from public.reports where reason = 'inappropriate'), 'une photo signalée apparaît');
