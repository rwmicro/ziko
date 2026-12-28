-- Scénario du tableau de bord d'administration : rôles, double authentification, journal d'audit,
-- sanctions, selfies, recours (garde-fou DSA), RGPD. À lancer sur une base locale, jamais sur Supabase.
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

-- a = Martin (admin), r = Rina (modératrice), s = Sam (support), m = membre, n = autre membre
create function pg_temp.as_user(u text, aal text default 'aal2') returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', u, false);
    perform set_config('request.jwt.claims', json_build_object('sub', u, 'aal', aal)::text, false);
end $$;

insert into auth.users (id, email) values
 ('00000000-0000-0000-0000-0000000000a1', 'martin@ziko.app'),
 ('00000000-0000-0000-0000-0000000000a2', 'rina@ziko.app'),
 ('00000000-0000-0000-0000-0000000000a3', 'sam@ziko.app'),
 ('00000000-0000-0000-0000-00000000000b', 'kevin@example.com'),
 ('00000000-0000-0000-0000-00000000000c', 'ayu@example.com');
insert into public.profiles (id, first_name, birth_date) values
 ('00000000-0000-0000-0000-00000000000b', 'Kevin', '1995-01-01'),
 ('00000000-0000-0000-0000-00000000000c', 'Ayu', '2001-07-09');
insert into public.user_languages values
 ('00000000-0000-0000-0000-00000000000b', 'fr', true, null), ('00000000-0000-0000-0000-00000000000b', 'id', false, 'A1'),
 ('00000000-0000-0000-0000-00000000000c', 'id', true, null), ('00000000-0000-0000-0000-00000000000c', 'fr', false, 'B1');
insert into public.admin_members (user_id, display_name, role) values
 ('00000000-0000-0000-0000-0000000000a1', 'Martin', 'admin'),
 ('00000000-0000-0000-0000-0000000000a2', 'Rina', 'moderator'),
 ('00000000-0000-0000-0000-0000000000a3', 'Sam', 'support');

set role authenticated;

\echo 'Un membre : aucune fonction admin, aucune table admin'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.refused($$select public.admin_overview()$$);
select pg_temp.refused($$select * from public.admin_members_directory()$$);
select pg_temp.check((select count(*) = 0 from public.admin_audit_log), 'journal invisible pour un membre');
select pg_temp.refused($$select public.admin_log('sanction', null, 'x')$$);
select pg_temp.refused($$insert into public.admin_audit_log (actor_name, action) values ('moi', 'sanction')$$);
select pg_temp.refused($$select * from public.admin_members$$);

\echo 'Ayu signale Kevin depuis leur discussion : les derniers messages sont partagés'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select public.send_greeting('00000000-0000-0000-0000-00000000000c', 'Halo, kirim WA kamu ya, whatsapp lebih cepat') as conv \gset
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select public.report_user('00000000-0000-0000-0000-00000000000b', 'spam', 'Il veut passer sur WhatsApp', :'conv');
reset role;
select pg_temp.check((select jsonb_array_length(shared_messages) = 1 and (shared_messages -> 0 ->> 'reported')::boolean
                      from public.reports limit 1), 'message signalé copié dans le signalement');
set role authenticated;

\echo 'Sans double authentification, même un admin est refusé'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1', 'aal1');
select pg_temp.refused($$select public.admin_overview()$$);
select pg_temp.check((select mfa_passed = false from public.admin_whoami()), 'whoami signale la 2FA manquante');

\echo 'Support : lecture seule'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a3');
select pg_temp.check((public.admin_overview() -> 'queues' ->> 'reports')::int = 1, 'support voit la file des signalements');
select pg_temp.check((select count(*) = 2 from public.admin_members_directory()), 'support voit l''annuaire');
select pg_temp.refused($$select public.admin_sanction('00000000-0000-0000-0000-00000000000b', 'warning', 'x')$$);
select pg_temp.refused($$select public.admin_set_setting('limits', '{}')$$);

\echo 'Modératrice : suspend Kevin depuis le signalement'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
select id as report from public.admin_reports() limit 1 \gset
select pg_temp.check((select risk > 0 from public.admin_reports() limit 1), 'score de risque calculé');
select pg_temp.refused($$select public.admin_sanction('00000000-0000-0000-0000-00000000000b', 'ban', 'x')$$);
select public.admin_sanction('00000000-0000-0000-0000-00000000000b', 'suspension', 'Spam', 'Tu as demandé un numéro WhatsApp.', 7, :'report') as sanction \gset
reset role;
select pg_temp.check((select banned_until > now() + interval '6 days' from auth.users where id = '00000000-0000-0000-0000-00000000000b'), 'compte suspendu côté Auth');
select pg_temp.check((select status = 'reviewed' and decision = 'suspension' from public.reports where id = :'report'), 'signalement traité');
select pg_temp.check((select count(*) = 1 from public.admin_audit_log where action = 'sanction' and actor_name = 'Rina'), 'sanction inscrite au journal');
select pg_temp.refused($$update public.admin_audit_log set reason = 'effacé'$$);
select pg_temp.refused($$delete from public.admin_audit_log$$);
set role authenticated;

