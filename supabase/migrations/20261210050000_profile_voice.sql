-- « Sa voix · 0:14 » sur le profil (maquette 12) : quelques secondes enregistrées par la personne,
-- rangées avec les médias du fil (bucket post-media, dossier de l'auteur).

---------------------------------------------------------------------------
-- 1. La voix du profil
---------------------------------------------------------------------------
alter table public.profiles
    add column if not exists voice_intro_path text,
    add column if not exists voice_intro_seconds integer
        check (voice_intro_seconds between 1 and 60);

-- Poser ou retirer (p_path null) sa voix. Le fichier doit être dans son propre dossier.
create or replace function public.set_voice_intro(p_path text, p_seconds integer)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'not signed in';
    end if;
    if p_path is not null
       and (split_part(p_path, '/', 1) <> auth.uid()::text or p_seconds is null or p_seconds not between 1 and 60) then
        raise exception 'invalid voice intro';
    end if;
    update public.profiles
    set voice_intro_path = p_path,
        voice_intro_seconds = case when p_path is null then null else p_seconds end
    where id = auth.uid();
end;
$$;
revoke execute on function public.set_voice_intro(text, integer) from public, anon;
grant execute on function public.set_voice_intro(text, integer) to authenticated;

---------------------------------------------------------------------------
-- 2. Qui peut l'écouter : tout membre connecté, sauf en cas de blocage
---------------------------------------------------------------------------
create or replace function public.can_read_post_media(object_name text)
returns boolean language sql stable security definer set search_path = '' as $$
    select split_part(object_name, '/', 1) = auth.uid()::text
        or exists (select 1 from public.posts p where p.media_path = object_name and public.can_see_post(p))
        or exists (
            select 1 from public.profiles pr
            where pr.voice_intro_path = object_name and not public.is_blocked_between(pr.id, auth.uid())
        );
$$;
revoke execute on function public.can_read_post_media(text) from public, anon;
grant execute on function public.can_read_post_media(text) to authenticated;

-- Remplacer sa voix supprime l'ancien fichier : chacun peut effacer ce qui est dans son dossier.
drop policy if exists "delete own post media" on storage.objects;
create policy "delete own post media"
    on storage.objects for delete to authenticated
    using (bucket_id = 'post-media' and split_part(name, '/', 1) = auth.uid()::text);

---------------------------------------------------------------------------
-- 3. Le résumé du profil donne la voix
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
        'voice_seconds', (select pr.voice_intro_seconds from public.profiles pr where pr.id = p_user)
    )
    where auth.uid() is not null and not public.is_blocked_between(p_user, auth.uid());
$$;
revoke execute on function public.profile_summary(uuid) from public, anon;
grant execute on function public.profile_summary(uuid) to authenticated;
