-- Scénario « Sa voix » sur le profil : poser, écouter, bloquer, retirer.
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

-- a = Ana, b = Budi, c = Citra (que Ana bloquera)
insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000000a1'), ('00000000-0000-0000-0000-0000000000b1'),
 ('00000000-0000-0000-0000-0000000000c1');
insert into public.profiles (id, first_name, birth_date, city, time_zone) values
 ('00000000-0000-0000-0000-0000000000a1', 'Ana', '1995-01-01', 'Lyon', 'Europe/Paris'),
 ('00000000-0000-0000-0000-0000000000b1', 'Budi', '1996-02-02', 'Bandung', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000000c1', 'Citra', '1997-03-03', 'Jakarta', 'Asia/Jakarta');

\echo 'Ana pose sa voix, seulement dans son dossier et avec une durée valable'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select pg_temp.refused($$select public.set_voice_intro('00000000-0000-0000-0000-0000000000b1/voice.m4a', 12)$$);
select pg_temp.refused($$select public.set_voice_intro('00000000-0000-0000-0000-0000000000a1/voice.m4a', 0)$$);
select pg_temp.refused($$select public.set_voice_intro('00000000-0000-0000-0000-0000000000a1/voice.m4a', 90)$$);
select public.set_voice_intro('00000000-0000-0000-0000-0000000000a1/voice-1.m4a', 14);
select pg_temp.check(
    (public.profile_summary('00000000-0000-0000-0000-0000000000a1') ->> 'voice_seconds')::int = 14,
    'le résumé donne la durée');

\echo 'Budi l''écoute ; Citra, bloquée par Ana, non'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b1');
select pg_temp.check(
    public.profile_summary('00000000-0000-0000-0000-0000000000a1') ->> 'voice_path'
        = '00000000-0000-0000-0000-0000000000a1/voice-1.m4a',
    'Budi voit le chemin');
select pg_temp.check(public.can_read_post_media('00000000-0000-0000-0000-0000000000a1/voice-1.m4a'), 'Budi peut lire le fichier');
select pg_temp.check(not public.can_read_post_media('00000000-0000-0000-0000-0000000000a1/autre.m4a'), 'pas les autres fichiers d''Ana');
insert into public.blocks (blocker_id, blocked_id) values
 ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-0000000000c1');
select pg_temp.as_user('00000000-0000-0000-0000-0000000000c1');
select pg_temp.check(not public.can_read_post_media('00000000-0000-0000-0000-0000000000a1/voice-1.m4a'), 'Citra ne peut pas lire');

\echo 'Ana retire sa voix'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a1');
select public.set_voice_intro(null, null);
select pg_temp.check(
    public.profile_summary('00000000-0000-0000-0000-0000000000a1') ->> 'voice_path' is null,
    'plus de voix');
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b1');
select pg_temp.check(not public.can_read_post_media('00000000-0000-0000-0000-0000000000a1/voice-1.m4a'), 'le fichier n''est plus lisible');
