-- Scénario : signalements du fil, sanctions qui agissent, limites, réactions, sondes.
-- À lancer sur une base locale, jamais sur Supabase.
\set ON_ERROR_STOP 1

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
    perform set_config('request.jwt.claims',
        json_build_object('sub', '00000000-0000-0000-0000-00000000000' || u, 'aal', 'aal2')::text, false);
end $$;

-- 1 = Rina (modératrice), 2 = Sam (support), 3 = Martin (admin) ; a, b, c, d, e = membres
insert into auth.users (id, email)
select ('00000000-0000-0000-0000-00000000000' || x)::uuid, x || '@exemple.test' from unnest(array['1','2','3','a','b','c','d','e']) x;
insert into public.admin_members (user_id, display_name, role) values
 ('00000000-0000-0000-0000-000000000001', 'Rina', 'moderator'),
 ('00000000-0000-0000-0000-000000000002', 'Sam', 'support'),
 ('00000000-0000-0000-0000-000000000003', 'Martin', 'admin');
insert into public.profiles (id, first_name, birth_date, time_zone, last_seen_at) values
 ('00000000-0000-0000-0000-00000000000a', 'Kevin', '1999-03-14', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000b', 'Ayu', '2001-07-09', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000c', 'Budi', '1995-01-01', 'Asia/Jakarta', now()),
 ('00000000-0000-0000-0000-00000000000d', 'Lea', '1998-05-05', 'Europe/Paris', now()),
 ('00000000-0000-0000-0000-00000000000e', 'Tom', '1998-05-05', 'Europe/Paris', now());
insert into public.user_languages
select id, 'fr', first_name not in ('Ayu', 'Budi'), case when first_name in ('Ayu', 'Budi') then 'B1' end::public.cefr_level from public.profiles
union all
select id, 'id', first_name in ('Ayu', 'Budi'), case when first_name not in ('Ayu', 'Budi') then 'A2' end::public.cefr_level from public.profiles;
insert into public.posts (id, author_id, language, kind, body, media_path) values
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000a', 'id', 'photo', 'Moquerie', '00000000-0000-0000-0000-00000000000a/p.jpg');
insert into public.post_comments (id, post_id, author_id, body) values
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-00000000000a', 'Commentaire méchant');
insert into public.conversations (id, requested_by, status) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'accepted');
insert into public.conversation_members (conversation_id, user_id) values
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a'),
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000b');
set role authenticated;

\echo 'Une publication signalée arrive dans la file de l''équipe, avec son texte et sa photo'
select pg_temp.as_user('b');
select public.report_post('00000000-0000-0000-0000-0000000000f1', 'mockery', 'Elle se moque');
select public.report_post('00000000-0000-0000-0000-0000000000f1', 'mockery', 'Encore');
select pg_temp.as_user('c');
select public.report_post('00000000-0000-0000-0000-0000000000f1', 'hateful');
select pg_temp.refused($$select * from public.admin_reports()$$, 'admin access denied');
select pg_temp.as_user('1');
select pg_temp.check((select count(*) = 2 from public.admin_reports() where place = 'Publication'), 'un signalement par personne');
select id as report from public.admin_reports() where reason = 'mockery' \gset
select id as other_report from public.admin_reports() where reason = 'hateful' \gset
select pg_temp.check((select r.messages #>> '{0,text}' = 'Moquerie' and r.messages #>> '{0,media_path}' like '%/p.jpg'
                             and r.can_hide and not r.hidden and r.person = 'Kevin' and r.reporter = 'Ayu'
                      from public.admin_reports() r where r.id = :'report'), 'contenu copié');

