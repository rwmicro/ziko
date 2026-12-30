-- Rappeler de réviser le Carnet : un réglage à part, et un rappel de plus parmi « un par jour au plus ».

---------------------------------------------------------------------------
-- 1. Le réglage
---------------------------------------------------------------------------
-- Qui a coupé les rappels ne doit pas en recevoir d'une nouvelle sorte.
do $$
begin
    if not exists (select 1 from information_schema.columns
                   where table_schema = 'public' and table_name = 'notification_prefs' and column_name = 'reviews') then
        alter table public.notification_prefs add column reviews boolean not null default true;
        update public.notification_prefs set reviews = false where not reminders;
    end if;
end;
$$;

drop function if exists public.my_notification_prefs();
create function public.my_notification_prefs()
returns table (messages boolean, reminders boolean, reactions boolean, reviews boolean)
language sql stable security definer set search_path = '' as $$
    select coalesce(p.messages, true), coalesce(p.reminders, true), coalesce(p.reactions, true), coalesce(p.reviews, true)
    from (select auth.uid() as id) me
    left join public.notification_prefs p on p.user_id = me.id
    where me.id is not null;
$$;

-- Une app d'avant n'envoie pas « reviews » : le réglage ne bouge pas, sauf si elle coupe tous les rappels.
drop function if exists public.set_notification_prefs(boolean, boolean, boolean);
create or replace function public.set_notification_prefs(
    p_messages boolean, p_reminders boolean, p_reactions boolean default null, p_reviews boolean default null
)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'not signed in';
    end if;
    insert into public.notification_prefs (user_id, messages, reminders, reactions, reviews)
    values (auth.uid(), p_messages, p_reminders, coalesce(p_reactions, true), coalesce(p_reviews, p_reminders))
    on conflict (user_id) do update set messages = excluded.messages, reminders = excluded.reminders,
        reactions = coalesce(p_reactions, public.notification_prefs.reactions),
        reviews = coalesce(p_reviews, public.notification_prefs.reviews and p_reminders), updated_at = now();
end;
$$;

---------------------------------------------------------------------------
-- 2. Le rappel
---------------------------------------------------------------------------
create or replace function public.is_reminder_kind(k text)
returns boolean language sql immutable set search_path = '' as $$
    select k in ('streak_risk', 'anniversary', 'reengage', 'review');
$$;

