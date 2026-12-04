-- Scénario Visites du profil : tout le monde laisse une trace, seuls les membres Plus voient qui.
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

-- k = Kevin (vu), a = Ayu, b = Budi (ville cachée), s = Sari, r = Rina (bloquée par Kevin), x = Xavier (banni)
insert into auth.users (id) values
 ('00000000-0000-0000-0000-00000000000b'), ('00000000-0000-0000-0000-00000000000c'),
 ('00000000-0000-0000-0000-00000000000d'), ('00000000-0000-0000-0000-00000000000e'),
 ('00000000-0000-0000-0000-00000000000f'), ('00000000-0000-0000-0000-000000000010');
insert into public.profiles (id, first_name, birth_date, city, show_city, time_zone) values
 ('00000000-0000-0000-0000-00000000000b', 'Kevin', '1995-01-01', 'Lyon', true, 'Europe/Paris'),
 ('00000000-0000-0000-0000-00000000000c', 'Ayu', '2001-07-09', 'Jakarta', true, 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-00000000000d', 'Budi', '1999-03-02', 'Jakarta', false, 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-00000000000e', 'Sari', '1998-11-20', 'Bandung', true, 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-00000000000f', 'Rina', '1997-05-05', 'Medan', true, 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-000000000010', 'Xavier', '1990-02-02', 'Paris', true, 'Europe/Paris');
insert into public.blocks values ('00000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000f');
update auth.users set banned_until = now() + interval '30 days' where id = '00000000-0000-0000-0000-000000000010';

set role authenticated;

\echo 'La table est fermée : ni lecture ni écriture directe'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.refused($$select * from public.profile_visits$$);
select pg_temp.refused($$insert into public.profile_visits (viewer_id, viewed_id) values ('00000000-0000-0000-0000-00000000000c', '00000000-0000-0000-0000-00000000000b')$$);
select pg_temp.refused($$select public.purge_profile_visits()$$);

\echo 'Visites : Sari (il y a 3 jours), Budi (hier), Ayu (maintenant, deux fois), Rina et Xavier'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000e');
select public.record_profile_visit('00000000-0000-0000-0000-00000000000b');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000d');
select public.record_profile_visit('00000000-0000-0000-0000-00000000000b');
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select public.record_profile_visit('00000000-0000-0000-0000-00000000000b');
select public.record_profile_visit('00000000-0000-0000-0000-00000000000b');
-- Rien n'est noté pour soi-même, un profil inconnu ou un blocage.
select public.record_profile_visit('00000000-0000-0000-0000-00000000000c');
select public.record_profile_visit('00000000-0000-0000-0000-0000000000ff');
select public.record_profile_visit(null);
select pg_temp.as_user('00000000-0000-0000-0000-00000000000f');
select public.record_profile_visit('00000000-0000-0000-0000-00000000000b');
select pg_temp.as_user('00000000-0000-0000-0000-000000000010');
select public.record_profile_visit('00000000-0000-0000-0000-00000000000b');

reset role;
select pg_temp.check((select count(*) from public.profile_visits) = 4, 'quatre visites notées (ni soi, ni inconnu, ni blocage)');
select pg_temp.check((select count(*) from public.profile_visits where viewer_id = '00000000-0000-0000-0000-00000000000c') = 1,
    'revoir une fiche ne crée pas de deuxième ligne');
update public.profile_visits set visited_at = now() - interval '3 days' where viewer_id = '00000000-0000-0000-0000-00000000000e';
update public.profile_visits set visited_at = now() - interval '1 day' where viewer_id = '00000000-0000-0000-0000-00000000000d';
-- Une vieille visite (8 jours) : hors de la semaine, puis purgée.
insert into public.profile_visits (viewer_id, viewed_id, visited_at)
    values ('00000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000c', now() - interval '8 days');
set role authenticated;

\echo 'Kevin sans Plus : trois visites, seule la plus récente (Ayu) en clair'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select * from public.my_profile_visits();
select pg_temp.check((select count(*) from public.my_profile_visits()) = 3, 'trois visites (ni bloquée, ni banni)');
select pg_temp.check((select first_name = 'Ayu' and city = 'Jakarta' and age is not null and not hidden
    from public.my_profile_visits() limit 1), 'Ayu en tête, en clair');
select pg_temp.check((select bool_and(hidden and viewer_id is null and first_name is null and age is null and city is null)
    from (select * from public.my_profile_visits() offset 1) rest), 'les autres sans nom ni identifiant');

\echo 'Ayu ne voit pas la vieille visite de Kevin (8 jours)'
select pg_temp.as_user('00000000-0000-0000-0000-00000000000c');
select pg_temp.check((select count(*) from public.my_profile_visits()) = 0, 'hors de la semaine');

\echo 'Kevin devient membre : tout le monde en clair, ville cachée respectée'
reset role;
set role service_role;
select public.plus_record_subscription('00000000-0000-0000-0000-00000000000b', 'ios', '3000000111', 'app.kiko.plus.yearly',
    'yearly', 'active', now() + interval '1 year', null, true, '35,88 €');
reset role;
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-00000000000b');
select * from public.my_profile_visits();
select pg_temp.check((select bool_and(not hidden and first_name is not null and viewer_id is not null)
    from public.my_profile_visits()), 'toutes les visites en clair');
select pg_temp.check((select array_agg(first_name order by visited_at desc) from public.my_profile_visits())
    = array['Ayu', 'Budi', 'Sari'], 'la plus récente d''abord');
select pg_temp.check((select city is null from public.my_profile_visits() where first_name = 'Budi'), 'la ville cachée de Budi reste cachée');

\echo 'Kevin bloque Budi : sa visite disparaît'
reset role;
insert into public.blocks values ('00000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000d');
set role authenticated;
select pg_temp.check((select count(*) from public.my_profile_visits()) = 2, 'Budi bloqué n''apparaît plus');

\echo 'Ménage de nuit : la visite de 8 jours est effacée'
reset role;
select public.purge_profile_visits();
select pg_temp.check((select count(*) from public.profile_visits where visited_at < now() - interval '7 days') = 0, 'vieille visite purgée');
select pg_temp.check((select count(*) from public.profile_visits) = 4, 'les visites de la semaine restent');

\echo 'Suppression de compte : les visites suivent le profil'
delete from public.profiles where id = '00000000-0000-0000-0000-00000000000c';
select pg_temp.check((select count(*) from public.profile_visits where viewer_id = '00000000-0000-0000-0000-00000000000c') = 0,
    'visites d''Ayu effacées avec son profil');

\echo 'anon : refusé'
set role anon;
select pg_temp.refused($$select public.record_profile_visit('00000000-0000-0000-0000-00000000000b')$$);
select pg_temp.refused($$select * from public.my_profile_visits()$$);
