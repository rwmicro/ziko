-- Scénario photo de profil et couverture : poser, voir, bloquer, retirer.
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

-- Ce que fait la fonction « photo-upload » : réserver la place, puis marquer la photo contrôlée.
create function pg_temp.upload(p text) returns void language plpgsql as $$
begin
    perform public.reserve_photo('post-media', p);
    update public.photo_uploads set checked_at = now() where bucket_id = 'post-media' and path = p;
end $$;

-- a = Ana, b = Budi, c = Citra (que Ana bloquera)
insert into auth.users (id) values
 ('00000000-0000-0000-0000-0000000000a4'), ('00000000-0000-0000-0000-0000000000b4'),
 ('00000000-0000-0000-0000-0000000000c4');
insert into public.profiles (id, first_name, birth_date, city, time_zone) values
 ('00000000-0000-0000-0000-0000000000a4', 'Ana', '1995-01-01', 'Lyon', 'Europe/Paris'),
 ('00000000-0000-0000-0000-0000000000b4', 'Budi', '1996-02-02', 'Bandung', 'Asia/Jakarta'),
 ('00000000-0000-0000-0000-0000000000c4', 'Citra', '1997-03-03', 'Jakarta', 'Asia/Jakarta');

\echo 'Ana pose ses photos, seulement dans son dossier'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a4');
select pg_temp.refused($$select public.set_profile_photo('avatar', '00000000-0000-0000-0000-0000000000b4/a.jpg')$$);
select pg_temp.refused($$select public.set_profile_photo('banner', '00000000-0000-0000-0000-0000000000a4/a.jpg')$$);