-- Comme avant, plus « review » : série en danger, anniversaire, Carnet à revoir, puis relance après une absence.
drop function if exists public.reminder_candidates(timestamptz);
create function public.reminder_candidates(p_now timestamptz default now())
returns table (
    user_id uuid,
    kind text,
    dedupe_key text,
    conversation_id uuid,
    first_name text,
    partner_name text,
    partner_night boolean,
    partner_waiting boolean,
    streak int,
    minutes_left int,
    days_inactive int,
    months int,
    online_partners int,
    cards int
)
language sql stable security definer set search_path = '' as $$
    with people as (
        select p.id, p.first_name, public.safe_time_zone(p.time_zone) as tz, p.last_seen_at,
               (p_now at time zone public.safe_time_zone(p.time_zone)) as local_now,
               coalesce(np.reminders, true) as wants_reminders, coalesce(np.reviews, true) as wants_reviews
        from public.profiles p
        left join public.notification_prefs np on np.user_id = p.id
        where (coalesce(np.reminders, true) or coalesce(np.reviews, true))
          and exists (select 1 from public.push_devices d where d.user_id = p.id and d.kind = 'alert')
    ),
    awake as (
        select pe.* from people pe
        where extract(hour from pe.local_now) between 8 and 21
          -- Une relance par jour au plus, comptée à l'heure de la personne.
          and not exists (
              select 1 from public.push_outbox o
              where o.user_id = pe.id and public.is_reminder_kind(o.kind)
                and (o.created_at at time zone pe.tz)::date = pe.local_now::date
          )
    ),
    convs as (
        select a.id as user_id, c.id as conv, c.created_at as conv_created,
               other.user_id as partner_id, pp.first_name as partner_name,
               public.is_quiet_for(pp.time_zone, p_now) as partner_night,
               pp.last_seen_at as partner_seen,
               (select m.sender_id from public.messages m where m.conversation_id = c.id
                 order by m.created_at desc limit 1) as last_sender
        from awake a
        join public.conversation_members me on me.user_id = a.id
        join public.conversations c on c.id = me.conversation_id and c.status = 'accepted'
        join public.conversation_members other on other.conversation_id = c.id and other.user_id <> a.id
        join public.profiles pp on pp.id = other.user_id
        where not exists (
            select 1 from public.blocks b
            where (b.blocker_id = a.id and b.blocked_id = other.user_id)
               or (b.blocker_id = other.user_id and b.blocked_id = a.id)
        )
    ),
    -- La série tient encore (dernier jour commun hier) et l'autre a déjà écrit aujourd'hui (UTC).
    streak_risk as (
        select distinct on (cv.user_id)
               cv.user_id, cv.conv, cv.partner_name, cv.partner_night,
               public.streak_days(cv.conv) as streak,
               (extract(epoch from (date_trunc('day', p_now at time zone 'UTC') + interval '1 day')
                                   - (p_now at time zone 'UTC')) / 60)::int as minutes_left
        from convs cv
        join awake a on a.id = cv.user_id
        where a.wants_reminders and extract(hour from a.local_now) between 18 and 21
          and exists (select 1 from public.messages m where m.conversation_id = cv.conv
                        and m.sender_id = cv.partner_id
                        and (m.created_at at time zone 'UTC')::date = (p_now at time zone 'UTC')::date)
          and not exists (select 1 from public.messages m where m.conversation_id = cv.conv
                            and m.sender_id = cv.user_id
                            and (m.created_at at time zone 'UTC')::date = (p_now at time zone 'UTC')::date)
          and public.streak_days(cv.conv) >= 2
        order by cv.user_id, public.streak_days(cv.conv) desc
    ),
    -- Un mois, puis chaque année, après l'acceptation de la demande.
    anniversary as (
        select distinct on (cv.user_id)
               cv.user_id, cv.conv, cv.partner_name, cv.partner_night,
               (case when age(a.local_now::date, (cv.conv_created at time zone a.tz)::date) = interval '1 month' then 1
                     else 12 * extract(year from age(a.local_now::date, (cv.conv_created at time zone a.tz)::date))::int end) as months
        from convs cv
        join awake a on a.id = cv.user_id
        where a.wants_reminders and extract(hour from a.local_now) between 10 and 20
          and (age(a.local_now::date, (cv.conv_created at time zone a.tz)::date) = interval '1 month'
               or (extract(month from age(a.local_now::date, (cv.conv_created at time zone a.tz)::date)) = 0
                   and extract(day from age(a.local_now::date, (cv.conv_created at time zone a.tz)::date)) = 0
                   and extract(year from age(a.local_now::date, (cv.conv_created at time zone a.tz)::date)) >= 1))
        order by cv.user_id, cv.conv_created
    ),
    -- Absence : jours 1, 2, 3, 7 et 14 à 19 h, puis plus rien.
    absent as (
        select a.id as user_id,
               (a.local_now::date - (a.last_seen_at at time zone a.tz)::date) as days
        from awake a
        where a.wants_reminders and extract(hour from a.local_now) = 19
    ),
    reengage as (
        select ab.user_id, ab.days,
               (select cv.conv from convs cv where cv.user_id = ab.user_id
                 order by (cv.last_sender = cv.partner_id) desc, cv.partner_seen desc nulls last limit 1) as conv
        from absent ab
        where ab.days in (1, 2, 3, 7, 14)
    ),
    -- Le Carnet à revoir, à 19 h : au moins 3 cartes, rien révisé aujourd'hui, et la personne est venue il y a deux
    -- jours au plus (après, les relances d'absence prennent le relais, puis s'arrêtent). Un rappel resté sans
    -- effet laisse trois jours de paix.
    review as (
        select a.id as user_id, a.local_now::date as today, public.reviews_due(a.id)::int as cards
        from awake a
        where a.wants_reviews and extract(hour from a.local_now) = 19
          and a.local_now::date - (a.last_seen_at at time zone a.tz)::date <= 2
          and not exists (
              select 1 from public.notebook_entries n
              where n.user_id = a.id and (n.reviewed_at at time zone a.tz)::date = a.local_now::date
          )
          and not exists (
              select 1 from public.push_outbox o
              where o.user_id = a.id and o.kind = 'review' and o.created_at > p_now - interval '3 days'
                and not exists (
                    select 1 from public.notebook_entries n where n.user_id = a.id and n.reviewed_at > o.created_at
                )
          )
    ),
    picked as (
        select s.user_id, 'streak_risk'::text as kind,
               'streak_risk:' || s.conv || ':' || (p_now at time zone 'UTC')::date || ':' || s.user_id as dedupe_key,
               s.conv, s.streak, s.minutes_left, null::int as days, null::int as months, null::int as cards, 1 as rank
        from streak_risk s
        union all
        select an.user_id, 'anniversary', 'anniversary:' || an.conv || ':' || an.months || ':' || an.user_id,
               an.conv, null, null, null, an.months, null, 2
        from anniversary an
        union all
        select rv.user_id, 'review', 'review:' || rv.user_id || ':' || rv.today,
               null, null, null, null, null, rv.cards, 3
        from review rv
        where rv.cards >= 3
        union all
        select r.user_id, 'reengage',
               'reengage:' || r.user_id || ':' || (p_now at time zone 'UTC')::date,
               r.conv, null, null, r.days, null, null, 4
        from reengage r
    ),
    best as (
        select distinct on (pk.user_id) pk.* from picked pk order by pk.user_id, pk.rank
    )
    select b.user_id, b.kind, b.dedupe_key, b.conv,
           a.first_name, cv.partner_name, coalesce(cv.partner_night, false),
           coalesce(cv.last_sender = cv.partner_id, false),
           coalesce(b.streak, case when b.conv is not null then public.streak_days(b.conv) end),
           b.minutes_left, b.days, b.months,
           (select count(*)::int from convs o where o.user_id = b.user_id
              and o.partner_seen > p_now - interval '10 minutes'),
           b.cards
    from best b
    join awake a on a.id = b.user_id
    left join convs cv on cv.user_id = b.user_id and cv.conv = b.conv;
$$;

---------------------------------------------------------------------------
-- 3. Qui peut appeler quoi
---------------------------------------------------------------------------
do $$
declare
    f text;
begin
    foreach f in array array[
        'public.my_notification_prefs()', 'public.set_notification_prefs(boolean, boolean, boolean, boolean)'
    ] loop
        execute format('revoke execute on function %s from public, anon', f);
        execute format('grant execute on function %s to authenticated', f);
    end loop;
end;
$$;
revoke execute on function public.reminder_candidates(timestamptz) from public, anon, authenticated;
grant execute on function public.reminder_candidates(timestamptz) to service_role;
