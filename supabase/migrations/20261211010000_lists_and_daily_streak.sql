-- Listes plus parlantes et série du jour (exploration « listes-et-serie »).
--
-- 1. Discussions : la photo de l'autre et « votre série est-elle déjà gardée aujourd'hui ? ».
-- 2. Partenaires : combien de saluts gratuits il reste avant la remise à zéro de 8 h.
-- 3. Série du jour : une flamme par jour d'ouverture de l'app (jour local de la personne).
--    Tous les 7 jours, un gel de série offert ; un seul jour manqué est rattrapé tout seul par un gel.

---------------------------------------------------------------------------
-- 1. Discussions
---------------------------------------------------------------------------
drop function if exists public.my_conversations();
create function public.my_conversations()
returns table (
    id uuid,
    status public.conversation_status,
    requested_by_me boolean,
    partner_id uuid,
    partner_first_name text,
    partner_verified boolean,
    partner_last_seen timestamptz,
    partner_time_zone text,
    partner_native_language text,
    last_message_body text,
    last_message_kind public.message_kind,
    last_message_mine boolean,
    last_activity timestamptz,
    unread int,
    streak int,
    background text,
    partner_avatar_path text,
    streak_safe_today boolean
)
language sql stable security definer set search_path = '' as $$
    select
        c.id,
        c.status,
        c.requested_by = auth.uid(),
        p.id,
        p.first_name,
        p.is_verified,
        p.last_seen_at,
        p.time_zone,
        (select l.language_code from public.user_languages l
          where l.user_id = p.id and l.is_native order by l.language_code limit 1),
        lm.body,
        lm.kind,
        lm.sender_id = auth.uid(),
        coalesce(lm.created_at, c.created_at),
        (select count(*)::int from public.messages m
          where m.conversation_id = c.id
            and m.sender_id is distinct from auth.uid()
            and (me.last_read_message_id is null
                 or m.created_at > (select r.created_at from public.messages r where r.id = me.last_read_message_id))),
        coalesce(public.conversation_streak(c.id), 0),
        c.background,
        p.avatar_path,
        -- Comme streak_days : un jour UTC compte quand les deux ont écrit, ou quand il est gelé.
        (select count(distinct m.sender_id) >= 2 from public.messages m
          where m.conversation_id = c.id
            and m.created_at >= (date_trunc('day', now() at time zone 'UTC') at time zone 'UTC'))
        or exists (select 1 from public.streak_freezes f
                   where f.conversation_id = c.id and f.day = (now() at time zone 'UTC')::date)
    from public.conversation_members me
    join public.conversations c on c.id = me.conversation_id
    join public.conversation_members other on other.conversation_id = c.id and other.user_id <> me.user_id
    join public.profiles p on p.id = other.user_id
    left join lateral (
        select m.body, m.kind, m.sender_id, m.created_at
        from public.messages m
        where m.conversation_id = c.id
        order by m.created_at desc
        limit 1
    ) lm on true
    where me.user_id = auth.uid()
      and c.status <> 'declined'
      and not exists (
          select 1 from public.blocks b
          where (b.blocker_id = auth.uid() and b.blocked_id = p.id)
             or (b.blocker_id = p.id and b.blocked_id = auth.uid())
      )
    order by coalesce(lm.created_at, c.created_at) desc
    limit 200;
$$;
revoke execute on function public.my_conversations() from public, anon;
grant execute on function public.my_conversations() to authenticated;

---------------------------------------------------------------------------
-- 2. Saluts restants (même calcul que send_greeting)
---------------------------------------------------------------------------
create or replace function public.greetings_quota()
returns table (plus boolean, remaining int, daily int)
language sql stable security definer set search_path = '' as $$
    select
        public.is_plus(auth.uid()),
        greatest(0, public.app_limit('free_greetings', 10) - (
            select count(*)::int from public.conversations c
            where c.requested_by = auth.uid() and c.created_at >= public.greetings_window_start(auth.uid())
        )),
        public.app_limit('free_greetings', 10)
    where auth.uid() is not null;