\echo 'Masquer masque la publication, règle les autres signalements et prévient l''auteur'
select public.admin_sanction('00000000-0000-0000-0000-00000000000a', 'hide', 'Moquerie', 'Ta publication se moque.', null, :'report') as hidden \gset
select pg_temp.check((select r.hidden and r.status = 'reviewed' from public.admin_reports() r where r.id = :'other_report'), 'l''autre signalement suit');
reset role;
select pg_temp.check((select hidden from public.posts where id = '00000000-0000-0000-0000-0000000000f1'), 'publication masquée');
select pg_temp.check((select count(*) = 2 from public.post_reports where status = 'reviewed'), 'signalements du fil réglés');
select pg_temp.check((select payload ->> 'sanction' = 'hide' from public.push_outbox
                      where kind = 'sanction' and user_id = '00000000-0000-0000-0000-00000000000a'), 'auteur prévenu');
set role authenticated;

\echo 'Kevin lit sa sanction, la conteste ; le recours accepté réaffiche et ne sonne qu''une fois'
select pg_temp.as_user('a');
select pg_temp.check((select count(*) = 1 from public.sanctions where kind = 'hide' and explanation <> ''), 'sanction lisible');
select public.contact_support('appeal', 'Je conteste', 'C''était de l''humour', :'hidden') as ticket \gset
select pg_temp.as_user('b');
select pg_temp.check((select count(*) = 0 from public.sanctions), 'invisible pour les autres');
select pg_temp.as_user('3');
select public.admin_answer_ticket(:'ticket', 'Recours accepté.', 'overturned');
reset role;
select pg_temp.check((select not hidden from public.posts where id = '00000000-0000-0000-0000-0000000000f1'), 'publication réaffichée');
select pg_temp.check((select count(*) = 1 from public.push_outbox where kind = 'support_reply'), 'réponse annoncée');
select pg_temp.check((select count(*) = 0 from public.push_outbox where kind = 'sanction_lifted'), 'pas de doublon');
set role authenticated;

\echo 'Trois signalements cachent un commentaire ; classés sans suite, il revient'
select pg_temp.as_user('b'); select public.report_post_comment('00000000-0000-0000-0000-0000000000f2', 'other');
select pg_temp.as_user('c'); select public.report_post_comment('00000000-0000-0000-0000-0000000000f2', 'other');
select pg_temp.as_user('d'); select public.report_post_comment('00000000-0000-0000-0000-0000000000f2', 'other');
select pg_temp.as_user('1');
select pg_temp.check((select bool_and(r.hidden) and count(*) = 3 from public.admin_reports() r where r.place = 'Commentaire'), 'caché tout seul');
select pg_temp.check((select r.messages #>> '{1,text}' = 'Commentaire méchant' and r.messages #>> '{0,text}' = 'Moquerie'
                      from public.admin_reports() r where r.place = 'Commentaire' limit 1), 'avec sa publication');
select public.admin_set_reports((select array_agg(r.id) from public.admin_reports() r where r.place = 'Commentaire'), false);
select pg_temp.check((select not bool_or(r.hidden) from public.admin_reports() r where r.place = 'Commentaire'), 'revenu');

\echo 'Rien à masquer dans une discussion, ni avec le signalement de quelqu''un d''autre'
select pg_temp.as_user('b');
select public.report_user('00000000-0000-0000-0000-00000000000a', 'spam', null, '00000000-0000-0000-0000-0000000000c1');
select pg_temp.as_user('1');
select id as chat_report from public.admin_reports() where place = 'Chat' \gset
select pg_temp.refused(format($$select public.admin_sanction('00000000-0000-0000-0000-00000000000a', 'hide', 'x', '', null, %L)$$, :'chat_report'), 'nothing to hide');
select pg_temp.refused($$select public.admin_sanction('00000000-0000-0000-0000-00000000000a', 'hide', 'x')$$, 'nothing to hide');
select pg_temp.refused(format($$select public.admin_sanction('00000000-0000-0000-0000-00000000000d', 'warning', 'x', '', null, %L)$$, :'chat_report'), 'unknown report');

\echo 'Lever une suspension prévient la personne'
select public.admin_sanction('00000000-0000-0000-0000-00000000000e', 'suspension', 'Spam', 'Trop de demandes', 7) as susp \gset
select public.admin_lift_sanction(:'susp');
reset role;
select pg_temp.check((select count(*) = 1 from public.push_outbox where kind = 'sanction_lifted'), 'levée annoncée');