\echo 'Une photo pas passée par le contrôle est refusée'
select pg_temp.refused($$select public.set_profile_photo('avatar', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg')$$);
select pg_temp.check(not public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg'), 'place réservée');
select pg_temp.refused($$select public.set_profile_photo('avatar', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg')$$);
select pg_temp.upload('00000000-0000-0000-0000-0000000000a4/avatar-1.jpg');
select pg_temp.check(public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg'), 'un envoi rejoué est reconnu');
select pg_temp.upload('00000000-0000-0000-0000-0000000000a4/cover-1.jpg');

\echo 'Ni le dossier de quelqu''un d''autre, ni un autre type de fichier, ni un dépôt direct'
select pg_temp.refused($$select public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000b4/a.jpg')$$);
select pg_temp.refused($$select public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/a.svg')$$);
select pg_temp.refused($$select public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/../a.jpg')$$);
select pg_temp.refused($$select public.reserve_photo('selfies', '00000000-0000-0000-0000-0000000000a4/a.jpg')$$);
set role authenticated;
select pg_temp.refused($$insert into storage.objects (bucket_id, name) values ('post-media', '00000000-0000-0000-0000-0000000000a4/direct.jpg')$$);
select pg_temp.refused($$insert into storage.objects (bucket_id, name) values ('post-media', '00000000-0000-0000-0000-0000000000a4/direct.PNG')$$);
insert into storage.objects (bucket_id, name) values ('post-media', '00000000-0000-0000-0000-0000000000a4/voix.m4a');
select pg_temp.refused($$update public.photo_uploads set checked_at = now()$$);
select pg_temp.refused($$select public.photo_checked('post-media', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg')$$);
reset role;

select public.set_profile_photo('avatar', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg');
select public.set_profile_photo('cover', '00000000-0000-0000-0000-0000000000a4/cover-1.jpg');
select pg_temp.check(
    public.profile_summary('00000000-0000-0000-0000-0000000000a4') ->> 'avatar_path'
        = '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg',
    'le résumé donne la photo de profil');

\echo 'La photo ne se pose plus directement dans la table'
set role authenticated;
select pg_temp.refused($$update public.profiles set avatar_path = 'x/y.jpg' where id = '00000000-0000-0000-0000-0000000000a4'$$);
select pg_temp.refused($$update public.profiles set cover_path = 'x/y.jpg' where id = '00000000-0000-0000-0000-0000000000a4'$$);
select pg_temp.check(
    (select cover_path from public.profiles where id = '00000000-0000-0000-0000-0000000000a4')
        = '00000000-0000-0000-0000-0000000000a4/cover-1.jpg',
    'la couverture est lisible par un membre');
reset role;

\echo 'Budi voit les photos ; Citra, bloquée par Ana, non'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b4');
select pg_temp.check(public.can_read_post_media('00000000-0000-0000-0000-0000000000a4/avatar-1.jpg'), 'Budi lit la photo');
select pg_temp.check(public.can_read_post_media('00000000-0000-0000-0000-0000000000a4/cover-1.jpg'), 'Budi lit la couverture');
select pg_temp.check(not public.can_read_post_media('00000000-0000-0000-0000-0000000000a4/autre.jpg'), 'pas les autres fichiers');
insert into public.blocks (blocker_id, blocked_id) values
 ('00000000-0000-0000-0000-0000000000a4', '00000000-0000-0000-0000-0000000000c4');
select pg_temp.as_user('00000000-0000-0000-0000-0000000000c4');
select pg_temp.check(not public.can_read_post_media('00000000-0000-0000-0000-0000000000a4/avatar-1.jpg'), 'Citra ne voit pas la photo');

\echo 'Ana retire sa couverture'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a4');
select public.set_profile_photo('cover', null);
select pg_temp.check(public.profile_summary('00000000-0000-0000-0000-0000000000a4') ->> 'cover_path' is null, 'plus de couverture');
select pg_temp.as_user('00000000-0000-0000-0000-0000000000b4');
select pg_temp.check(not public.can_read_post_media('00000000-0000-0000-0000-0000000000a4/cover-1.jpg'), 'l''ancien fichier n''est plus lisible');

\echo 'Interrupteur « photos » coupé : plus de photo de profil, mais on peut toujours retirer la sienne'
select pg_temp.as_user('00000000-0000-0000-0000-0000000000a4');
insert into public.app_settings (key, value) values ('kill_switches', '{"photos": false}')
    on conflict (key) do update set value = excluded.value;
select pg_temp.refused($$select public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/avatar-2.jpg')$$);
select pg_temp.refused($$select public.set_profile_photo('avatar', '00000000-0000-0000-0000-0000000000a4/avatar-1.jpg')$$);
select public.set_profile_photo('avatar', null);
delete from public.app_settings where key = 'kill_switches';

\echo 'Pas plus de 60 photos par heure'
select count(public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/serie-' || n || '.jpg')) from generate_series(1, 58) n;
select pg_temp.refused($$select public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/de-trop.jpg')$$);
select pg_temp.check(public.reserve_photo('post-media', '00000000-0000-0000-0000-0000000000a4/cover-1.jpg'), 'un envoi rejoué passe encore');

\echo 'Analyse des photos : un plafond par mois, et le compte des refus'
insert into public.app_settings (key, value) values ('limits', '{"photo_scans_month": 2}')
    on conflict (key) do update set value = public.app_settings.value || excluded.value;
select pg_temp.check((select used = 0 and cap = 2 and not failing from public.photo_scan_usage()), 'rien ce mois-ci');
select pg_temp.check(public.use_photo_scan(), 'première analyse');
select public.record_photo_scan('post-media', '00000000-0000-0000-0000-0000000000a4/serie-1.jpg', 'refused', false);
select pg_temp.check((select scan = 'refused' and checked_at is null from public.photo_uploads
    where path = '00000000-0000-0000-0000-0000000000a4/serie-1.jpg'), 'la photo refusée reste inutilisable');
select pg_temp.refused($$select public.set_profile_photo('avatar', '00000000-0000-0000-0000-0000000000a4/serie-1.jpg')$$);
select pg_temp.check(public.use_photo_scan(), 'deuxième analyse');
select public.record_photo_scan('post-media', '00000000-0000-0000-0000-0000000000a4/serie-2.jpg', 'skipped', true);
select pg_temp.check((select failing and refused = 1 from public.photo_scan_usage()), 'la panne se voit');
select pg_temp.check(not public.use_photo_scan(), 'plafond atteint');
select pg_temp.check((select used = 2 from public.photo_scan_usage()), 'jamais au-delà du plafond');
set role authenticated;
select pg_temp.refused($$select public.use_photo_scan()$$);
select pg_temp.refused($$select public.record_photo_scan('post-media', 'x', 'clean', false)$$);
select pg_temp.refused($$select * from public.photo_scans$$);
reset role;
