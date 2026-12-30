-- Scénario rappel de révision : qui le reçoit, quand, et comment le couper.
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

-- Le rappel qu'Ana recevrait à cette heure (UTC, elle vit à Dakar : même heure).
create function pg_temp.reminder(hours interval) returns text language sql as $$
    select kind || ':' || coalesce(cards::text, '-')
    from public.reminder_candidates(date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' + hours)
    where user_id = '00000000-0000-0000-0000-0000000002a1';
$$;

insert into auth.users (id) values ('00000000-0000-0000-0000-0000000002a1');
insert into public.profiles (id, first_name, birth_date, city, time_zone, last_seen_at) values
 ('00000000-0000-0000-0000-0000000002a1', 'Ana', '1995-01-01', 'Dakar', 'Africa/Dakar', date_trunc('day', now() at time zone 'UTC') at time zone 'UTC');
insert into public.push_devices (token, user_id, platform) values ('appareil-android-ana', '00000000-0000-0000-0000-0000000002a1', 'android');
insert into public.notebook_entries (user_id, language, term, due_at)
select '00000000-0000-0000-0000-0000000002a1', 'id', 'kata' || n, now() - interval '2 days' from generate_series(1, 2) n;

\echo 'Trois cartes au moins, à 19 h seulement'
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'deux cartes ne dérangent pas');
insert into public.notebook_entries (user_id, language, term, due_at) values ('00000000-0000-0000-0000-0000000002a1', 'fr', 'mot', now() - interval '1 day');
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') = 'review:3', 'trois cartes, toutes langues réunies');
select pg_temp.check(pg_temp.reminder('17 hours 10 minutes') is null and pg_temp.reminder('20 hours 10 minutes') is null, 'à 19 h seulement');

\echo 'Après une absence : jusqu''à deux jours, puis la relance habituelle'
update public.profiles set last_seen_at = last_seen_at - interval '2 days' where id = '00000000-0000-0000-0000-0000000002a1';
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') = 'review:3', 'deux jours : la révision passe avant la relance');
update public.profiles set last_seen_at = last_seen_at - interval '1 day' where id = '00000000-0000-0000-0000-0000000002a1';
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') = 'reengage:-', 'trois jours : la relance d''absence');
update public.profiles set last_seen_at = last_seen_at - interval '12 days' where id = '00000000-0000-0000-0000-0000000002a1';
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'après quatorze jours, plus rien');
update public.profiles set last_seen_at = date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' where id = '00000000-0000-0000-0000-0000000002a1';

\echo 'Déjà révisé aujourd''hui, déjà rappelé'
begin;
update public.notebook_entries set reviewed_at = now() where term = 'kata1';
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'rien le jour où l''on a révisé');
rollback;
begin;
insert into public.push_outbox (user_id, kind, created_at) values ('00000000-0000-0000-0000-0000000002a1', 'review', now() - interval '2 days');
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'un rappel sans effet laisse trois jours de paix');
update public.notebook_entries set reviewed_at = now() - interval '1 day' where term = 'kata1';
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') = 'review:3', 'un rappel suivi d''une révision peut revenir');
rollback;
begin;
insert into public.push_outbox (user_id, kind) values ('00000000-0000-0000-0000-0000000002a1', 'streak_risk');
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'un rappel par jour au plus, toutes sortes confondues');
rollback;

\echo 'Les réglages'
set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-0000000002a1';
select pg_temp.check((select reviews from public.my_notification_prefs()), 'allumé au départ');
select public.set_notification_prefs(true, true, true, false);
reset role;
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'coupé : plus de rappel de révision');
set role authenticated;
select public.set_notification_prefs(true, false, true, true);
reset role;
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') = 'review:3', 'la révision seule, sans les autres rappels');
update public.profiles set last_seen_at = last_seen_at - interval '3 days' where id = '00000000-0000-0000-0000-0000000002a1';
select pg_temp.check(pg_temp.reminder('19 hours 10 minutes') is null, 'les relances d''absence restent coupées');
set role authenticated;
select public.set_notification_prefs(true, false, true);
select pg_temp.check((select not reviews from public.my_notification_prefs()), 'une ancienne app qui coupe les rappels les coupe tous');
select public.set_notification_prefs(true, true);
select pg_temp.check((select reminders and not reviews from public.my_notification_prefs()), 'elle ne rallume pas la révision');

\echo 'Fermé à l''app et sans compte'
select pg_temp.refused('select * from public.reminder_candidates()');
reset role;
set role anon;
select pg_temp.refused('select * from public.my_notification_prefs()');
select pg_temp.refused('select public.set_notification_prefs(true, true, true, true)');
reset role;
