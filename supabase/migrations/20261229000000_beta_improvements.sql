-- Améliorations de la bêta : modifier un message, chercher dans ses messages, rapports de plantage
-- anonymes, ressenti après un appel, suggestions qui tiennent compte des réponses, export des données.

---------------------------------------------------------------------------
-- 1. Modifier un message envoyé
---------------------------------------------------------------------------
alter table public.messages add column if not exists edited_at timestamptz;

-- Les versions remplacées : jamais lisibles par les membres, gardées 90 jours pour qu'un message
-- modifié après coup ne fasse pas disparaître la preuve d'un signalement.
create table if not exists public.message_edits (
    id bigint generated always as identity primary key,
    message_id uuid not null references public.messages (id) on delete cascade,
    body text not null,
    replaced_at timestamptz not null default now()
);
create index if not exists message_edits_message_idx on public.message_edits (message_id, replaced_at);
alter table public.message_edits enable row level security;
revoke all on public.message_edits from public, anon, authenticated;

-- Seulement mon texte, dans l'heure (réglable : limits.edit_minutes), cinq fois au plus.
create or replace function public.edit_message(p_message uuid, p_body text)
returns timestamptz language plpgsql security definer set search_path = '' as $$
declare
    m public.messages;
    clean text := btrim(coalesce(p_body, ''));
    at timestamptz := now();
begin
    if char_length(clean) not between 1 and 4000 then
        raise exception 'invalid message';
    end if;
    select * into m from public.messages x
    where x.id = p_message and x.sender_id = auth.uid() and x.kind = 'text' for update;
    if m.id is null or not public.can_post_in(m.conversation_id) then
        raise exception 'edit not allowed';
    end if;
    if m.created_at < now() - make_interval(mins => public.app_limit('edit_minutes', 60)) then
        raise exception 'edit too late';
    end if;
    if m.body = clean then
        return m.edited_at;
    end if;
    if (select count(*) from public.message_edits e where e.message_id = m.id) >= 5 then
        raise exception 'too many edits';
    end if;
    insert into public.message_edits (message_id, body) values (m.id, m.body);
    -- Le texte d'origine d'une traduction ne correspond plus à ce qui est affiché.
    update public.messages set body = clean, original_text = null, edited_at = at where id = m.id;
    return at;
end;
$$;
revoke execute on function public.edit_message(uuid, text) from public, anon;
grant execute on function public.edit_message(uuid, text) to authenticated;

-- Un signalement partage aussi les versions remplacées des 8 derniers messages.
create or replace function public.snapshot_reported_messages()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if new.conversation_id is not null then
        new.shared_messages := coalesce((
            select jsonb_agg(jsonb_strip_nulls(jsonb_build_object(
                       'author', coalesce(p.first_name, 'compte supprimé'),
                       'at', m.created_at,
                       'text', m.body,
                       'before_edit', (select jsonb_agg(e.body order by e.replaced_at)
                                       from public.message_edits e where e.message_id = m.id),
                       'reported', coalesce(m.sender_id = new.reported_id, false))) order by m.created_at)
            from (select * from public.messages x
                  where x.conversation_id = new.conversation_id and x.body is not null
                  order by x.created_at desc limit 8) m
            left join public.profiles p on p.id = m.sender_id), '[]');
    end if;
    return new;
end;
$$;
revoke execute on function public.snapshot_reported_messages() from public, anon, authenticated;

---------------------------------------------------------------------------
-- 2. Chercher dans mes messages
---------------------------------------------------------------------------
-- Sans majuscules ni accents : « repas » et « Répas » se trouvent pareil.
create or replace function public.search_fold(t text)
returns text language sql immutable set search_path = '' as $$
    select translate(lower(t), 'àâäáãåçéèêëíìîïñóòôöõúùûüýÿ', 'aaaaaaceeeeiiiinooooouuuuyy');
$$;
revoke execute on function public.search_fold(text) from public, anon, authenticated;

