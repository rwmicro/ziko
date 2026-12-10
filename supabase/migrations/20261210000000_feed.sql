-- Le Fil public (maquettes 24, 25 et 33) : on publie un texte, une photo ou un vocal dans la langue
-- qu'on apprend, les natifs corrigent, tout le monde peut aimer et signaler.
--
-- Les tables sont fermées : l'app lit et écrit par les fonctions ci-dessous, qui appliquent
-- les blocages, les comptes bannis, les publications réservées aux partenaires et les limites.

---------------------------------------------------------------------------
-- 1. Publications
---------------------------------------------------------------------------
create table if not exists public.posts (
    id uuid primary key default gen_random_uuid(),
    author_id uuid not null references public.profiles (id) on delete cascade,
    -- La langue dans laquelle c'est écrit (ou dit) : celle qu'on apprend, en général.
    language text not null check (language ~ '^[a-z]{2,3}$'),
    kind text not null default 'text' check (kind in ('text', 'photo', 'voice')),
    -- Le texte, ou la légende d'une photo ou d'un vocal.
    body text check (char_length(body) <= 2000),
    -- « <auteur>/<fichier> » dans le seau post-media.
    media_path text,
    voice_seconds int check (voice_seconds is null or voice_seconds between 1 and 300),
    -- La question du jour à laquelle la publication répond, s'il y en a une.
    prompt text check (char_length(prompt) <= 300),
    show_on_profile boolean not null default true,
    allow_corrections boolean not null default true,
    partners_only boolean not null default false,
    -- Masquée par l'équipe après un signalement.
    hidden boolean not null default false,
    created_at timestamptz not null default now(),
    check (kind = 'text' or media_path is not null),
    check (kind <> 'text' or char_length(btrim(coalesce(body, ''))) > 0)
);
create index if not exists posts_created_idx on public.posts (created_at desc) where not hidden;
create index if not exists posts_author_idx on public.posts (author_id, created_at desc);
create index if not exists posts_language_idx on public.posts (language, created_at desc) where not hidden;
alter table public.posts enable row level security;
revoke all on public.posts from public, anon, authenticated;

