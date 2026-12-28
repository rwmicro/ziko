-- Scénario : modifier un message, chercher, rapports de plantage, ressenti après un appel, suggestions
-- et export. À lancer sur une base locale chargée avec les migrations. Ne pas lancer sur Supabase.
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
insert into public.calls (id, conversation_id, caller_id, callee_id, status, answered_at, ended_at) values
 ('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b', 'ended', now(), now()),
 ('00000000-0000-0000-0000-0000000000d2', '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b', 'missed', null, now());
set role authenticated;

\echo 'Modifier : mon texte, récent, et rien d''autre'
select pg_temp.as_user('a');
select pg_temp.check(public.edit_message('00000000-0000-0000-0000-0000000000f1', ' Le repas était bon ') is not null, 'modifié');
select pg_temp.check((select body = 'Le repas était bon' and edited_at is not null from public.messages where id = '00000000-0000-0000-0000-0000000000f1'), 'nouveau texte');
select pg_temp.refused($$select public.edit_message('00000000-0000-0000-0000-0000000000f2', 'x')$$, 'edit too late');
select pg_temp.refused($$select public.edit_message('00000000-0000-0000-0000-0000000000f3', 'x')$$, 'edit not allowed');
select pg_temp.refused($$select public.edit_message('00000000-0000-0000-0000-0000000000f1', '  ')$$, 'invalid message');
select pg_temp.refused($$update public.messages set body = 'x'$$, 'permission denied');
select pg_temp.refused($$select * from public.message_edits$$, 'permission denied');
select public.edit_message('00000000-0000-0000-0000-0000000000f1', 'Le repas était bon ' || n) from generate_series(1, 4) n;
select pg_temp.refused($$select public.edit_message('00000000-0000-0000-0000-0000000000f1', 'encore')$$, 'too many edits');

\echo 'Un signalement garde les versions remplacées'
select pg_temp.as_user('b');
select public.report_user('00000000-0000-0000-0000-00000000000a', 'other', null, '00000000-0000-0000-0000-0000000000c1');
reset role;
select pg_temp.check((select shared_messages::text like '%Le Répas etait bon%' from public.reports), 'première version partagée');
set role authenticated;

\echo 'Chercher : sans accents, dans mes discussions seulement'
select pg_temp.as_user('a');
select pg_temp.check((select count(*) = 1 from public.search_messages('ETAIT')), 'trouvé sans accent');
select pg_temp.check((select count(*) = 1 from public.search_messages('100%')), 'le signe % est un caractère normal');
select pg_temp.check((select count(*) = 0 from public.search_messages('%%')), 'pas un joker');
select pg_temp.check((select count(*) = 0 from public.search_messages('e')), 'trop court');
select pg_temp.as_user('c');
select pg_temp.check((select count(*) = 0 from public.search_messages('secret')), 'rien chez les autres');

\echo 'Plantages : comptés ensemble, bornés, illisibles'
select public.report_crash('android', '0.2.0', 'Android 16', 'IllegalStateException' || chr(10) || 'at app.kiko.X') from generate_series(1, 10);
select pg_temp.refused($$select public.report_crash('android', '0.2.0', 'Android 16', 'x')$$, 'too many crash reports');
select pg_temp.check((select count(*) = 0 from public.crash_reports), 'un membre ne lit rien');
select pg_temp.refused($$select * from public.crash_report_quota$$, 'permission denied');
reset role;
select pg_temp.check((select count(*) = 1 and max(hits) = 10 from public.crash_reports), 'une ligne, dix fois');
select pg_temp.check((select count(*) = 0 from information_schema.columns
                      where table_schema = 'public' and table_name = 'crash_reports' and data_type = 'uuid'), 'aucun identifiant');
set role authenticated;

\echo 'Ressenti : les deux de l''appel, et seulement s''il a eu lieu'
select pg_temp.as_user('a');
select public.rate_call('00000000-0000-0000-0000-0000000000d1', 'ok');
select public.rate_call('00000000-0000-0000-0000-0000000000d1', 'good');
select pg_temp.refused($$select public.rate_call('00000000-0000-0000-0000-0000000000d1', 'super')$$, 'invalid feeling');
select pg_temp.refused($$select public.rate_call('00000000-0000-0000-0000-0000000000d2', 'good')$$, 'call not found');
select pg_temp.refused($$select * from public.call_feedback$$, 'permission denied');
select pg_temp.refused($$select * from public.admin_call_feedback()$$, 'admin access denied');
select pg_temp.as_user('c');
select pg_temp.refused($$select public.rate_call('00000000-0000-0000-0000-0000000000d1', 'bad')$$, 'call not found');

\echo 'Suggestions : Léa laisse trois demandes sans réponse, Tom répond (même en refusant)'
reset role;
insert into auth.users (id) select ('00000000-0000-0000-0001-00000000000' || n)::uuid from generate_series(1, 3) n;
insert into public.profiles (id, first_name, birth_date, time_zone, last_seen_at)
select ('00000000-0000-0000-0001-00000000000' || n)::uuid, 'P' || n, '1990-01-01', 'UTC', now() from generate_series(1, 3) n;
insert into public.conversations (id, requested_by, status, created_at)
select ('00000000-0000-0000-000' || k || '-00000000000' || n)::uuid, ('00000000-0000-0000-0001-00000000000' || n)::uuid,
       case when k = 2 then 'requested' else 'declined' end::public.conversation_status, now() - interval '10 days'
from generate_series(1, 3) n, generate_series(2, 3) k;
insert into public.conversation_members (conversation_id, user_id)
select ('00000000-0000-0000-000' || k || '-00000000000' || n)::uuid, who
from generate_series(1, 3) n, generate_series(2, 3) k,
     lateral (values (('00000000-0000-0000-0001-00000000000' || n)::uuid),
                     (case when k = 2 then '00000000-0000-0000-0000-00000000000d' else '00000000-0000-0000-0000-00000000000e' end::uuid)) v(who);
-- Vue la dernière : sans le niveau de réponse, Léa serait devant.
update public.profiles set last_seen_at = now() + interval '1 minute' where first_name = 'Lea';
set role authenticated;
select pg_temp.as_user('c');
select pg_temp.check((select array_agg(first_name) from (select first_name from public.partner_suggestions()) s) in
                     (array['Tom', 'Martin', 'Zoe', 'Lea'], array['Tom', 'Zoe', 'Martin', 'Lea']), 'Tom d''abord, Léa à la fin');
select pg_temp.refused($$select public.reply_level(auth.uid())$$, 'permission denied');

\echo 'Export : mes données, pas celles des autres'
select pg_temp.as_user('a');
select public.export_my_data()::text as export \gset
select pg_temp.check(:'export' like '%a@exemple.test%' and :'export' like '%Vieux message%', 'mes données');
select pg_temp.check(:'export' not like '%Secret 100%' and :'export' not like '%b@exemple.test%', 'rien d''Ayu');
select pg_temp.check((select jsonb_array_length(public.export_my_data() -> 'calls') = 2), 'mes appels');
select pg_temp.check(public.export_my_data() is not null, 'troisième export');
select pg_temp.refused($$select public.export_my_data()$$, 'too many exports');