create or replace function public.search_messages(p_query text, p_max int default 40)
returns table (id uuid, conversation_id uuid, sender_id uuid, body text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select m.id, m.conversation_id, m.sender_id, m.body, m.created_at
    from public.conversation_members mine
    join public.messages m on m.conversation_id = mine.conversation_id
    where mine.user_id = auth.uid()
      and m.kind = 'text'
      and char_length(btrim(p_query)) between 2 and 100
      and position(public.search_fold(btrim(p_query)) in public.search_fold(m.body)) > 0
    order by m.created_at desc
    limit least(greatest(coalesce(p_max, 40), 1), 100);
$$;
revoke execute on function public.search_messages(text, int) from public, anon;
grant execute on function public.search_messages(text, int) to authenticated;

---------------------------------------------------------------------------
-- 3. Rapports de plantage anonymes
---------------------------------------------------------------------------
-- Rien ne relie un rapport à une personne : ni identifiant, ni heure, seulement le jour. Les
-- rapports identiques d'un même jour sont comptés sur une seule ligne.
create table if not exists public.crash_reports (
    day date not null default current_date,
    platform text not null check (platform in ('ios', 'android')),
    app_version text not null check (char_length(app_version) between 1 and 40),
    os_version text not null check (char_length(os_version) between 1 and 60),
    -- Type de l'erreur et lignes de code ; l'app retire le message, qui peut contenir un texte privé.
    stack text not null check (char_length(stack) between 1 and 6000),
    fingerprint text generated always as (md5(stack)) stored,
    hits int not null default 1,
    primary key (day, platform, app_version, os_version, fingerprint)
);
alter table public.crash_reports enable row level security;
revoke all on public.crash_reports from public, anon, authenticated;
grant select on public.crash_reports to authenticated;
drop policy if exists "team reads crashes" on public.crash_reports;
create policy "team reads crashes"
    on public.crash_reports for select to authenticated using (public.admin_can_read());

-- Le compteur qui borne les envois est à part et ne dit pas de quel plantage il s'agit.
create table if not exists public.crash_report_quota (
    user_id uuid not null references public.profiles (id) on delete cascade,
    day date not null default current_date,
    sent int not null default 0,
    primary key (user_id, day)
);
alter table public.crash_report_quota enable row level security;
revoke all on public.crash_report_quota from public, anon, authenticated;

create or replace function public.report_crash(p_platform text, p_app_version text, p_os_version text, p_stack text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    n int;
begin
    if auth.uid() is null then raise exception 'not signed in'; end if;
    insert into public.crash_report_quota as q (user_id, sent) values (auth.uid(), 1)
    on conflict (user_id, day) do update set sent = q.sent + 1
    returning q.sent into n;
    if n > 10 then raise exception 'too many crash reports'; end if;
    insert into public.crash_reports as r (platform, app_version, os_version, stack)
    values (p_platform, btrim(p_app_version), btrim(p_os_version), left(p_stack, 6000))
    on conflict (day, platform, app_version, os_version, fingerprint) do update set hits = r.hits + 1;
end;
$$;
revoke execute on function public.report_crash(text, text, text, text) from public, anon;
grant execute on function public.report_crash(text, text, text, text) to authenticated;

---------------------------------------------------------------------------
-- 4. « Comment s'est passé l'appel ? »
---------------------------------------------------------------------------
-- Pour l'équipe seulement : l'autre ne le voit jamais. Part avec l'appel, au bout de 30 jours.
create table if not exists public.call_feedback (
    call_id uuid not null references public.calls (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    feeling text not null check (feeling in ('good', 'ok', 'bad')),
    created_at timestamptz not null default now(),
    primary key (call_id, user_id)
);
alter table public.call_feedback enable row level security;
revoke all on public.call_feedback from public, anon, authenticated;

create or replace function public.rate_call(p_call uuid, p_feeling text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if p_feeling is null or p_feeling not in ('good', 'ok', 'bad') then
        raise exception 'invalid feeling';
    end if;
    if not exists (select 1 from public.calls c
                   where c.id = p_call and c.answered_at is not null
                     and auth.uid() in (c.caller_id, c.callee_id)) then
        raise exception 'call not found';
    end if;
    insert into public.call_feedback (call_id, user_id, feeling) values (p_call, auth.uid(), p_feeling)
    on conflict (call_id, user_id) do update set feeling = excluded.feeling;
end;
$$;
revoke execute on function public.rate_call(uuid, text) from public, anon;
grant execute on function public.rate_call(uuid, text) to authenticated;

-- Pour l'équipe : des totaux par jour, jamais qui a répondu quoi.
create or replace function public.admin_call_feedback()
returns table (day date, good bigint, ok bigint, bad bigint)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
        select f.created_at::date, count(*) filter (where f.feeling = 'good'),
               count(*) filter (where f.feeling = 'ok'), count(*) filter (where f.feeling = 'bad')
        from public.call_feedback f group by 1 order by 1 desc;
end;
$$;
revoke execute on function public.admin_call_feedback() from public, anon;
grant execute on function public.admin_call_feedback() to authenticated;

---------------------------------------------------------------------------
-- 5. Suggestions : les personnes qui répondent passent devant
---------------------------------------------------------------------------
-- 2 : répond presque toujours ; 1 : on ne sait pas encore ; 0 : laisse souvent sans réponse.
-- Refuser compte comme répondre. Il faut trois demandes d'au moins deux jours pour quitter 1.
-- Ce niveau n'est jamais rendu à l'app.
create or replace function public.reply_level(p_user uuid)
returns int language sql stable security definer set search_path = '' as $$
    select case when count(*) < 3 then 1
                when avg((c.status <> 'requested')::int) >= 0.7 then 2
                when avg((c.status <> 'requested')::int) < 0.3 then 0
                else 1 end
    from public.conversation_members cm
    join public.conversations c on c.id = cm.conversation_id
    where cm.user_id = p_user and c.requested_by <> p_user
      and c.created_at between now() - interval '90 days' and now() - interval '2 days';
$$;
revoke execute on function public.reply_level(uuid) from public, anon, authenticated;

create or replace function public.partner_suggestions(max_results int default 50)
returns table (
    id uuid,
    first_name text,
    age int,
    city text,
    country_code char(2),
    time_zone text,
    is_verified boolean,
    last_seen_at timestamptz,
    native_language text,
    learning_language text,
    learning_level public.cefr_level,
    correction_preference public.correction_preference,
    interests text[],
    common_interests text[]
)
language sql stable security definer set search_path = '' as $$
    with candidates as (
        select distinct on (p.id)
            p.id,
            p.first_name,
            extract(year from age(p.birth_date))::int as age,
            case when p.show_city then p.city end as city,
            p.country_code,
            p.time_zone,
            p.is_verified,
            p.last_seen_at,
            their_native.language_code as native_language,
            their_learning.language_code as learning_language,
            their_learning.level as learning_level,
            p.correction_preference,
            p.interests,
            array(
                select unnest(p.interests)
                intersect
                select unnest(me.interests)
            ) as common_interests,
            coalesce(
                (public.travel_active(p.travel_arrives) and me.city is not null
                 and lower(btrim(p.travel_city)) = lower(btrim(me.city)) and public.is_plus(p.id))
                or
                (public.travel_active(me.travel_arrives) and p.show_city and p.city is not null
                 and lower(btrim(me.travel_city)) = lower(btrim(p.city)) and public.is_plus(me.id)),
                false
            ) as travel_match
        from public.profiles me
        join public.profiles p on p.id <> me.id
        join public.user_languages their_native
          on their_native.user_id = p.id and their_native.is_native
         and their_native.language_code in (
             select l.language_code from public.user_languages l
             where l.user_id = me.id and not l.is_native
         )
        join public.user_languages their_learning
          on their_learning.user_id = p.id and not their_learning.is_native
         and their_learning.language_code in (
             select l.language_code from public.user_languages l
             where l.user_id = me.id and l.is_native
         )
        where me.id = auth.uid()
          and not exists (
              select 1 from public.blocks b
              where (b.blocker_id = me.id and b.blocked_id = p.id)
                 or (b.blocker_id = p.id and b.blocked_id = me.id)
          )
          and not exists (
              select 1
              from public.conversation_members mine
              join public.conversation_members theirs on theirs.conversation_id = mine.conversation_id
              where mine.user_id = me.id and theirs.user_id = p.id
          )
        order by p.id, their_learning.level
    )
    select c.id, c.first_name, c.age, c.city, c.country_code, c.time_zone, c.is_verified, c.last_seen_at,
           c.native_language, c.learning_language, c.learning_level, c.correction_preference,
           c.interests, c.common_interests
    from candidates c
    order by c.travel_match desc, public.reply_level(c.id) desc,
             cardinality(c.common_interests) desc, c.last_seen_at desc
    limit least(greatest(coalesce(max_results, 50), 1), 100);
$$;

---------------------------------------------------------------------------
-- 6. Exporter mes données depuis l'app
---------------------------------------------------------------------------
-- Ce que j'ai écrit et réglé, jamais ce que les autres m'ont écrit. Trois exports par jour ; chacun
-- laisse une demande close dans gdpr_requests, comme preuve de la réponse.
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

---------------------------------------------------------------------------
-- 7. Ménage : 90 jours pour les versions remplacées et les plantages
---------------------------------------------------------------------------
create or replace function public.purge_beta_data()
returns void language sql security definer set search_path = '' as $$
    delete from public.message_edits where replaced_at < now() - interval '90 days';
    delete from public.crash_reports where day < current_date - 90;
    delete from public.crash_report_quota where day < current_date - 1;
$$;
revoke execute on function public.purge_beta_data() from public, anon, authenticated;

do $$
begin
    perform cron.schedule('ziko-beta-cleanup', '7 4 * * *', 'select public.purge_beta_data()');
exception when others then
    raise notice 'pg_cron indisponible (base locale ?) : %', sqlerrm;
end;
$$;