create table if not exists public.post_likes (
    post_id uuid not null references public.posts (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (post_id, user_id)
);
alter table public.post_likes enable row level security;
revoke all on public.post_likes from public, anon, authenticated;

-- Une correction par personne et par publication : on la remplace si on se reprend.
create table if not exists public.post_corrections (
    id uuid primary key default gen_random_uuid(),
    post_id uuid not null references public.posts (id) on delete cascade,
    author_id uuid not null references public.profiles (id) on delete cascade,
    original text not null check (char_length(original) between 1 and 2000),
    corrected text not null check (char_length(corrected) between 1 and 2000),
    note text check (char_length(note) <= 500),
    created_at timestamptz not null default now(),
    unique (post_id, author_id)
);
create index if not exists post_corrections_post_idx on public.post_corrections (post_id, created_at desc);
alter table public.post_corrections enable row level security;
revoke all on public.post_corrections from public, anon, authenticated;

create table if not exists public.post_reports (
    id uuid primary key default gen_random_uuid(),
    post_id uuid not null references public.posts (id) on delete cascade,
    reporter_id uuid not null references public.profiles (id) on delete cascade,
    reason text not null check (reason in ('mockery', 'hateful', 'sexual', 'scam', 'other')),
    details text check (char_length(details) <= 1000),
    status text not null default 'open' check (status in ('open', 'reviewed', 'dismissed')),
    created_at timestamptz not null default now(),
    unique (post_id, reporter_id)
);
create index if not exists post_reports_open_idx on public.post_reports (created_at) where status = 'open';
alter table public.post_reports enable row level security;
revoke all on public.post_reports from public, anon, authenticated;

---------------------------------------------------------------------------
-- 2. Qui voit quoi
---------------------------------------------------------------------------
-- Deux personnes sont partenaires dès qu'elles ont une discussion acceptée.
create or replace function public.are_partners(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1
        from public.conversation_members ma
        join public.conversation_members mb on mb.conversation_id = ma.conversation_id
        join public.conversations c on c.id = ma.conversation_id
        where ma.user_id = a and mb.user_id = b and c.status = 'accepted'
    );
$$;
revoke execute on function public.are_partners(uuid, uuid) from public, anon, authenticated;

-- L'un a bloqué l'autre, dans un sens ou dans l'autre.
create or replace function public.is_blocked_between(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.blocks x
        where (x.blocker_id = a and x.blocked_id = b) or (x.blocker_id = b and x.blocked_id = a)
    );
$$;
revoke execute on function public.is_blocked_between(uuid, uuid) from public, anon, authenticated;

create or replace function public.is_banned(uid uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select coalesce((select u.banned_until > now() from auth.users u where u.id = uid), false);
$$;
revoke execute on function public.is_banned(uuid) from public, anon, authenticated;

-- La personne connectée peut voir cette publication.
create or replace function public.can_see_post(p public.posts)
returns boolean language sql stable security definer set search_path = '' as $$
    select auth.uid() is not null
       and (p.author_id = auth.uid() or (
            not p.hidden
            and not public.is_banned(p.author_id)
            and not public.is_blocked_between(p.author_id, auth.uid())
            and (not p.partners_only or public.are_partners(p.author_id, auth.uid()))
       ));
$$;
revoke execute on function public.can_see_post(public.posts) from public, anon, authenticated;

---------------------------------------------------------------------------
-- 3. Lire le fil
---------------------------------------------------------------------------
-- p_tab : 'for_you' (les langues que je parle ou apprends), 'to_correct' (ma langue natale,
-- pas encore corrigées par moi), 'partners' (mes partenaires), 'profile' (les publications
-- de p_author affichées sur son profil), 'mine' (toutes les miennes).
create or replace function public.feed(
    p_tab text default 'for_you',
    p_author uuid default null,
    p_before timestamptz default null,
    p_limit int default 30
)
returns table (
    id uuid,
    author_id uuid,
    first_name text,
    avatar_path text,
    city text,
    is_verified boolean,
    language text,
    kind text,
    body text,
    media_path text,
    voice_seconds int,
    prompt text,
    allow_corrections boolean,
    created_at timestamptz,
    likes int,
    liked boolean,
    corrections int,
    last_correction jsonb,
    mine boolean
)
language sql stable security definer set search_path = '' as $$
    with me as (select auth.uid() as uid),
    my_languages as (
        select l.language_code, l.is_native from public.user_languages l, me where l.user_id = me.uid
    )
    select p.id, p.author_id, a.first_name, a.avatar_path,
           case when a.show_city then a.city end, a.is_verified,
           p.language, p.kind, p.body, p.media_path, p.voice_seconds, p.prompt, p.allow_corrections, p.created_at,
           (select count(*)::int from public.post_likes k where k.post_id = p.id),
           exists (select 1 from public.post_likes k, me where k.post_id = p.id and k.user_id = me.uid),
           (select count(*)::int from public.post_corrections c where c.post_id = p.id),
           (select jsonb_build_object(
                'author', ca.first_name,
                'city', case when ca.show_city then ca.city end,
                'original', c.original,
                'corrected', c.corrected)
            from public.post_corrections c
            join public.profiles ca on ca.id = c.author_id
            where c.post_id = p.id
              and not public.is_blocked_between(c.author_id, (select uid from me))
            order by c.created_at desc limit 1),
           p.author_id = (select uid from me)
    from public.posts p
    join public.profiles a on a.id = p.author_id, me
    where me.uid is not null
      and public.can_see_post(p)
      and (p_before is null or p.created_at < p_before)
      and case coalesce(p_tab, 'for_you')
          when 'for_you' then p.language in (select language_code from my_languages)
          when 'to_correct' then p.allow_corrections
               and p.author_id <> me.uid
               and p.language in (select language_code from my_languages where is_native)
               and not exists (select 1 from public.post_corrections c where c.post_id = p.id and c.author_id = me.uid)
          when 'partners' then p.author_id <> me.uid and public.are_partners(p.author_id, me.uid)
          when 'profile' then p.author_id = p_author and (p.show_on_profile or p.author_id = me.uid)
          when 'mine' then p.author_id = me.uid
          else false
      end
    order by p.created_at desc
    limit least(greatest(coalesce(p_limit, 30), 1), 50);
$$;
revoke execute on function public.feed(text, uuid, timestamptz, int) from public, anon;
grant execute on function public.feed(text, uuid, timestamptz, int) to authenticated;

---------------------------------------------------------------------------
-- 4. Publier, aimer, corriger, signaler
---------------------------------------------------------------------------
create or replace function public.create_post(
    p_id uuid,
    p_language text,
    p_kind text default 'text',
    p_body text default null,
    p_media_path text default null,
    p_voice_seconds int default null,
    p_prompt text default null,
    p_show_on_profile boolean default true,
    p_allow_corrections boolean default true,
    p_partners_only boolean default false
)
returns uuid language plpgsql security definer set search_path = '' as $$
declare new_id uuid := coalesce(p_id, gen_random_uuid());
begin
    if auth.uid() is null or not exists (select 1 from public.profiles where id = auth.uid()) then
        raise exception 'not signed in';
    end if;
    if public.is_banned(auth.uid()) then
        raise exception 'account suspended';
    end if;
    -- On publie dans une de ses langues : celle qu'on apprend, ou sa langue natale.
    if not exists (select 1 from public.user_languages l where l.user_id = auth.uid() and l.language_code = p_language) then
        raise exception 'invalid language';
    end if;
    -- Un fichier vient de son propre dossier.
    if p_media_path is not null and split_part(p_media_path, '/', 1) <> auth.uid()::text then
        raise exception 'invalid media';
    end if;
    if (select count(*) from public.posts p where p.author_id = auth.uid() and p.created_at > now() - interval '1 day') >= 20 then
        raise exception 'too many posts';
    end if;
    insert into public.posts (id, author_id, language, kind, body, media_path, voice_seconds, prompt,
                              show_on_profile, allow_corrections, partners_only)
    values (new_id, auth.uid(), p_language, coalesce(p_kind, 'text'),
            nullif(btrim(coalesce(p_body, '')), ''), p_media_path, p_voice_seconds, nullif(btrim(coalesce(p_prompt, '')), ''),
            coalesce(p_show_on_profile, true), coalesce(p_allow_corrections, true), coalesce(p_partners_only, false))
    on conflict (id) do nothing;
    return new_id;
end;
$$;
revoke execute on function public.create_post(uuid, text, text, text, text, int, text, boolean, boolean, boolean) from public, anon;
grant execute on function public.create_post(uuid, text, text, text, text, int, text, boolean, boolean, boolean) to authenticated;

create or replace function public.delete_post(p_post uuid)
returns void language sql security definer set search_path = '' as $$
    delete from public.posts where id = p_post and author_id = auth.uid();
$$;
revoke execute on function public.delete_post(uuid) from public, anon;
grant execute on function public.delete_post(uuid) to authenticated;

-- J'aime (ou je n'aime plus) : renvoie le nouveau total.
create or replace function public.like_post(p_post uuid, p_liked boolean default true)
returns int language plpgsql security definer set search_path = '' as $$
declare p public.posts;
begin
    select * into p from public.posts where id = p_post;
    if p.id is null or not public.can_see_post(p) then
        raise exception 'post not found';
    end if;
    if p_liked then
        insert into public.post_likes (post_id, user_id) values (p_post, auth.uid()) on conflict do nothing;
    else
        delete from public.post_likes where post_id = p_post and user_id = auth.uid();
    end if;
    return (select count(*)::int from public.post_likes where post_id = p_post);
end;
$$;
revoke execute on function public.like_post(uuid, boolean) from public, anon;
grant execute on function public.like_post(uuid, boolean) to authenticated;

-- Corriger la publication de quelqu'un d'autre, si elle accepte les corrections.
create or replace function public.correct_post(p_post uuid, p_original text, p_corrected text, p_note text default null)
returns void language plpgsql security definer set search_path = '' as $$
declare p public.posts;
begin
    select * into p from public.posts where id = p_post;
    if p.id is null or not public.can_see_post(p) then
        raise exception 'post not found';
    end if;
    if p.author_id = auth.uid() then
        raise exception 'own post';
    end if;
    if not p.allow_corrections then
        raise exception 'corrections closed';
    end if;
    if btrim(coalesce(p_original, '')) = '' or btrim(coalesce(p_corrected, '')) = ''
       or btrim(p_original) = btrim(p_corrected) then
        raise exception 'empty correction';
    end if;
    if (select count(*) from public.post_corrections c where c.author_id = auth.uid() and c.created_at > now() - interval '1 day') >= 50 then
        raise exception 'too many corrections';
    end if;
    insert into public.post_corrections (post_id, author_id, original, corrected, note)
    values (p_post, auth.uid(), btrim(p_original), btrim(p_corrected), nullif(btrim(coalesce(p_note, '')), ''))
    on conflict (post_id, author_id) do update
        set original = excluded.original, corrected = excluded.corrected, note = excluded.note, created_at = now();
end;
$$;
revoke execute on function public.correct_post(uuid, text, text, text) from public, anon;
grant execute on function public.correct_post(uuid, text, text, text) to authenticated;

-- Les corrections reçues par une publication, la plus récente d'abord.
create or replace function public.post_corrections_of(p_post uuid)
returns table (id uuid, author_id uuid, first_name text, city text, original text, corrected text, note text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select c.id, c.author_id, a.first_name, case when a.show_city then a.city end,
           c.original, c.corrected, c.note, c.created_at
    from public.post_corrections c
    join public.posts p on p.id = c.post_id
    join public.profiles a on a.id = c.author_id
    where c.post_id = p_post
      and public.can_see_post(p)
      and not public.is_blocked_between(c.author_id, auth.uid())
      and not public.is_banned(c.author_id)
    order by c.created_at desc
    limit 50;
$$;
revoke execute on function public.post_corrections_of(uuid) from public, anon;
grant execute on function public.post_corrections_of(uuid) to authenticated;

-- Signaler une publication (maquette 25), et bloquer son auteur si on le demande.
create or replace function public.report_post(p_post uuid, p_reason text, p_details text default null, p_block boolean default false)
returns void language plpgsql security definer set search_path = '' as $$
declare p public.posts;
begin
    select * into p from public.posts where id = p_post;
    if p.id is null or not public.can_see_post(p) or p.author_id = auth.uid() then
        raise exception 'invalid report';
    end if;
    if (select count(*) from public.post_reports r where r.reporter_id = auth.uid() and r.created_at > now() - interval '1 day') >= 20 then
        raise exception 'too many reports';
    end if;
    insert into public.post_reports (post_id, reporter_id, reason, details)
    values (p_post, auth.uid(), p_reason, nullif(btrim(coalesce(p_details, '')), ''))
    on conflict (post_id, reporter_id) do nothing;
    if coalesce(p_block, false) then
        insert into public.blocks (blocker_id, blocked_id) values (auth.uid(), p.author_id) on conflict do nothing;
    end if;
end;
$$;
revoke execute on function public.report_post(uuid, text, text, boolean) from public, anon;
grant execute on function public.report_post(uuid, text, text, boolean) to authenticated;

---------------------------------------------------------------------------
-- 5. Photos et vocaux du fil : un dossier par auteur
---------------------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'post-media', 'post-media', false, 10485760,
    array['image/jpeg', 'image/png', 'image/webp',
          'audio/mp4', 'audio/aac', 'audio/x-m4a', 'audio/webm', 'audio/ogg', 'audio/mpeg']
)
on conflict (id) do update set
    public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

-- Un fichier se lit si la publication qui l'utilise se voit (ou s'il est à moi, avant de publier).
create or replace function public.can_read_post_media(object_name text)
returns boolean language sql stable security definer set search_path = '' as $$
    select split_part(object_name, '/', 1) = auth.uid()::text
        or exists (select 1 from public.posts p where p.media_path = object_name and public.can_see_post(p));
$$;
revoke execute on function public.can_read_post_media(text) from public, anon;
grant execute on function public.can_read_post_media(text) to authenticated;

drop policy if exists "read visible post media" on storage.objects;
create policy "read visible post media"
    on storage.objects for select to authenticated
    using (bucket_id = 'post-media' and public.can_read_post_media(name));

drop policy if exists "upload own post media" on storage.objects;
create policy "upload own post media"
    on storage.objects for insert to authenticated
    with check (bucket_id = 'post-media' and split_part(name, '/', 1) = auth.uid()::text);
