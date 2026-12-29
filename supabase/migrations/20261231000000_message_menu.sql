-- Menu d'un message : réagir, supprimer, garder pour plus tard. Répondre utilise reply_to_id, déjà là.
-- Le fichier peut être relancé sans erreur.

alter table public.messages add column if not exists deleted_at timestamptz;
-- { "<personne>" : "<émoji>" }, une réaction par personne. Dans la ligne du message : les deux la
-- reçoivent par le même canal temps réel que les messages.
alter table public.messages add column if not exists reactions jsonb not null default '{}';

---------------------------------------------------------------------------
-- 1. Réagir
---------------------------------------------------------------------------
-- p_emoji null retire ma réaction. La liste est celle de l'app (MessageReactions).
create or replace function public.react_to_message(p_message uuid, p_emoji text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if p_emoji is not null and p_emoji not in ('❤️', '😂', '😮', '😢', '👏', '🙏') then
        raise exception 'invalid reaction';
    end if;
    update public.messages m
       set reactions = case when p_emoji is null then m.reactions - auth.uid()::text
                            else m.reactions || jsonb_build_object(auth.uid()::text, p_emoji) end
     where m.id = p_message and m.deleted_at is null
       and public.can_post_in(m.conversation_id)
       and exists (select 1 from public.conversations c where c.id = m.conversation_id and c.status = 'accepted');
    if not found then raise exception 'reaction not allowed'; end if;
end;
$$;
revoke execute on function public.react_to_message(uuid, text) from public, anon;
grant execute on function public.react_to_message(uuid, text) to authenticated;

---------------------------------------------------------------------------
-- 2. Supprimer pour les deux
---------------------------------------------------------------------------
-- Comme pour une modification, l'ancien texte est gardé 90 jours hors de portée des membres : supprimer
-- ne doit pas effacer la preuve d'un signalement.
alter table public.message_edits add column if not exists media_path text;

-- Renvoie le fichier que l'app doit effacer du stockage, s'il y en a un. Une proposition d'appel ne se
-- supprime pas : l'autre a pu l'accepter.
create or replace function public.delete_message(p_message uuid)
returns text language plpgsql security definer set search_path = '' as $$
declare
    m public.messages;
begin
    select * into m from public.messages x
    where x.id = p_message and x.sender_id = auth.uid() and x.kind <> 'call_proposal' for update;
    if m.id is null
       or not public.is_conversation_member(m.conversation_id)
       or not exists (select 1 from public.conversations c where c.id = m.conversation_id and c.status = 'accepted') then
        raise exception 'delete not allowed';
    end if;
    if m.deleted_at is null then
        insert into public.message_edits (message_id, body, media_path) values (m.id, coalesce(m.body, ''), m.media_path);
        update public.messages
           set kind = 'text', body = '', media_path = null, original_text = null, reply_to_id = null,
               reactions = '{}', deleted_at = now()
         where id = m.id;
        delete from public.kept_messages k where k.message_id = m.id;
        return m.media_path;
    end if;
    -- Rejoué après une coupure : le fichier est peut-être encore là.
    return (select e.media_path from public.message_edits e
            where e.message_id = m.id and e.media_path is not null limit 1);
end;
$$;

-- Seul l'auteur efface le fichier d'un message supprimé, sauf si un signalement contre lui est ouvert.
create or replace function public.can_remove_media(object_name text)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.message_edits e
        join public.messages m on m.id = e.message_id
        where e.media_path = object_name and m.sender_id = auth.uid() and m.deleted_at is not null
          and not exists (select 1 from public.reports r
                          where r.conversation_id = m.conversation_id and r.reported_id = auth.uid()
                            and r.status = 'open'));
$$;
revoke execute on function public.can_remove_media(text) from public, anon;
grant execute on function public.can_remove_media(text) to authenticated;

drop policy if exists "authors remove deleted chat media" on storage.objects;
create policy "authors remove deleted chat media"
    on storage.objects for delete to authenticated
    using (bucket_id = 'chat-media' and public.can_remove_media(name));

-- Un message supprimé ne se modifie plus.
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
    where x.id = p_message and x.sender_id = auth.uid() and x.kind = 'text' and x.deleted_at is null for update;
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

---------------------------------------------------------------------------
-- 3. Garder un message : pour moi seulement, l'autre ne le sait pas
---------------------------------------------------------------------------
create table if not exists public.kept_messages (
    user_id uuid not null references public.profiles (id) on delete cascade,
    message_id uuid not null references public.messages (id) on delete cascade,
    kept_at timestamptz not null default now(),
    primary key (user_id, message_id)
);
create index if not exists kept_messages_message_idx on public.kept_messages (message_id);
alter table public.kept_messages enable row level security;
revoke all on public.kept_messages from public, anon, authenticated;

create or replace function public.keep_message(p_message uuid, p_keep boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if not p_keep then
        delete from public.kept_messages k where k.user_id = auth.uid() and k.message_id = p_message;
        return;
    end if;
    if not exists (select 1 from public.messages m
                   where m.id = p_message and m.deleted_at is null
                     and public.is_conversation_member(m.conversation_id)) then
        raise exception 'keep not allowed';
    end if;
    insert into public.kept_messages (user_id, message_id) values (auth.uid(), p_message)
    on conflict do nothing;
end;
$$;
revoke execute on function public.keep_message(uuid, boolean) from public, anon;
grant execute on function public.keep_message(uuid, boolean) to authenticated;

create or replace function public.my_kept_messages()
returns table (id uuid, conversation_id uuid, sender_id uuid, kind public.message_kind, body text,
               media_path text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select m.id, m.conversation_id, m.sender_id, m.kind, m.body, m.media_path, m.created_at
    from public.kept_messages k
    join public.messages m on m.id = k.message_id
    join public.conversation_members me on me.conversation_id = m.conversation_id and me.user_id = k.user_id
    where k.user_id = auth.uid() and m.deleted_at is null
    order by k.kept_at desc
    limit 500;
$$;
revoke execute on function public.my_kept_messages() from public, anon;
grant execute on function public.my_kept_messages() to authenticated;

revoke execute on function public.delete_message(uuid) from public, anon;
grant execute on function public.delete_message(uuid) to authenticated;

---------------------------------------------------------------------------
-- 4. « Télécharger mes données » : mes messages gardés et mes réactions en plus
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