\echo 'Limites : 30 messages par minute, réglables ; photos coupées à distance'
set role authenticated;
select pg_temp.as_user('a');
insert into public.messages (id, conversation_id, sender_id, body)
select gen_random_uuid(), '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'n' || g from generate_series(1, 29) g;
insert into public.messages (id, conversation_id, sender_id, body) values
 ('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'le trentième');
select pg_temp.refused($$insert into public.messages (id, conversation_id, sender_id, body) values
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'de trop')$$, 'message rate limit');
reset role;
select pg_temp.check((select (value ->> 'photos')::boolean from public.app_settings where key = 'kill_switches'), 'photos ouvertes au départ');
update public.app_settings set value = value || '{"photos": false}' where key = 'kill_switches';
set role authenticated;
select pg_temp.as_user('b');
select pg_temp.refused($$insert into public.messages (id, conversation_id, sender_id, kind, media_path) values
 (gen_random_uuid(), '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000b', 'photo', '00000000-0000-0000-0000-0000000000c1/x.jpg')$$, 'photos_disabled');

\echo 'Réagir prévient l''auteur une fois, jamais soi-même, et se coupe'
select public.react_to_message('00000000-0000-0000-0000-0000000000d1', '👏');
select public.react_to_message('00000000-0000-0000-0000-0000000000d1', '❤️');
select pg_temp.as_user('a');
select public.react_to_message('00000000-0000-0000-0000-0000000000d1', '😂');
reset role;
select pg_temp.check((select count(*) = 1 and min(payload ->> 'emoji') = '👏' and min(payload ->> 'preview') = 'le trentième'
                      from public.push_outbox where kind = 'reaction'), 'une notification');
