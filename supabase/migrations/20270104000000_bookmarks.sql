-- Les signets : garder une publication ou une note pour la retrouver dans le Carnet.
-- Pour moi seulement : l'auteur ne le sait pas. Le fichier peut être relancé sans erreur.

---------------------------------------------------------------------------
-- 1. Les tables, fermées : l'app passe par les fonctions
---------------------------------------------------------------------------
create table if not exists public.saved_posts (
    user_id uuid not null references public.profiles (id) on delete cascade,
    post_id uuid not null references public.posts (id) on delete cascade,
    saved_at timestamptz not null default now(),
    primary key (user_id, post_id)
);
create index if not exists saved_posts_post_idx on public.saved_posts (post_id);
alter table public.saved_posts enable row level security;
revoke all on public.saved_posts from public, anon, authenticated;

create table if not exists public.saved_notes (
    user_id uuid not null references public.profiles (id) on delete cascade,
    note_id uuid not null references public.notes (id) on delete cascade,
    saved_at timestamptz not null default now(),
    primary key (user_id, note_id)
);
create index if not exists saved_notes_note_idx on public.saved_notes (note_id);
alter table public.saved_notes enable row level security;
revoke all on public.saved_notes from public, anon, authenticated;

---------------------------------------------------------------------------
-- 2. Garder, ne plus garder
---------------------------------------------------------------------------
create or replace function public.save_post(p_post uuid, p_saved boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare p public.posts;
begin
    if auth.uid() is null then raise exception 'not signed in'; end if;
    if not coalesce(p_saved, false) then
        delete from public.saved_posts s where s.user_id = auth.uid() and s.post_id = p_post;
        return;
    end if;
    select * into p from public.posts x where x.id = p_post;
    if p.id is null or not public.can_see_post(p) then
        raise exception 'post not found';
    end if;
    if (select count(*) from public.saved_posts s where s.user_id = auth.uid() and s.post_id <> p_post) >= 200 then
        raise exception 'too many saved';
    end if;
    insert into public.saved_posts (user_id, post_id) values (auth.uid(), p_post) on conflict do nothing;
end;
$$;
revoke execute on function public.save_post(uuid, boolean) from public, anon;
grant execute on function public.save_post(uuid, boolean) to authenticated;

create or replace function public.save_note(p_note uuid, p_saved boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then raise exception 'not signed in'; end if;
    if not coalesce(p_saved, false) then
        delete from public.saved_notes s where s.user_id = auth.uid() and s.note_id = p_note;
        return;
    end if;
    if not exists (select 1 from public.notes n where n.id = p_note and n.published) then
        raise exception 'note not found';
    end if;
    if (select count(*) from public.saved_notes s where s.user_id = auth.uid() and s.note_id <> p_note) >= 200 then
        raise exception 'too many saved';
    end if;
    insert into public.saved_notes (user_id, note_id) values (auth.uid(), p_note) on conflict do nothing;
end;
$$;
revoke execute on function public.save_note(uuid, boolean) from public, anon;
grant execute on function public.save_note(uuid, boolean) to authenticated;

---------------------------------------------------------------------------
-- 3. Les retrouver
---------------------------------------------------------------------------
-- Les notes gardées, avec les mêmes colonnes que notes_for_me, même si mes langues ont changé depuis.
create or replace function public.my_saved_notes()
returns table (id uuid, slug text, language text, topic text, level text, title text, summary text,
               read_minutes int, author text, reviewers int, contributors int, likes int, read boolean, updated_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select n.id, n.slug, n.language, n.topic, n.level::text, n.title,
           (select b ->> 'text' from jsonb_array_elements(n.blocks) b where b ->> 'type' = 'p' limit 1),
           n.read_minutes, coalesce(a.first_name, n.author_label), n.reviewers,
           (select count(distinct p.author_id)::int from public.note_proposals p where p.note_id = n.id and p.status = 'accepted'),
           (select count(*)::int from public.note_likes k where k.note_id = n.id),
           exists (select 1 from public.note_reads r where r.note_id = n.id and r.user_id = auth.uid()),
           n.updated_at
    from public.saved_notes s
    join public.notes n on n.id = s.note_id
    left join public.profiles a on a.id = n.author_id
    where s.user_id = auth.uid() and n.published
    order by s.saved_at desc
    limit 200;
$$;
revoke execute on function public.my_saved_notes() from public, anon;
grant execute on function public.my_saved_notes() to authenticated;

-- Les publications gardées : l'onglet « saved » du Fil, avec les mêmes règles de visibilité que les autres
-- (une publication masquée, supprimée ou d'une personne bloquée n'y est plus). Le reste ne change pas.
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
          when 'saved' then exists (select 1 from public.saved_posts s where s.post_id = p.id and s.user_id = me.uid)
          else false
      end
    -- Les signets : le dernier gardé d'abord, et tous d'un coup (200 au plus).
    order by case when p_tab = 'saved' then
                 (select s.saved_at from public.saved_posts s where s.post_id = p.id and s.user_id = me.uid)
             end desc nulls last,
             p.created_at desc
    limit least(greatest(coalesce(p_limit, 30), 1), case when p_tab = 'saved' then 200 else 50 end);
$$;
revoke execute on function public.feed(text, uuid, timestamptz, int) from public, anon;
grant execute on function public.feed(text, uuid, timestamptz, int) to authenticated;

---------------------------------------------------------------------------
-- 4. « Télécharger mes données » : mes signets en plus
---------------------------------------------------------------------------
create or replace function public.export_my_data()
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    result jsonb;
begin
    if me is null or not exists (select 1 from public.profiles p where p.id = me) then
        raise exception 'not signed in';
    end if;
    if (select count(*) from public.gdpr_requests g
        where g.user_id = me and g.kind = 'export' and g.state = 'done'
          and g.completed_at > now() - interval '1 day') >= 3 then
        raise exception 'too many exports';
    end if;
    select jsonb_build_object(
        'generated_at', now(),
        'email', (select u.email from auth.users u where u.id = me),
        'profile', (select to_jsonb(p) - 'inactivity_warned_at' from public.profiles p where p.id = me),
        'languages', (select coalesce(jsonb_agg(to_jsonb(l) - 'user_id'), '[]')
                      from public.user_languages l where l.user_id = me),
        'availabilities', (select coalesce(jsonb_agg(to_jsonb(a) - 'user_id' - 'id'), '[]')
                           from public.user_availabilities a where a.user_id = me),
        'notification_prefs', (select to_jsonb(n) - 'user_id' from public.notification_prefs n where n.user_id = me),
        'subscription', (select jsonb_build_object('plan', s.plan, 'platform', s.platform, 'status', s.status,
                                                   'expires_at', s.expires_at, 'member_since', s.member_since)
                         from public.subscriptions s where s.user_id = me),
        'messages_sent', (select coalesce(jsonb_agg(jsonb_build_object(
                                     'at', m.created_at, 'conversation', m.conversation_id, 'kind', m.kind,
                                     'text', m.body, 'original_text', m.original_text, 'file', m.media_path,
                                     'edited_at', m.edited_at) order by m.created_at), '[]')
                          from public.messages m where m.sender_id = me),
        'messages_kept', (select coalesce(jsonb_agg(jsonb_build_object(
                                     'at', k.kept_at, 'message', k.message_id) order by k.kept_at), '[]')
                          from public.kept_messages k where k.user_id = me),
        'posts_saved', (select coalesce(jsonb_agg(jsonb_build_object(
                                   'at', s.saved_at, 'post', s.post_id) order by s.saved_at), '[]')
                        from public.saved_posts s where s.user_id = me),
        'notes_saved', (select coalesce(jsonb_agg(jsonb_build_object(
                                   'at', s.saved_at, 'note', s.note_id) order by s.saved_at), '[]')
                        from public.saved_notes s where s.user_id = me),
        'reactions', (select coalesce(jsonb_agg(jsonb_build_object(
                                 'message', m.id, 'reaction', m.reactions ->> me::text)), '[]')
                      from public.messages m
                      join public.conversation_members cm on cm.conversation_id = m.conversation_id and cm.user_id = me
                      where m.reactions ? me::text),
        'posts', (select coalesce(jsonb_agg(to_jsonb(p) - 'author_id' order by p.created_at), '[]')
                  from public.posts p where p.author_id = me),
        'post_comments', (select coalesce(jsonb_agg(to_jsonb(c) - 'author_id' order by c.created_at), '[]')
                          from public.post_comments c where c.author_id = me),
        'post_corrections', (select coalesce(jsonb_agg(to_jsonb(c) - 'author_id' order by c.created_at), '[]')
                             from public.post_corrections c where c.author_id = me),
        'notebook', (select coalesce(jsonb_agg(to_jsonb(n) - 'user_id' order by n.created_at), '[]')
                     from public.notebook_entries n where n.user_id = me),
        'reviews_written', (select coalesce(jsonb_agg(jsonb_build_object(
                                       'at', r.created_at, 'rating', r.rating, 'text', r.body)), '[]')
                            from public.partner_reviews r where r.reviewer_id = me),
        'calls', (select coalesce(jsonb_agg(jsonb_build_object(
                             'at', c.created_at, 'status', c.status, 'answered_at', c.answered_at,
                             'ended_at', c.ended_at, 'feeling', f.feeling) order by c.created_at), '[]')
                  from public.calls c
                  left join public.call_feedback f on f.call_id = c.id and f.user_id = me
                  where me in (c.caller_id, c.callee_id)),
        'reports_made', (select coalesce(jsonb_agg(jsonb_build_object(
                                    'at', r.created_at, 'reason', r.reason, 'details', r.details)), '[]')
                         from public.reports r where r.reporter_id = me),
        'sanctions', (select coalesce(jsonb_agg(jsonb_build_object(
                                 'at', s.created_at, 'kind', s.kind, 'explanation', s.explanation)), '[]')
                      from public.sanctions s where s.user_id = me),
        'blocked_people', (select count(*) from public.blocks b where b.blocker_id = me),
        'profiles_visited', (select coalesce(jsonb_agg(jsonb_build_object(
                                        'at', v.visited_at, 'profile', v.viewed_id) order by v.visited_at), '[]')
                             from public.profile_visits v where v.viewer_id = me)
    ) into result;
    insert into public.gdpr_requests (user_id, member_label, kind, state, steps, completed_at)
    select me, p.first_name, 'export', 'done',
           '[{"title": "Export fait par la personne", "detail": "depuis l''app", "done": true}]'::jsonb, now()
    from public.profiles p where p.id = me;
    return result;
end;
$$;
revoke execute on function public.export_my_data() from public, anon;
grant execute on function public.export_my_data() to authenticated;
