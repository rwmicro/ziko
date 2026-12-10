-- Défis à deux et résumé d'appel (maquettes 21, 22 et 30).
--
-- Rien de nouveau à stocker : tout se calcule à partir des messages, des appels et du carnet.
-- - Série à deux : la discussion acceptée avec la plus longue série (sinon la plus récente).
-- - Quête de la semaine, à finir ensemble : 20 messages échangés, 5 corrections données,
--   puis un appel vocal de 10 minutes (débloqué après les corrections). Semaine du lundi, en UTC
--   comme la série, pour que les deux voient les mêmes chiffres.
-- - Résumé d'appel : durée, mots notés au carnet pendant l'appel, corrections reçues, série.

-- A écrit aujourd'hui (UTC) dans cette discussion.
create or replace function public.wrote_today(conv uuid, uid uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.messages m
        where m.conversation_id = conv and m.sender_id = uid
          and m.created_at >= date_trunc('day', now() at time zone 'UTC') at time zone 'UTC'
    );
$$;
revoke execute on function public.wrote_today(uuid, uuid) from public, anon, authenticated;

create or replace function public.my_duo()
returns jsonb language sql stable security definer set search_path = '' as $$
    with me as (select auth.uid() as uid),
    week as (select date_trunc('week', now() at time zone 'UTC') at time zone 'UTC' as start),
    convs as (
        select c.id, other.user_id as partner_id, p.first_name, p.avatar_path,
               public.streak_days(c.id) as streak, c.last_message_at
        from public.conversations c
        join public.conversation_members mine on mine.conversation_id = c.id and mine.user_id = (select uid from me)
        join public.conversation_members other on other.conversation_id = c.id and other.user_id <> (select uid from me)
        join public.profiles p on p.id = other.user_id
        where c.status = 'accepted' and not public.is_blocked_between(other.user_id, (select uid from me))
    ),
    main as (select * from convs order by streak desc, last_message_at desc limit 1)
    select case when (select uid from me) is null then null else jsonb_build_object(
        'duo', (select jsonb_build_object(
                    'conversation_id', m.id, 'partner_id', m.partner_id, 'partner', m.first_name,
                    'avatar_path', m.avatar_path, 'streak', m.streak,
                    'me_today', public.wrote_today(m.id, (select uid from me)),
                    'partner_today', public.wrote_today(m.id, m.partner_id),
                    'messages', (select count(*) from public.messages x, week
                                 where x.conversation_id = m.id and x.created_at >= week.start),
                    'corrections', (select count(*) from public.messages x, week
                                    where x.conversation_id = m.id and x.kind = 'correction'
                                      and x.sender_id = (select uid from me) and x.created_at >= week.start),
                    'call_seconds', coalesce((select max(extract(epoch from (coalesce(c.ended_at, now()) - c.answered_at)))::int
                                              from public.calls c, week
                                              where c.conversation_id = m.id and c.answered_at >= week.start), 0),
                    'week_start', (select start from week)
                ) from main m),
        'others', coalesce((select jsonb_agg(jsonb_build_object(
                    'conversation_id', o.id, 'partner_id', o.partner_id, 'partner', o.first_name,
                    'avatar_path', o.avatar_path, 'streak', o.streak,
                    'me_today', public.wrote_today(o.id, (select uid from me)),
                    'partner_today', public.wrote_today(o.id, o.partner_id)
                  ) order by o.streak desc)
                  from convs o where o.streak > 0 and o.id is distinct from (select id from main)), '[]'::jsonb)
    ) end;
$$;
revoke execute on function public.my_duo() from public, anon;
grant execute on function public.my_duo() to authenticated;

-- Le résumé d'un appel auquel j'ai participé.
create or replace function public.call_summary(p_call uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    with c as (
        select x.*, case when x.caller_id = auth.uid() then x.callee_id else x.caller_id end as partner_id
        from public.calls x
        where x.id = p_call and auth.uid() in (x.caller_id, x.callee_id)
    ),
    span as (
        select c.answered_at as from_at, coalesce(c.ended_at, now()) as to_at from c
    )
    select jsonb_build_object(
        'call_id', c.id,
        'conversation_id', c.conversation_id,
        'partner_id', c.partner_id,
        'partner', p.first_name,
        'avatar_path', p.avatar_path,
        'seconds', coalesce(extract(epoch from (span.to_at - span.from_at))::int, 0),
        'words', coalesce((select jsonb_agg(jsonb_build_object('id', n.id, 'term', n.term, 'meaning', n.meaning) order by n.created_at)
                           from public.notebook_entries n
                           where n.user_id = auth.uid() and n.source = 'call'
                             and n.created_at between span.from_at and span.to_at + interval '10 minutes'), '[]'::jsonb),
        'corrections', coalesce((select jsonb_agg(public.safe_jsonb(m.body) order by m.created_at)
                                 from public.messages m
                                 where m.conversation_id = c.conversation_id and m.kind = 'correction'
                                   and m.sender_id = c.partner_id
                                   and m.created_at between span.from_at and span.to_at + interval '10 minutes'), '[]'::jsonb),
        'streak', public.streak_days(c.conversation_id),
        'reviewed', exists (select 1 from public.partner_reviews r where r.reviewer_id = auth.uid() and r.reviewee_id = c.partner_id)
    )
    from c join public.profiles p on p.id = c.partner_id, span;
$$;
revoke execute on function public.call_summary(uuid) from public, anon;
grant execute on function public.call_summary(uuid) to authenticated;
