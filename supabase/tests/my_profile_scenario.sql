-- Scénario « Modifier le profil » : je relis ma ville cachée, personne d'autre ne la lit.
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

insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000000a2'), ('00000000-0000-0000-0000-0000000000b2');
insert into public.profiles (id, first_name, birth_date, city, show_city, time_zone, interests) values
 ('00000000-0000-0000-0000-0000000000a2', 'Ana', '1995-01-01', 'Lyon', false, 'Europe/Paris', '{Cuisine,Voyage,Musique}'),
 ('00000000-0000-0000-0000-0000000000b2', 'Budi', '1996-02-02', 'Bandung', true, 'Asia/Jakarta', '{}');
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000000a2', 'fr', true, null),
 ('00000000-0000-0000-0000-0000000000a2', 'id', false, 'A2');

set role authenticated;

\echo 'Ana relit son profil, ville cachée comprise'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
select pg_temp.check(public.my_profile() ->> 'city' = 'Lyon', 'ma ville cachée');
select pg_temp.check(public.my_profile() ->> 'first_name' = 'Ana', 'mon prénom');
select pg_temp.check(jsonb_array_length(public.my_profile() -> 'interests') = 3, 'mes centres d''intérêt');

\echo 'Budi ne lit pas la ville d''Ana : my_profile ne renvoie que sa propre ligne'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b2');
select pg_temp.check(public.my_profile() ->> 'city' = 'Bandung', 'Budi relit la sienne');
select pg_temp.refused($$select city from public.profiles where id = '00000000-0000-0000-0000-0000000000a2'$$);

\echo 'Ana modifie son prénom, sa ville, ses intérêts et son niveau'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a2');
update public.profiles set first_name = 'Anaïs', city = 'Lille', show_city = true,
    interests = '{Cuisine,Voyage,Photo}' where id = '00000000-0000-0000-0000-0000000000a2';
update public.user_languages set level = 'B1'
    where user_id = '00000000-0000-0000-0000-0000000000a2' and language_code = 'id';
select pg_temp.check(public.my_profile() ->> 'city' = 'Lille', 'ville modifiée');
select pg_temp.check(public.my_profile() ->> 'first_name' = 'Anaïs', 'prénom modifié');
select pg_temp.check((select level::text from public.user_languages
    where user_id = '00000000-0000-0000-0000-0000000000a2' and language_code = 'id') = 'B1', 'niveau modifié');

\echo 'Budi ne peut pas modifier le profil d''Ana'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b2');
update public.profiles set city = 'Paris' where id = '00000000-0000-0000-0000-0000000000a2';
reset role;
select pg_temp.check((select city from public.profiles where id = '00000000-0000-0000-0000-0000000000a2') = 'Lille',
    'la ville d''Ana n''a pas bougé');
