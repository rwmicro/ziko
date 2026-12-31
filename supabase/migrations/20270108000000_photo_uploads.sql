-- Photos : elles passent toutes par la fonction « photo-upload », qui les contrôle et les nettoie.
--   1. le registre des photos passées par elle, et la limite d'envois par heure ;
--   2. le stockage refuse une image déposée directement ;
--   3. profil, publications et messages n'acceptent qu'une photo du registre ; l'interrupteur « photos » vaut aussi
--      pour le profil ;
--   4. série du jour : un cadeau n'est annoncé que s'il entre dans la réserve (5 gels au plus).
-- Peut être rejouée sans rien dupliquer.

---------------------------------------------------------------------------
-- 1. Le registre
---------------------------------------------------------------------------
create table if not exists public.photo_uploads (
    bucket_id text not null,
    path text not null,
    user_id uuid not null references public.profiles (id) on delete cascade,
    created_at timestamptz not null default now(),
    -- Posé par la fonction une fois la photo nettoyée et rangée.
    checked_at timestamptz,
    primary key (bucket_id, path)
);
create index if not exists photo_uploads_user_idx on public.photo_uploads (user_id, created_at desc);
alter table public.photo_uploads enable row level security;
revoke all on public.photo_uploads from public, anon, authenticated;
grant select, update on public.photo_uploads to service_role;

-- Ai-je le droit de ranger une photo ici ? Appelée par « photo-upload » avec le jeton de la personne, avant de lire
-- la photo. Vrai si cette photo est déjà rangée (un envoi rejoué), faux s'il faut la ranger.
create or replace function public.reserve_photo(p_bucket text, p_path text)
returns boolean language plpgsql security definer set search_path = '' as $$
declare
    uid uuid := auth.uid();
    folder text := split_part(p_path, '/', 1);
    known public.photo_uploads;
begin
    if uid is null then
        raise exception 'not signed in';
    end if;
    if not public.photos_open() then
        raise exception 'photos_disabled' using errcode = 'P0001';
    end if;
    if p_path is null or p_path !~ '^[0-9a-f-]{36}/[A-Za-z0-9_-]{1,100}\.jpg$' then
        raise exception 'invalid photo path';
    end if;
    if p_bucket = 'post-media' then
        if folder <> uid::text then raise exception 'invalid photo path'; end if;
    elsif p_bucket = 'chat-media' then
        if not coalesce(public.can_post_in(public.media_conversation(p_path)), false) then
            raise exception 'invalid photo path';
        end if;
    else
        raise exception 'invalid photo path';
    end if;

    perform pg_advisory_xact_lock(hashtext('photo_upload:' || uid));
    select * into known from public.photo_uploads u where u.bucket_id = p_bucket and u.path = p_path;
    if known.path is not null then
        if known.user_id <> uid then raise exception 'invalid photo path'; end if;
        return known.checked_at is not null;
    end if;
    if (select count(*) from public.photo_uploads u
        where u.user_id = uid and u.created_at > now() - interval '1 hour') >= public.app_limit('photos', 60) then
        raise exception 'photo rate limit' using errcode = 'PT429';
    end if;
    insert into public.photo_uploads (bucket_id, path, user_id) values (p_bucket, p_path, uid);
    return false;
end;
$$;
revoke execute on function public.reserve_photo(text, text) from public, anon;
grant execute on function public.reserve_photo(text, text) to authenticated;

create or replace function public.photo_checked(p_bucket text, p_path text)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (select 1 from public.photo_uploads u
                   where u.bucket_id = p_bucket and u.path = p_path and u.checked_at is not null);
$$;
revoke execute on function public.photo_checked(text, text) from public, anon, authenticated;

---------------------------------------------------------------------------
-- 2. Le stockage : les vocaux se déposent toujours directement, les images non
---------------------------------------------------------------------------
-- Sans cette règle, on pourrait effacer une photo contrôlée puis en déposer une autre sous le même nom.
create or replace function public.is_image_name(object_name text)
returns boolean language sql immutable set search_path = '' as $$
    select object_name ~* '\.(jpe?g|png|webp|gif|heic|heif|avif|bmp|svg)$';
$$;
grant execute on function public.is_image_name(text) to authenticated;

drop policy if exists "members upload chat media" on storage.objects;
create policy "members upload chat media"
    on storage.objects for insert to authenticated
    with check (
        bucket_id = 'chat-media'
        and position('..' in name) = 0
        and not public.is_image_name(name)
        and public.can_read_media(public.media_conversation(name))
        and public.can_post_in(public.media_conversation(name))
    );

drop policy if exists "upload own post media" on storage.objects;
create policy "upload own post media"
    on storage.objects for insert to authenticated
    with check (
        bucket_id = 'post-media'
        and split_part(name, '/', 1) = auth.uid()::text
        and not public.is_image_name(name)
    );

