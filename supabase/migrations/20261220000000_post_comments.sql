-- Commentaires sous les publications du Fil : discuter sans forcément corriger.
-- Comme le reste du Fil, la table est fermée : tout passe par des fonctions qui appliquent
-- les règles de visibilité (can_see_post), de blocage et de bannissement.

create table if not exists public.post_comments (
    id uuid primary key default gen_random_uuid(),
    post_id uuid not null references public.posts (id) on delete cascade,
    author_id uuid not null references public.profiles (id) on delete cascade,
    body text not null check (char_length(btrim(body)) between 1 and 1000),
    hidden boolean not null default false,
    created_at timestamptz not null default now()
);
create index if not exists post_comments_post_idx on public.post_comments (post_id, created_at);
create index if not exists post_comments_author_idx on public.post_comments (author_id, created_at desc);
alter table public.post_comments enable row level security;
revoke all on public.post_comments from public, anon, authenticated;

create table if not exists public.post_comment_reports (
    comment_id uuid not null references public.post_comments (id) on delete cascade,
    reporter_id uuid not null references public.profiles (id) on delete cascade,
    reason text not null check (reason in ('mockery', 'hateful', 'sexual', 'scam', 'other')),
    details text check (char_length(details) <= 500),
    created_at timestamptz not null default now(),
    primary key (comment_id, reporter_id)
);
alter table public.post_comment_reports enable row level security;
revoke all on public.post_comment_reports from public, anon, authenticated;

-- Les commentaires visibles d'une publication, du plus ancien au plus récent (une conversation).
create or replace function public.post_comments_of(p_post uuid)
returns table (id uuid, author_id uuid, first_name text, avatar_path text, is_verified boolean,
               body text, created_at timestamptz, mine boolean, can_delete boolean)
language sql stable security definer set search_path = '' as $$
    select m.id, m.author_id, a.first_name, a.avatar_path, a.is_verified, m.body, m.created_at,
           m.author_id = auth.uid(),
           m.author_id = auth.uid() or p.author_id = auth.uid()
    from public.post_comments m
    join public.posts p on p.id = m.post_id
    join public.profiles a on a.id = m.author_id
    where m.post_id = p_post
      and public.can_see_post(p)
      and (not m.hidden or m.author_id = auth.uid())
      and not public.is_banned(m.author_id)
      and not public.is_blocked_between(m.author_id, auth.uid())
    order by m.created_at, m.id
    limit 200;
$$;
revoke execute on function public.post_comments_of(uuid) from public, anon;
grant execute on function public.post_comments_of(uuid) to authenticated;

-- Écrire un commentaire ; renvoie son identifiant.
create or replace function public.comment_post(p_post uuid, p_body text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    p public.posts;
    new_id uuid;
begin
    select * into p from public.posts where id = p_post;
    if p.id is null or not public.can_see_post(p) then
        raise exception 'post not found';
    end if;
    if public.is_banned(auth.uid()) then
        raise exception 'post not found';
    end if;
    if btrim(coalesce(p_body, '')) = '' then
        raise exception 'empty comment';
    end if;
    if char_length(btrim(p_body)) > 1000 then
        raise exception 'comment too long';
    end if;
    if (select count(*) from public.post_comments m
        where m.author_id = auth.uid() and m.created_at > now() - interval '1 day') >= 100 then
        raise exception 'too many comments';
    end if;
    insert into public.post_comments (post_id, author_id, body)
    values (p_post, auth.uid(), btrim(p_body))
    returning id into new_id;
    return new_id;
end;
$$;
revoke execute on function public.comment_post(uuid, text) from public, anon;
grant execute on function public.comment_post(uuid, text) to authenticated;

-- Supprimer un commentaire : le sien, ou n'importe lequel sous sa propre publication.
create or replace function public.delete_post_comment(p_comment uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    delete from public.post_comments m
    using public.posts p
    where m.id = p_comment
      and p.id = m.post_id
      and (m.author_id = auth.uid() or p.author_id = auth.uid());
    if not found then
        raise exception 'comment not found';
    end if;
end;
$$;
revoke execute on function public.delete_post_comment(uuid) from public, anon;
grant execute on function public.delete_post_comment(uuid) to authenticated;

-- Signaler un commentaire, et bloquer son auteur si on le demande.
-- Trois signalements distincts le masquent en attendant la modération.
create or replace function public.report_post_comment(
    p_comment uuid, p_reason text, p_details text default null, p_block boolean default false
)
returns void language plpgsql security definer set search_path = '' as $$
declare
    m public.post_comments;
    p public.posts;
begin
    select * into m from public.post_comments where id = p_comment;
    select * into p from public.posts where id = m.post_id;
    if m.id is null or not public.can_see_post(p) or m.author_id = auth.uid() then
        raise exception 'comment not found';
    end if;
    if (select count(*) from public.post_comment_reports r
        where r.reporter_id = auth.uid() and r.created_at > now() - interval '1 day') >= 20 then
        raise exception 'too many reports';
    end if;
    insert into public.post_comment_reports (comment_id, reporter_id, reason, details)
    values (p_comment, auth.uid(), p_reason, nullif(btrim(coalesce(p_details, '')), ''))
    on conflict (comment_id, reporter_id) do nothing;
    if (select count(*) from public.post_comment_reports r where r.comment_id = p_comment) >= 3 then
        update public.post_comments set hidden = true where id = p_comment;
    end if;
    if coalesce(p_block, false) then
        insert into public.blocks (blocker_id, blocked_id) values (auth.uid(), m.author_id) on conflict do nothing;
    end if;
end;
$$;
revoke execute on function public.report_post_comment(uuid, text, text, boolean) from public, anon;
grant execute on function public.report_post_comment(uuid, text, text, boolean) to authenticated;

-- Le Fil compte aussi les commentaires visibles (nouvelle colonne : on recrée la fonction).
drop function if exists public.feed(text, uuid, timestamptz, int);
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
    mine boolean,
    comments int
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
                'corrected', c.corrected,
                'note', c.note)
            from public.post_corrections c
            join public.profiles ca on ca.id = c.author_id
            where c.post_id = p.id
              and not public.is_blocked_between(c.author_id, (select uid from me))
            order by c.created_at desc limit 1),
           p.author_id = (select uid from me),
           (select count(*)::int from public.post_comments m
            where m.post_id = p.id
              and not m.hidden
              and not public.is_banned(m.author_id)
              and not public.is_blocked_between(m.author_id, (select uid from me)))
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
