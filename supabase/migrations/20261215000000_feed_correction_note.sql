-- Le Fil montre la note du correcteur sous la dernière correction d'un post.
-- Même fonction qu'en 20261210000000_feed.sql, avec 'note' dans last_correction.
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
                'corrected', c.corrected,
                'note', c.note)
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