\echo 'Kevin voit sa sanction et fait un recours'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select pg_temp.check((select count(*) = 1 from public.sanctions), 'Kevin voit sa sanction');
select public.contact_support('appeal', 'Je conteste', 'Je voulais juste pratiquer', :'sanction') as ticket \gset

\echo 'Recours : Rina ne peut pas relire sa propre décision'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
select pg_temp.refused(format($$select public.admin_assign_ticket(%L, '00000000-0000-0000-0000-0000000000a2')$$, :'ticket'));
select pg_temp.refused(format($$select public.admin_answer_ticket(%L, 'Maintenue', 'upheld')$$, :'ticket'));
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.admin_assign_ticket(:'ticket', '00000000-0000-0000-0000-0000000000a1');
select public.admin_answer_ticket(:'ticket', 'Recours accepté, suspension levée.', 'overturned');
reset role;
select pg_temp.check((select banned_until is null from auth.users where id = '00000000-0000-0000-0000-00000000000b'), 'recours accepté : suspension levée');
select pg_temp.check((select status = 'reviewed' from public.reports where id = :'report'), 'le signalement reste traité');
set role authenticated;

\echo 'Bannissement : compte fermé et réinscription bloquée'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.admin_sanction('00000000-0000-0000-0000-00000000000b', 'ban', 'Récidive') as ban \gset
select pg_temp.refused($$select public.admin_sanction('00000000-0000-0000-0000-0000000000a2', 'warning', 'x')$$);
reset role;
select pg_temp.check((select banned_until > now() + interval '50 years' from auth.users where id = '00000000-0000-0000-0000-00000000000b'), 'banni côté Auth');
select pg_temp.refused($$insert into auth.users (id, email) values (gen_random_uuid(), ' Kevin@Example.com')$$);
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.admin_lift_sanction(:'ban');
reset role;
insert into auth.users (id, email) values ('00000000-0000-0000-0000-0000000000d1', 'kevin@example.com');
select pg_temp.check(true, 'ban levé : réinscription possible');
set role authenticated;

\echo 'Selfie : dépôt par Ayu, validation par Rina'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.refused($$select public.submit_selfie_verification('autre/selfie.jpg', 'pouce levé')$$);
select public.submit_selfie_verification('00000000-0000-0000-0000-00000000000c/selfie.jpg', 'pouce levé') as selfie \gset
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a3');
select pg_temp.refused($$select * from public.admin_verification_queue()$$);
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
select pg_temp.check((select count(*) = 1 from public.admin_verification_queue()), 'selfie dans la file');
select pg_temp.check(public.admin_decide_selfie(:'selfie', 'approved') like '%selfie.jpg', 'chemin renvoyé pour effacement');
select public.admin_forget_selfie(:'selfie');
reset role;
select pg_temp.check((select is_verified from public.profiles where id = '00000000-0000-0000-0000-00000000000c'), 'Ayu vérifiée');
select pg_temp.check((select selfie_path is null from public.selfie_verifications where id = :'selfie'), 'photo oubliée');
set role authenticated;

\echo 'RGPD : export et suppression'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select public.request_my_data('export') as export \gset
select public.request_my_data('deletion') as deletion \gset
select pg_temp.refused($$select public.request_my_data('export')$$);
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
select pg_temp.check((public.admin_gdpr_export(:'export') -> 'profile' ->> 'first_name') = 'Ayu', 'export du profil');
select pg_temp.refused(format($$select public.admin_gdpr_can_delete(%L)$$, :'deletion'));
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.admin_create_legal_request('Gendarmerie, Lyon', '00000000-0000-0000-0000-00000000000c', null) as req \gset
select pg_temp.refused(format($$select public.admin_gdpr_can_delete(%L)$$, :'deletion'));
select public.admin_legal_step(:'req', null, false, 'answered');
select pg_temp.check(public.admin_gdpr_can_delete(:'deletion') = '00000000-0000-0000-0000-00000000000c', 'suppression autorisée');