---------------------------------------------------------------------------
-- 3. Profil, publications, messages
---------------------------------------------------------------------------
create or replace function public.set_profile_photo(p_kind text, p_path text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'not signed in';
    end if;
    if p_kind is null or p_kind not in ('avatar', 'cover') then
        raise exception 'invalid photo kind';
    end if;
    if p_path is not null then
        if not public.photos_open() then
            raise exception 'photos_disabled' using errcode = 'P0001';
        end if;
        if split_part(p_path, '/', 1) <> auth.uid()::text or not public.photo_checked('post-media', p_path) then
            raise exception 'invalid photo path';
        end if;
    end if;
    if p_kind = 'avatar' then
        update public.profiles set avatar_path = p_path where id = auth.uid();
    else
        update public.profiles set cover_path = p_path where id = auth.uid();
    end if;
end;
$$;

create or replace function public.guard_message()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    -- Seulement ce qu'une personne envoie elle-même, pas ce que la base écrit.
    if auth.uid() is null or new.sender_id is distinct from auth.uid() then return new; end if;
    if new.kind = 'photo' then
        if not public.photos_open() then
            raise exception 'photos_disabled' using errcode = 'P0001';
        end if;
        if not public.photo_checked('chat-media', new.media_path) then
            raise exception 'invalid photo path';
        end if;
    end if;
    if (select count(*) from public.messages m
        where m.sender_id = new.sender_id and m.created_at > now() - interval '1 minute')
       >= public.app_limit('messages', 30) then
        raise exception 'message rate limit' using errcode = 'PT429'; -- PostgREST répond 429 : l'app réessaie seule
    end if;
    return new;
end;
$$;

create or replace function public.guard_post_photo()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then return new; end if;
    if not public.photos_open() then
        raise exception 'photos_disabled' using errcode = 'P0001';
    end if;
    if not public.photo_checked('post-media', new.media_path) then
        raise exception 'invalid photo path';
    end if;
    return new;
end;
$$;

---------------------------------------------------------------------------
-- 4. Série du jour
---------------------------------------------------------------------------
create or replace function public.open_today()
returns table (
    streak_days int,
    best_days int,
    week_day int,
    first_open boolean,
    rewarded boolean,
    saved_by_freeze boolean,
    previous_days int,
    freezes int,
    rewards_total int
)
language plpgsql security definer set search_path = '' as $$
declare
    uid uuid := auth.uid();
    today date;
    last_day date;
    is_first boolean := false;
    did_reward boolean := false;
    did_save boolean := false;
    prev int := 0;
    n int;
    st public.daily_streaks;
begin
    if uid is null or not exists (select 1 from public.profiles p where p.id = uid) then
        raise exception 'not signed in';
    end if;
    today := (now() at time zone public.safe_time_zone(
        coalesce((select p.time_zone from public.profiles p where p.id = uid), 'UTC')))::date;
    -- Deux ouvertures simultanées (deux appareils) ne donnent qu'une flamme.
    perform pg_advisory_xact_lock(hashtext('daily_open:' || uid));
    insert into public.daily_streaks (user_id) values (uid) on conflict do nothing;
    select * into st from public.daily_streaks s where s.user_id = uid;

    if not exists (select 1 from public.daily_opens o where o.user_id = uid and o.day = today) then
        is_first := true;
        select max(o.day) into last_day from public.daily_opens o where o.user_id = uid;
        if last_day is not null and last_day < today - 1 then
            prev := public.open_run(uid, last_day);
            -- Un seul jour manqué, et un gel en stock : il est utilisé tout seul.
            if last_day = today - 2 and st.bonus_freezes > 0 then
                insert into public.daily_opens (user_id, day, saved) values (uid, today - 1, true);
                update public.daily_streaks s set bonus_freezes = s.bonus_freezes - 1 where s.user_id = uid;
                did_save := true;
                prev := 0;
            end if;
        end if;
        insert into public.daily_opens (user_id, day) values (uid, today);
    end if;

    n := public.open_run(uid, today);
    if is_first and n % 7 = 0 then
        -- Réserve pleine : pas de cadeau, donc pas d'annonce.
        update public.daily_streaks s
        set bonus_freezes = s.bonus_freezes + 1, rewards = s.rewards + 1
        where s.user_id = uid and s.bonus_freezes < 5;
        did_reward := found;
    end if;
    update public.daily_streaks s set best = greatest(s.best, n), updated_at = now() where s.user_id = uid;
    select * into st from public.daily_streaks s where s.user_id = uid;

    return query select n, st.best, ((n - 1) % 7) + 1, is_first, did_reward, did_save, prev,
        st.bonus_freezes, st.rewards;
end;
$$;
