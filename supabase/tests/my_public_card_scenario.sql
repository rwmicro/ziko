-- Scénario « Voir mon profil » : ma fiche telle que les autres la voient, et seulement la mienne.
-- À lancer sur une base locale, jamais sur Supabase.
\set ON_ERROR_STOP 1

create function pg_temp.check(ok boolean, what text) returns text language plpgsql as $$
begin
    if not coalesce(ok, false) then raise exception 'ÉCHEC : %', what; end if;
    return 'ok : ' || what;
end $$;

create function pg_temp.as_user(u text) returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', u, false);
end $$;

insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000000a3'), ('00000000-0000-0000-0000-0000000000b3');
insert into public.profiles (id, first_name, birth_date, city, show_city, time_zone, interests) values
 ('00000000-0000-0000-0000-0000000000a3', 'Ana', '1995-01-01', 'Lyon', false, 'Europe/Paris', '{Cuisine,Voyage}'),
 ('00000000-0000-0000-0000-0000000000b3', 'Budi', '1996-02-02', 'Bandung', true, 'Asia/Jakarta', '{}');
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000000a3', 'fr', true, null),
 ('00000000-0000-0000-0000-0000000000a3', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-0000000000b3', 'id', true, null),
 ('00000000-0000-0000-0000-0000000000b3', 'fr', false, 'B1');

set role authenticated;

\echo 'Ana voit sa fiche publique : ville cachée, âge sans date de naissance'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a3');
select pg_temp.check((select count(*) from public.my_public_card()) = 1, 'une seule ligne, la mienne');
select pg_temp.check((select first_name from public.my_public_card()) = 'Ana', 'mon prénom');
select pg_temp.check((select city from public.my_public_card()) is null, 'ville cachée comme pour les autres');
select pg_temp.check((select age from public.my_public_card()) >= 30, 'mon âge');
select pg_temp.check((select native_language from public.my_public_card()) = 'fr', 'ma langue natale');
select pg_temp.check((select learning_language || ' ' || learning_level from public.my_public_card()) = 'id A2',
    'ma langue apprise et mon niveau');
select pg_temp.check((select cardinality(common_interests) from public.my_public_card()) = 0, 'pas d''intérêts communs avec moi-même');

\echo 'Ana rend sa ville visible : elle apparaît sur sa fiche'
update public.profiles set show_city = true where id = '00000000-0000-0000-0000-0000000000a3';
select pg_temp.check((select city from public.my_public_card()) = 'Lyon', 'ville visible');

\echo 'Budi ne reçoit que sa propre fiche'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b3');
select pg_temp.check((select first_name from public.my_public_card()) = 'Budi', 'la fiche de Budi');
select pg_temp.check((select count(*) from public.my_public_card()) = 1, 'jamais celle d''Ana');

\echo 'Sans session, rien'
reset role;
set role anon;
select pg_temp.check(not has_function_privilege('anon', 'public.my_public_card()', 'execute'), 'anon refusé');
reset role;
