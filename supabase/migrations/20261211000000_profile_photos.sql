-- Photo de profil et photo de couverture (« Modifier le profil »).
-- Les fichiers sont rangés avec les médias du fil (bucket post-media, dossier de la personne),
-- comme la voix du profil.

---------------------------------------------------------------------------
-- 1. La couverture, lisible comme la photo de profil
---------------------------------------------------------------------------
alter table public.profiles add column if not exists cover_path text;
grant select (cover_path) on public.profiles to authenticated;

-- On ne pose plus sa photo directement : la fonction vérifie que le fichier est dans son dossier.
revoke update (avatar_path) on public.profiles from authenticated;

-- Poser ou retirer (p_path null) sa photo de profil ('avatar') ou sa couverture ('cover').
create or replace function public.set_profile_photo(p_kind text, p_path text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'not signed in';
    end if;
    if p_kind not in ('avatar', 'cover') then
        raise exception 'invalid photo kind';
    end if;
    if p_path is not null and (split_part(p_path, '/', 1) <> auth.uid()::text or char_length(p_path) > 300) then
        raise exception 'invalid photo path';
    end if;
    if p_kind = 'avatar' then
        update public.profiles set avatar_path = p_path where id = auth.uid();
    else
        update public.profiles set cover_path = p_path where id = auth.uid();
    end if;
end;
$$;
revoke execute on function public.set_profile_photo(text, text) from public, anon;
grant execute on function public.set_profile_photo(text, text) to authenticated;

---------------------------------------------------------------------------
-- 2. Qui peut voir les photos : tout membre connecté, sauf en cas de blocage
---------------------------------------------------------------------------
create or replace function public.can_read_post_media(object_name text)
returns boolean language sql stable security definer set search_path = '' as $$
    select split_part(object_name, '/', 1) = auth.uid()::text
        or exists (select 1 from public.posts p where p.media_path = object_name and public.can_see_post(p))
        or exists (
            select 1 from public.profiles pr
            where object_name in (pr.voice_intro_path, pr.avatar_path, pr.cover_path)
              and not public.is_blocked_between(pr.id, auth.uid())
        );
$$;
revoke execute on function public.can_read_post_media(text) from public, anon;
grant execute on function public.can_read_post_media(text) to authenticated;

---------------------------------------------------------------------------
-- 3. Le résumé du profil donne les photos
---------------------------------------------------------------------------
create or replace function public.profile_summary(p_user uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'posts', (select count(*) from public.posts p
                  where p.author_id = p_user and (p.show_on_profile or p_user = auth.uid()) and public.can_see_post(p)),
        'reviews', (select count(*) from public.partner_reviews r where r.reviewee_id = p_user),
        'rating', (select round(avg(r.rating)::numeric, 1) from public.partner_reviews r where r.reviewee_id = p_user),
        'reviewed_by_me', exists (select 1 from public.partner_reviews r where r.reviewee_id = p_user and r.reviewer_id = auth.uid()),
        'words', case when p_user = auth.uid() then (select count(*) from public.notebook_entries n where n.user_id = p_user) end,
        'words_due', case when p_user = auth.uid() then (select count(*) from public.notebook_entries n where n.user_id = p_user and n.due_at <= now()) end,
        'voice_path', (select pr.voice_intro_path from public.profiles pr where pr.id = p_user),
        'voice_seconds', (select pr.voice_intro_seconds from public.profiles pr where pr.id = p_user),
        'avatar_path', (select pr.avatar_path from public.profiles pr where pr.id = p_user),
        'cover_path', (select pr.cover_path from public.profiles pr where pr.id = p_user)
    )
    where auth.uid() is not null and not public.is_blocked_between(p_user, auth.uid());
$$;
revoke execute on function public.profile_summary(uuid) from public, anon;
grant execute on function public.profile_summary(uuid) to authenticated;
