-- Scénario identifiants Prénom#1234 : attribution, unicité, recherche, blocage.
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
 ('00000000-0000-0000-0000-0000000002a1'), ('00000000-0000-0000-0000-0000000002b1'),
 ('00000000-0000-0000-0000-0000000002c1');
-- L'app essaie d'imposer son numéro : le serveur l'ignore.
insert into public.profiles (id, first_name, birth_date, tag) values
 ('00000000-0000-0000-0000-0000000002a1', 'Ana', '1995-01-01', 7),
 ('00000000-0000-0000-0000-0000000002b1', 'Budi', '1996-02-02', null),
 ('00000000-0000-0000-0000-0000000002c1', 'ana', '1997-03-03', null);
insert into public.user_languages (user_id, language_code, is_native, level) values
 ('00000000-0000-0000-0000-0000000002a1', 'fr', true, null),
 ('00000000-0000-0000-0000-0000000002a1', 'id', false, 'A2'),
 ('00000000-0000-0000-0000-0000000002b1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000002b1', 'fr', false, 'A2'),
 ('00000000-0000-0000-0000-0000000002c1', 'id', true, null),
 ('00000000-0000-0000-0000-0000000002c1', 'fr', false, 'A1');

select pg_temp.check((select count(*) from public.profiles where tag is null) = 0, 'chaque profil a un numéro');
select pg_temp.check(
    (select count(distinct tag) from public.profiles where lower(first_name) = 'ana') = 2,
    'Ana et ana n''ont pas le même numéro'
);

set role authenticated;

\echo 'Budi retrouve Ana par son identifiant'
select pg_temp.as_user('00000000-0000-0000-0000-0000000002a1');
select public.my_tag() as ana_tag \gset
select pg_temp.as_user('00000000-0000-0000-0000-0000000002b1');
select pg_temp.check(
    (select id from public.find_partner_by_tag(' ANA ', :ana_tag)) = '00000000-0000-0000-0000-0000000002a1',
    'recherche sans tenir compte de la casse ni des espaces'
);
select pg_temp.check(
    (select count(*) from public.find_partner_by_tag('Ana', case when :ana_tag = 9999 then 1 else :ana_tag + 1 end)) = 0
        or (select id from public.find_partner_by_tag('Ana', case when :ana_tag = 9999 then 1 else :ana_tag + 1 end))
           = '00000000-0000-0000-0000-0000000002c1',
    'un autre numéro ne donne pas Ana'
);

\echo 'On ne se trouve pas soi-même'
select public.my_tag() as budi_tag \gset
select pg_temp.check((select count(*) from public.find_partner_by_tag('Budi', :budi_tag)) = 0, 'pas soi-même');

\echo 'Le numéro ne se change pas'
reset role;
update public.profiles set tag = 1234 where id = '00000000-0000-0000-0000-0000000002b1';
select pg_temp.check(
    (select tag from public.profiles where id = '00000000-0000-0000-0000-0000000002b1') = :budi_tag,
    'le numéro reste celui du serveur'
);

\echo 'Après un blocage, Ana devient introuvable'
insert into public.blocks (blocker_id, blocked_id)
values ('00000000-0000-0000-0000-0000000002a1', '00000000-0000-0000-0000-0000000002b1');
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000002b1');
select pg_temp.check((select count(*) from public.find_partner_by_tag('Ana', :ana_tag)) = 0, 'bloqué : introuvable');

\echo 'Les visiteurs ne cherchent pas'
reset role;
set role anon;
do $$
begin
    perform public.find_partner_by_tag('Ana', 1);
    raise exception 'NOT REFUSED';
exception when insufficient_privilege then null;
end $$;