$$;
revoke execute on function public.greetings_quota() from public, anon;
grant execute on function public.greetings_quota() to authenticated;

---------------------------------------------------------------------------
-- 3. Série du jour
---------------------------------------------------------------------------
-- Un jour où la personne a ouvert l'app ; « saved » : jour manqué rattrapé par un gel.
create table if not exists public.daily_opens (
    user_id uuid not null references auth.users (id) on delete cascade,
    day date not null,
    saved boolean not null default false,
    created_at timestamptz not null default now(),
    primary key (user_id, day)
);
alter table public.daily_opens enable row level security;
revoke all on public.daily_opens from public, anon, authenticated;
grant select on public.daily_opens to authenticated;
drop policy if exists "own daily opens" on public.daily_opens;
create policy "own daily opens" on public.daily_opens for select to authenticated
    using (user_id = auth.uid());

-- Record, gels gagnés pas encore utilisés (5 au plus) et nombre de cadeaux reçus.
create table if not exists public.daily_streaks (
    user_id uuid primary key references auth.users (id) on delete cascade,
    best int not null default 0,
    bonus_freezes int not null default 0 check (bonus_freezes between 0 and 5),
    rewards int not null default 0,
    updated_at timestamptz not null default now()
);
alter table public.daily_streaks enable row level security;
revoke all on public.daily_streaks from public, anon, authenticated;
grant select on public.daily_streaks to authenticated;
drop policy if exists "own daily streak" on public.daily_streaks;
create policy "own daily streak" on public.daily_streaks for select to authenticated
    using (user_id = auth.uid());

-- Un gel pris sur le stock gagné ne compte pas dans l'allocation du mois.
alter table public.streak_freezes add column if not exists from_bonus boolean not null default false;

-- Jours d'affilée qui finissent à [upto] (0 si [upto] n'est pas un jour d'ouverture).
create or replace function public.open_run(uid uuid, upto date)
returns int language sql stable security definer set search_path = '' as $$
    with ranked as (
        select upto - o.day as gap, (row_number() over (order by o.day desc))::int - 1 as rn
        from public.daily_opens o
        where o.user_id = uid and o.day <= upto
    )
    select count(*)::int from ranked where gap = rn;
$$;
revoke execute on function public.open_run(uuid, date) from public, anon, authenticated;

-- À chaque ouverture de l'app. La première du jour ajoute une flamme ; les suivantes relisent l'état.
create or replace function public.open_today()
returns table (
    streak_days int,
    best_days int,
    week_day int,
    first_open boolean,
    rewarded boolean,
    saved_by_freeze boolean,
    previous_days int,
    freezes int,
    rewards_total int
)
language plpgsql security definer set search_path = '' as $$
declare
    uid uuid := auth.uid();
    today date;
    last_day date;
    is_first boolean := false;
    did_reward boolean := false;
    did_save boolean := false;
    prev int := 0;
    n int;
    st public.daily_streaks;
