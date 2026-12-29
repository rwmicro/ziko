-- Ce que l'app lit au démarrage : versions minimales, interrupteurs, message de maintenance.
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

-- a = Martin (admin), r = Rina (modératrice), s = Sam (support), m = membre, n = autre membre
create function pg_temp.as_user(u text, aal text default 'aal2') returns void language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', u, false);
    perform set_config('request.jwt.claims', json_build_object('sub', u, 'aal', aal)::text, false);
end $$;
insert into auth.users (id, email) values ('00000000-0000-0000-0000-0000000000a1', 'martin@ziko.app');
insert into public.admin_members (user_id, display_name, role) values
 ('00000000-0000-0000-0000-0000000000a1', 'Martin', 'admin');

\echo 'Sans être connecté'
set role anon;
select pg_temp.check((public.app_config() #>> '{versions,android,min}') = '0.2.0', 'les testeurs Android passent');
select pg_temp.check((public.app_config() #>> '{versions,ios,min}') = '0.2.0', 'les testeurs iOS passent');
select pg_temp.check((public.app_config() #>> '{switches,signups}') = 'true', 'inscriptions ouvertes');
select pg_temp.check((public.app_config() #>> '{switches,signups_id}') = 'true', 'inscriptions ouvertes en Indonésie');
select pg_temp.check((public.app_config() #>> '{switches,maintenance}') = 'false', 'pas de maintenance');
select pg_temp.check(jsonb_typeof(public.app_config() -> 'maintenance_message') = 'string', 'message de maintenance');
select pg_temp.refused($$select public.admin_set_version('android', '0.2.0', '0.3.0')$$);
reset role;

\echo 'Réglages de l''équipe'
set role authenticated;
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.admin_set_version('android', '0.9.0', '0.10.0');
select pg_temp.check((public.app_config() #>> '{versions,android,min}') = '0.9.0', 'nouveau minimum lu par l''app');
select pg_temp.refused($$select public.admin_set_version('android', '10.0.0', '1.0.0')$$);
select pg_temp.refused($$select public.admin_set_version('android', 'v1', '1.0.0')$$);
select pg_temp.refused($$select public.admin_set_version('android', '1.0', '1.0.0')$$);
reset role;