\echo 'Réglages et fiche'
select public.admin_set_setting('limits', '{"requests": 10, "messages": 30, "calls": 10, "reports": 5}', 'vague de spam');
reset role;
select pg_temp.check(public.app_limit('requests', 30) = 10, 'limite de demandes appliquée par la base');
set role authenticated;
select pg_temp.check((public.app_config() -> 'limits' ->> 'requests') = '10', 'limite lue par l''app');
select pg_temp.check((public.admin_member_file('00000000-0000-0000-0000-00000000000b') -> 'partners' -> 0 ->> 'name') = 'Ayu', 'fiche : partenaires');
select pg_temp.check((select count(*) >= 1 from public.admin_audit_log where action = 'data_view'), 'ouverture de fiche tracée');
select pg_temp.check((select count(*) = 3 from public.admin_team()), 'équipe');
select pg_temp.check((select count(*) >= 1 from public.admin_daily_activity(7) where active > 0), 'activité du jour');
select count(*) from public.admin_cohorts();
select public.admin_retention();
select public.admin_refresh_live_probes();

\echo 'Communauté et annonces'
select pg_temp.check((select count(*) >= 0 from public.admin_suggestions('00000000-0000-0000-0000-00000000000c')), 'suggestions');
select public.admin_nudge(array['00000000-0000-0000-0000-00000000000c']::uuid[]);
select public.admin_create_announcement('Bonjour', 'Texte', 'Halo', 'Teks', 'id', now() - interval '1 minute') as ann \gset
reset role;
select public.run_announcements();
select pg_temp.check((select recipients = 1 from public.announcements where id = :'ann'), 'annonce envoyée aux Indonésiens');
select pg_temp.check((select payload ->> 'title' = 'Halo' from public.push_outbox where kind = 'announcement'), 'annonce en indonésien');
set role authenticated;
select pg_temp.check((public.admin_community_stats() ->> 'nudged_week')::int = 1, 'relance comptée');

\echo 'Statistiques, fidélisation, alertes et rapport du lundi'
-- Les statistiques comptent en jours de Paris : après minuit là-bas, la date UTC est encore celle d'hier.
select (now() at time zone 'Europe/Paris')::date as jour \gset
select pg_temp.check((public.admin_stats(:'jour'::date - 29, :'jour') ->> 'conversations')::int >= 1, 'statistiques : conversations');
select pg_temp.check((public.admin_stats(:'jour'::date - 29, :'jour') -> 'funnel' ->> 'verified') is not null, 'statistiques : parcours');
select pg_temp.refused($$select public.admin_stats(current_date, current_date - 1)$$);
select pg_temp.check((select count(*) >= 1 from public.admin_cohorts(8)), 'cohortes');
select pg_temp.check((public.admin_retention() ->> 'live') is not null, 'fidélisation : conversations vivantes');
select pg_temp.check(jsonb_array_length(public.admin_retention() -> 'lengths') = 6, 'fidélisation : durée des partenariats');
select count(*) from public.admin_churn_risk();
select pg_temp.check((select count(*) = 168 from public.admin_heatmap()), 'calendrier des pics : 7 × 24');
select pg_temp.check((select count(*) = 6 from public.admin_business_alerts()), 'six alertes métier');
select pg_temp.check((public.admin_weekly_report() -> 'queues' ->> 'reports') is not null, 'rapport du lundi');
select public.admin_nudge(array['00000000-0000-0000-0000-00000000000b']::uuid[], 'support');
select pg_temp.refused($$select public.business_alert_values()$$);
select pg_temp.refused($$select public.weekly_report_data()$$);
reset role;
update public.app_settings set value = '{"budget": 150, "items": [{"label": "Supabase Pro", "value": 130}]}' where key = 'monthly_costs';
select pg_temp.check(public.run_business_alerts() = 0, 'alerte coût coupée par défaut');
update public.app_settings set value = value || '{"al-6": {"enabled": true, "channel": "email"}}' where key = 'business_alerts';
select pg_temp.check(public.run_business_alerts() = 1, 'alerte coût déclenchée');
select pg_temp.check(public.run_business_alerts() = 0, 'une fois par 24 h au plus');
select pg_temp.check((select count(*) = 1 from public.team_mail_recipients('weekly')), 'rapport : les administrateurs');
delete from public.profiles where id = '00000000-0000-0000-0000-00000000000c';
select pg_temp.check((select count(*) = 1 from public.account_deletions), 'départ compté sans identifiant');

\echo 'Double authentification perdue'
insert into auth.mfa_factors (user_id, status)
values ('00000000-0000-0000-0000-0000000000a3', 'verified');
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.check(public.admin_reset_mfa('00000000-0000-0000-0000-0000000000a3') = 1, '2FA réinitialisée par un admin');
select pg_temp.refused($$select public.admin_reset_mfa('00000000-0000-0000-0000-0000000000a1')$$);
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
select pg_temp.refused($$select public.admin_reset_mfa('00000000-0000-0000-0000-0000000000a3')$$);
reset role;
