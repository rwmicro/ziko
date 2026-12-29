-- Menu d'un message : plus de réactions, et signaler un message précis.
-- Le fichier peut être relancé sans erreur.

---------------------------------------------------------------------------
-- 1. Les réactions acceptées
---------------------------------------------------------------------------
-- La même liste que l'app (MessageReactions et MoreReactions) : un test de l'app compare les deux.
create or replace function public.is_message_reaction(p_emoji text)
returns boolean language sql immutable set search_path = '' as $$
    select p_emoji = any (array[
        '👍', '❤️', '😂', '😮', '😢', '👏', '🙏',
        '😍', '🥰', '😘', '😊', '😁', '😅',
        '🤣', '😉', '😎', '🤩', '🥳', '😋',
        '🤔', '🙄', '😴', '😭', '😡', '🤯',
        '😱', '🤗', '🤭', '😇', '🥺', '🤝',
        '👌', '💪', '🙌', '👋', '🤞', '👀',
        '🔥', '🎉', '✨', '💯', '💡', '✅'
    ]);
$$;
revoke execute on function public.is_message_reaction(text) from public, anon, authenticated;

create or replace function public.react_to_message(p_message uuid, p_emoji text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    m public.messages;
begin
    if p_emoji is not null and not public.is_message_reaction(p_emoji) then
        raise exception 'invalid reaction';
    end if;
    update public.messages x
       set reactions = case when p_emoji is null then x.reactions - auth.uid()::text
                            else x.reactions || jsonb_build_object(auth.uid()::text, p_emoji) end
     where x.id = p_message and x.deleted_at is null
       and public.can_post_in(x.conversation_id)
       and exists (select 1 from public.conversations c where c.id = x.conversation_id and c.status = 'accepted')
    returning * into m;
    if m.id is null then raise exception 'reaction not allowed'; end if;

    -- Une seule notification par message et par personne : changer d'avis ne sonne pas deux fois.
    if p_emoji is not null and m.sender_id is not null and m.sender_id <> auth.uid() then
        insert into public.push_outbox (user_id, kind, dedupe_key, payload, quiet)
        select a.id, 'reaction', 'reaction:' || m.id || ':' || auth.uid(),
               jsonb_build_object('conversation_id', m.conversation_id, 'message_id', m.id, 'sender_id', auth.uid(),
                   'sender_name', coalesce(me.first_name, 'Quelqu''un'), 'emoji', p_emoji,
                   'preview', left(public.push_preview(m.kind, m.body), 120)),
               public.is_quiet_for(a.time_zone)
        from public.profiles a
        left join public.profiles me on me.id = auth.uid()
        left join public.notification_prefs np on np.user_id = a.id
        where a.id = m.sender_id and coalesce(np.reactions, true)
        on conflict (dedupe_key) do nothing;
    end if;
end;
$$;

---------------------------------------------------------------------------
-- 2. Signaler un message précis
---------------------------------------------------------------------------
alter table public.reports add column if not exists message_id uuid references public.messages (id) on delete set null;

-- p_message est facultatif : les versions déjà installées continuent de signaler la personne.
drop function if exists public.report_user(uuid, text, text, uuid);
create or replace function public.report_user(
    target uuid, reason text, details text default null, conv uuid default null, p_message uuid default null)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or target is null or target = auth.uid() then
        raise exception 'invalid report';
    end if;
    -- Une conversation citée doit être la nôtre, avec cette personne.
    if conv is not null and not exists (
        select 1 from public.conversation_members me
        join public.conversation_members other on other.conversation_id = me.conversation_id
        where me.conversation_id = conv and me.user_id = auth.uid() and other.user_id = target
    ) then
        raise exception 'invalid report';
    end if;
    -- Un message cité doit venir de cette personne, dans cette conversation.
    if p_message is not null and not exists (
        select 1 from public.messages m
        where m.id = p_message and m.conversation_id = conv and m.sender_id = target
    ) then
        raise exception 'invalid report';
    end if;
    if (select count(*) from public.reports r
        where r.reporter_id = auth.uid() and r.created_at > now() - interval '1 day') >= public.app_limit('reports', 20) then
        raise exception 'too many reports';
    end if;
    insert into public.reports (reporter_id, reported_id, conversation_id, message_id, reason, details)
    values (auth.uid(), target, conv, p_message, reason, nullif(btrim(details), ''));
end;
$$;
revoke execute on function public.report_user(uuid, text, text, uuid, uuid) from public, anon;
grant execute on function public.report_user(uuid, text, text, uuid, uuid) to authenticated;

-- L'équipe reçoit 8 messages : les derniers, ou ceux autour du message signalé s'il y en a un. Dans ce
-- cas lui seul est marqué « reported », même si c'est une photo ou un vocal (le fichier n'est pas joint).
create or replace function public.snapshot_reported_messages()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
    aimed timestamptz;
begin
    if new.conversation_id is null then return new; end if;
    select x.created_at into aimed from public.messages x where x.id = new.message_id;
    new.shared_messages := coalesce((
        select jsonb_agg(jsonb_strip_nulls(jsonb_build_object(
                   'author', coalesce(p.first_name, 'compte supprimé'),
                   'at', m.created_at,
                   'text', case when m.deleted_at is not null then ''
                                when m.id = new.message_id and m.kind = 'photo' then '[photo]'
                                when m.id = new.message_id and m.kind = 'voice' then '[message vocal]'
                                else coalesce(m.body, '') end,
                   'deleted', case when m.deleted_at is not null then true end,
                   'before_edit', (select jsonb_agg(e.body order by e.replaced_at)
                                   from public.message_edits e where e.message_id = m.id),
                   'reported', case when new.message_id is null then coalesce(m.sender_id = new.reported_id, false)
                                    else m.id = new.message_id end)) order by m.created_at)
        from (
            select * from public.messages x where x.id = new.message_id
            union all
            (select * from public.messages x
              where x.conversation_id = new.conversation_id and x.id is distinct from new.message_id
                and (x.body is not null or x.deleted_at is not null)
                and (aimed is null or x.created_at <= aimed)
              order by x.created_at desc limit case when aimed is null then 8 else 5 end)
            union all
            (select * from public.messages x
              where aimed is not null and x.conversation_id = new.conversation_id
                and (x.body is not null or x.deleted_at is not null) and x.created_at > aimed
              order by x.created_at limit 2)
        ) m
        left join public.profiles p on p.id = m.sender_id), '[]');
    return new;
end;
$$;