set role authenticated;
select public.set_notification_prefs(true, true, false);
select public.set_notification_prefs(true, false);
select pg_temp.check((select messages and not reminders and not reactions from public.my_notification_prefs()), 'une ancienne app ne rallume rien');
reset role;
select set_config('request.jwt.claim.sub', '', false); -- la base écrit : pas de limite
insert into public.messages (id, conversation_id, sender_id, body) values
 ('00000000-0000-0000-0000-0000000000d2', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', 'encore');
set role authenticated;
select pg_temp.as_user('b');
select public.react_to_message('00000000-0000-0000-0000-0000000000d2', '👏');
reset role;
select pg_temp.check((select count(*) = 1 from public.push_outbox where kind = 'reaction'), 'réglage respecté');

\echo 'Un message gardé se révise dès le lendemain, et seulement par la personne qui l''a gardé'
set role authenticated;
select pg_temp.as_user('b');
select public.keep_message('00000000-0000-0000-0000-0000000000d1', true);
select pg_temp.check((select not due and body = 'le trentième' and author = 'Kevin' and not mine and language = 'fr'
                      from public.my_kept_reviews()), 'pas encore à revoir');
reset role;
update public.kept_messages set due_at = now() - interval '1 minute';
set role authenticated;
select pg_temp.check((select due from public.my_kept_reviews()), 'à revoir');
select pg_temp.check((public.profile_summary('00000000-0000-0000-0000-00000000000b') ->> 'words_due')::int = 1, 'compté dans Moi');
select pg_temp.as_user('a');
select public.review_kept_message('00000000-0000-0000-0000-0000000000d1', true);
select pg_temp.check((select count(*) = 0 from public.my_kept_reviews()), 'rien chez l''autre');
select pg_temp.as_user('b');
select pg_temp.check((select due from public.my_kept_reviews()), 'l''autre n''y change rien');
select public.review_kept_message('00000000-0000-0000-0000-0000000000d1', true);
select pg_temp.check((select not due from public.my_kept_reviews()), 'revient plus tard');
reset role;

\echo 'Un message supprimé laisse sa trace dans un signalement, sans son texte'
set role authenticated;
select pg_temp.as_user('a');
select public.delete_message('00000000-0000-0000-0000-0000000000d2');
select pg_temp.as_user('b');
select public.report_user('00000000-0000-0000-0000-00000000000a', 'harassment', null, '00000000-0000-0000-0000-0000000000c1');
select pg_temp.as_user('2');
select pg_temp.check((select r.messages @> '[{"deleted": true, "text": ""}]' from public.admin_reports() r where r.reason = 'harassment'), 'trace de la suppression');

\echo 'Salons : le support regarde, la modération ferme, avec un motif'
reset role;
insert into public.salons (id, host_id, kind, title, language, started_at) values
 ('00000000-0000-0000-0000-0000000000e1', '00000000-0000-0000-0000-00000000000b', 'conversation', 'Ngobrol', 'id', now());
set role authenticated;
select pg_temp.check((select state = 'live' and host = 'Ayu' from public.admin_salons()), 'salon en direct');
select pg_temp.refused($$select public.admin_end_salon('00000000-0000-0000-0000-0000000000e1', 'x')$$, 'required');
select pg_temp.check((public.admin_plus_stats() ->> 'members') = '0', 'Ziko Plus sans abonné');
select pg_temp.as_user('1');
select pg_temp.refused($$select public.admin_end_salon('00000000-0000-0000-0000-0000000000e1', ' ')$$, 'reason required');
select public.admin_end_salon('00000000-0000-0000-0000-0000000000e1', 'Propos haineux');
select pg_temp.refused($$select public.admin_end_salon('00000000-0000-0000-0000-0000000000e1', 'x')$$, 'already ended');
select pg_temp.check((select state = 'ended' from public.admin_salons()), 'salon fermé');
select pg_temp.as_user('b');
select pg_temp.refused($$select * from public.admin_salons()$$, 'admin access denied');
select pg_temp.refused($$select public.admin_plus_stats()$$, 'admin access denied');
select pg_temp.refused($$select public.record_probe('db', 'down', '', '')$$, 'permission denied');
select pg_temp.refused($$select public.measure_probes()$$, 'permission denied');

\echo 'Sondes : mesurées, une panne ouvre un incident et le retour le ferme'
select pg_temp.as_user('2');
select public.admin_refresh_live_probes();
select pg_temp.check((select state = 'ok' and jsonb_array_length(history) = 1 from public.service_probes where id = 'db'), 'base mesurée');
select pg_temp.check((select count(*) = 0 from public.service_probes where id = 'powersync'), 'plus de sonde pour ce qui n''existe pas');
reset role;
set role service_role;
select public.record_probe('livekit', 'down', '—', 'pas de réponse');
select public.record_probe('livekit', 'down', '—', 'pas de réponse');
reset role;
select pg_temp.check((select count(*) = 1 from public.service_incidents where resolved_at is null), 'un incident');
select public.record_probe('livekit', 'ok', '42 ms', 'répond', null, 42);
select pg_temp.check((select count(*) = 0 from public.service_incidents where resolved_at is null), 'incident fermé');

\echo 'Bandeau : l''app reçoit sa clé'
insert into public.announcements (title_fr, body_fr, title_id, body_id, kind) values ('Ziko', 'Bonjour', 'Ziko', 'Halo', 'banner');
select pg_temp.check((public.app_config() #>> '{banner,key}') is not null and (public.app_config() #>> '{banner,id}') = 'Halo', 'clé et textes');

\echo 'Parcours : le test reste la dernière étape de chaque niveau, sans trou'
select pg_temp.check((select bool_and(x.last_kind = 'call_test' and x.n = x.top and x.tests = 1) and count(*) = 6 from (
    select count(*) n, max(position) top, count(*) filter (where kind = 'call_test') tests,
           (array_agg(kind order by position desc))[1] last_kind
    from public.path_steps group by language, written_in, level) x), 'six niveaux complets');

\echo 'Tout est vérifié.'