begin
    if uid is null or not exists (select 1 from public.profiles p where p.id = uid) then
        raise exception 'not signed in';
    end if;
    today := (now() at time zone public.safe_time_zone(
        coalesce((select p.time_zone from public.profiles p where p.id = uid), 'UTC')))::date;
    -- Deux ouvertures simultanées (deux appareils) ne donnent qu'une flamme.
    perform pg_advisory_xact_lock(hashtext('daily_open:' || uid));
    insert into public.daily_streaks (user_id) values (uid) on conflict do nothing;
    select * into st from public.daily_streaks s where s.user_id = uid;

    if not exists (select 1 from public.daily_opens o where o.user_id = uid and o.day = today) then
        is_first := true;
        select max(o.day) into last_day from public.daily_opens o where o.user_id = uid;
        if last_day is not null and last_day < today - 1 then
            prev := public.open_run(uid, last_day);
            -- Un seul jour manqué, et un gel en stock : il est utilisé tout seul.
            if last_day = today - 2 and st.bonus_freezes > 0 then
                insert into public.daily_opens (user_id, day, saved) values (uid, today - 1, true);
                update public.daily_streaks s set bonus_freezes = s.bonus_freezes - 1 where s.user_id = uid;
                did_save := true;
                prev := 0;
            end if;
        end if;
        insert into public.daily_opens (user_id, day) values (uid, today);
    end if;

    n := public.open_run(uid, today);
    if is_first and n % 7 = 0 then
        update public.daily_streaks s
        set bonus_freezes = least(5, s.bonus_freezes + 1), rewards = s.rewards + 1
        where s.user_id = uid;
        did_reward := true;
    end if;
    update public.daily_streaks s set best = greatest(s.best, n), updated_at = now() where s.user_id = uid;
    select * into st from public.daily_streaks s where s.user_id = uid;

    return query select n, st.best, ((n - 1) % 7) + 1, is_first, did_reward, did_save, prev,
        st.bonus_freezes, st.rewards;
end;
$$;
revoke execute on function public.open_today() from public, anon;
grant execute on function public.open_today() to authenticated;

-- Les gels restants : ceux du mois, plus ceux gagnés avec la série du jour.
create or replace function public.freezes_left()
returns int language sql stable security definer set search_path = '' as $$
    select case when auth.uid() is null then 0 else greatest(0,
        public.freezes_allowance(auth.uid()) - (
            select count(*)::int from public.streak_freezes f
            where f.user_id = auth.uid() and not f.from_bonus
              and f.day >= date_trunc('month', now() at time zone 'UTC')::date
        )) + coalesce((select s.bonus_freezes from public.daily_streaks s where s.user_id = auth.uid()), 0)
    end;
$$;
revoke execute on function public.freezes_left() from public, anon;
grant execute on function public.freezes_left() to authenticated;

-- Comme avant, mais une fois l'allocation du mois épuisée, le gel est pris sur le stock gagné.
create or replace function public.use_streak_freeze(conv uuid)
returns int language plpgsql security definer set search_path = '' as $$
declare
    today date := (now() at time zone 'UTC')::date;
    monthly int;
begin
    if auth.uid() is null or not public.is_conversation_member(conv) then
        raise exception 'not a member';
    end if;
    if exists (select 1 from public.streak_freezes f where f.conversation_id = conv and f.day = today) then
        return public.freezes_left();
    end if;
    if public.streak_days(conv) = 0 then
        raise exception 'no streak';
    end if;
    if (select count(distinct m.sender_id) from public.messages m
        where m.conversation_id = conv and (m.created_at at time zone 'UTC')::date = today) >= 2 then
        raise exception 'streak safe';
    end if;
    perform pg_advisory_xact_lock(hashtext('streak_freeze:' || auth.uid()));
    if public.freezes_left() <= 0 then
        raise exception 'no freezes left';
    end if;
    monthly := public.freezes_allowance(auth.uid()) - (
        select count(*)::int from public.streak_freezes f
        where f.user_id = auth.uid() and not f.from_bonus
          and f.day >= date_trunc('month', now() at time zone 'UTC')::date);
    if monthly > 0 then
        insert into public.streak_freezes (conversation_id, day, user_id) values (conv, today, auth.uid())
        on conflict do nothing;
    else
        update public.daily_streaks s set bonus_freezes = s.bonus_freezes - 1 where s.user_id = auth.uid();
        insert into public.streak_freezes (conversation_id, day, user_id, from_bonus)
        values (conv, today, auth.uid(), true)
        on conflict do nothing;
    end if;
    return public.freezes_left();
end;
$$;
revoke execute on function public.use_streak_freeze(uuid) from public, anon;
grant execute on function public.use_streak_freeze(uuid) to authenticated;
