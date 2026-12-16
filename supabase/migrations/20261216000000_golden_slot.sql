-- Le créneau doré : disponibilités hebdomadaires, blocages, intersection exacte en UTC
-- (heure d'été comprise) et cache des choix de l'IA.
--
-- 1. Chaque membre stocke ses disponibilités par semaine dans son fuseau (profiles.time_zone).
-- 2. Les blocages ponctuels et les appels déjà prévus sont retirés des intersections.
-- 3. common_call_slots(p_user, p_partner, p_now, p_days) calcule les créneaux communs
--    d'au moins 15 min sur les 7 prochains jours, dans les deux fuseaux locaux.
-- 4. golden_slot_cache met en cache 1 h par duo la sélection faite par la fonction Edge.

---------------------------------------------------------------------------
-- 1. Disponibilités hebdomadaires (dans le fuseau du membre)
---------------------------------------------------------------------------
create table if not exists public.user_availabilities (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    jour text not null check (jour in ('lun', 'mar', 'mer', 'jeu', 'ven', 'sam', 'dim')),
    debut time not null,
    fin time not null,
    created_at timestamptz not null default now(),
    check (debut < fin)
);
create index if not exists user_availabilities_user_idx
    on public.user_availabilities (user_id, jour, debut);

alter table public.user_availabilities enable row level security;

create policy "users read their own availabilities"
    on public.user_availabilities for select to authenticated
    using (user_id = auth.uid());

create policy "users insert their own availabilities"
    on public.user_availabilities for insert to authenticated
    with check (user_id = auth.uid());

create policy "users update their own availabilities"
    on public.user_availabilities for update to authenticated
    using (user_id = auth.uid()) with check (user_id = auth.uid());

create policy "users delete their own availabilities"
    on public.user_availabilities for delete to authenticated
    using (user_id = auth.uid());

-- Remplace atomiquement toutes les disponibilités de la personne connectée.
-- p_slots : tableau JSON [{ "jour": "lun", "debut": "19:00", "fin": "22:00" }, ...]
create or replace function public.replace_my_availabilities(p_slots jsonb)
returns setof public.user_availabilities
language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    item jsonb;
    v_jour text;
    v_debut time;
    v_fin time;
begin
    if me is null then
        raise exception 'not signed in' using errcode = '42501';
    end if;
    if p_slots is null or jsonb_typeof(p_slots) <> 'array' then
        raise exception 'invalid_slots' using errcode = '22023';
    end if;

    delete from public.user_availabilities where user_id = me;

    for item in select * from jsonb_array_elements(p_slots) loop
        v_jour := item ->> 'jour';
        v_debut := (item ->> 'debut')::time;
        v_fin := (item ->> 'fin')::time;
        if v_jour not in ('lun', 'mar', 'mer', 'jeu', 'ven', 'sam', 'dim')
           or v_debut is null or v_fin is null or v_debut >= v_fin then
            raise exception 'invalid_slot' using errcode = '22023';
        end if;
        insert into public.user_availabilities (user_id, jour, debut, fin)
        values (me, v_jour, v_debut, v_fin);
    end loop;

    return query
        select * from public.user_availabilities
        where user_id = me
        order by array_position(array['lun', 'mar', 'mer', 'jeu', 'ven', 'sam', 'dim'], jour), debut;
end;
$$;
revoke execute on function public.replace_my_availabilities(jsonb) from public, anon;
grant execute on function public.replace_my_availabilities(jsonb) to authenticated;

---------------------------------------------------------------------------
-- 2. Blocages ponctuels et préférences Ramadan sur le profil
---------------------------------------------------------------------------
create table if not exists public.availability_blocks (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    starts_at timestamptz not null,
    ends_at timestamptz not null,
    reason text,
    created_at timestamptz not null default now(),
    check (starts_at < ends_at)
);
create index if not exists availability_blocks_user_idx
    on public.availability_blocks (user_id, starts_at, ends_at);

alter table public.availability_blocks enable row level security;

-- Les visiteurs non connectés n'y touchent jamais (contrôlé par tests/schema_lint.sql).
revoke all on public.user_availabilities, public.availability_blocks from anon;

create policy "users read their own blocks"
    on public.availability_blocks for select to authenticated
    using (user_id = auth.uid());

create policy "users insert their own blocks"
    on public.availability_blocks for insert to authenticated
    with check (user_id = auth.uid());

create policy "users update their own blocks"
    on public.availability_blocks for update to authenticated
    using (user_id = auth.uid()) with check (user_id = auth.uid());

create policy "users delete their own blocks"
    on public.availability_blocks for delete to authenticated
    using (user_id = auth.uid());

alter table public.profiles
    add column if not exists is_fasting boolean not null default false,
    add column if not exists ramadan_buka_puasa time,
    add column if not exists ramadan_sahur time;

grant update (is_fasting, ramadan_buka_puasa, ramadan_sahur) on public.profiles to authenticated;

---------------------------------------------------------------------------
-- 3. Calcul exact des créneaux communs (>= 15 min) sur 7 jours
---------------------------------------------------------------------------
create or replace function public.jour_to_isodow(p_jour text)
returns int language sql immutable set search_path = '' as $$
    select case p_jour
        when 'lun' then 1
        when 'mar' then 2
        when 'mer' then 3
        when 'jeu' then 4
        when 'ven' then 5
        when 'sam' then 6
        when 'dim' then 7
        else null
    end;
$$;

-- Convertit les disponibilités hebdomadaires d'un membre en intervalles UTC sur une fenêtre.
create or replace function public.member_availability_ranges(
    p_user uuid,
    p_tz text,
    p_from timestamptz,
    p_to timestamptz
)
returns tstzmultirange
language sql stable security definer set search_path = '' as $$
    with days as (
        select d::date as day
        from generate_series(
            (p_from at time zone p_tz)::date - 1,
            (p_to at time zone p_tz)::date + 1,
            interval '1 day'
        ) as d
    ),
    raw_slots as (
        select tstzrange(
            (days.day + a.debut) at time zone p_tz,
            case
                when a.fin = time '23:59:00' then ((days.day + 1) + time '00:00:00') at time zone p_tz
                else (days.day + a.fin) at time zone p_tz
            end,
            '[)'
        ) as r
        from days
        join public.user_availabilities a
          on a.user_id = p_user
         and public.jour_to_isodow(a.jour) = extract(isodow from days.day)::int
    ),
    clipped as (
        select r * tstzrange(p_from, p_to, '[)') as r
        from raw_slots
        where r && tstzrange(p_from, p_to, '[)')
    )
    select coalesce(range_agg(r), '{}'::tstzmultirange)
    from clipped
    where not isempty(r);
$$;
revoke execute on function public.member_availability_ranges(uuid, text, timestamptz, timestamptz) from public, anon, authenticated;
grant execute on function public.member_availability_ranges(uuid, text, timestamptz, timestamptz) to service_role;

-- Calcule les créneaux communs entre p_user et p_partner sur les p_days prochains jours,
-- en retirant les rendez-vous déjà pris et les blocages, et en gardant >= 15 minutes.
create or replace function public.common_call_slots(
    p_user uuid,
    p_partner uuid,
    p_now timestamptz default now(),
    p_days int default 7
)
returns table (
    slot_id text,
    starts_at timestamptz,
    ends_at timestamptz,
    duration_minutes int,
    my_local_date date,
    my_start text,
    my_end text,
    partner_local_date date,
    partner_start text,
    partner_end text
)
language plpgsql stable security definer set search_path = '' as $$
declare
    v_my_tz text;
    v_partner_tz text;
    v_from timestamptz := p_now;
    v_to timestamptz := p_now + make_interval(days => greatest(1, least(p_days, 14)));
    v_my_ranges tstzmultirange;
    v_partner_ranges tstzmultirange;
    v_busy tstzmultirange;
    v_free tstzmultirange;
begin
    if p_user is null or p_partner is null or p_user = p_partner then
        return;
    end if;

    select coalesce(nullif(time_zone, ''), 'UTC') into v_my_tz
    from public.profiles where id = p_user;
    select coalesce(nullif(time_zone, ''), 'UTC') into v_partner_tz
    from public.profiles where id = p_partner;

    if v_my_tz is null or v_partner_tz is null then
        return;
    end if;

    v_my_ranges := public.member_availability_ranges(p_user, v_my_tz, v_from, v_to);
    v_partner_ranges := public.member_availability_ranges(p_partner, v_partner_tz, v_from, v_to);

    if isempty(v_my_ranges) or isempty(v_partner_ranges) then
        return;
    end if;

    -- Blocages ponctuels et appels déjà acceptés des deux partenaires.
    with busy_items as (
        select tstzrange(b.starts_at, b.ends_at, '[)') as r
        from public.availability_blocks b
        where b.user_id in (p_user, p_partner)
          and tstzrange(b.starts_at, b.ends_at, '[)') && tstzrange(v_from, v_to, '[)')
        union all
        select tstzrange(
            p.at,
            p.at + make_interval(mins => p.minutes),
            '[)'
        ) as r
        from (
            select public.safe_timestamptz(public.safe_jsonb(m.body) ->> 'accepted_at') as at,
                   coalesce((public.safe_jsonb(m.body) ->> 'minutes')::int, 15) as minutes
            from public.messages m
            join public.conversation_members cm on cm.conversation_id = m.conversation_id
            where cm.user_id in (p_user, p_partner)
              and m.kind = 'call_proposal'
              and m.created_at > v_from - interval '30 days'
              and public.safe_jsonb(m.body) ? 'accepted_at'
        ) p
        where p.at is not null
          and tstzrange(p.at, p.at + make_interval(mins => p.minutes), '[)') && tstzrange(v_from, v_to, '[)')
    )
    select coalesce(range_agg(r), '{}'::tstzmultirange) into v_busy
    from busy_items
    where not isempty(r);

    v_free := (v_my_ranges * v_partner_ranges) - v_busy;

    return query
    with intervals as (
        select r,
               extract(epoch from (upper(r) - lower(r)))::int / 60 as mins
        from unnest(v_free) as r
        where upper(r) - lower(r) >= interval '15 minutes'
        order by lower(r)
    )
    select
        'c' || row_number() over (order by lower(i.r)) as slot_id,
        lower(i.r) as starts_at,
        upper(i.r) as ends_at,
        i.mins as duration_minutes,
        (lower(i.r) at time zone v_my_tz)::date as my_local_date,
        to_char(lower(i.r) at time zone v_my_tz, 'HH24:MI') as my_start,
        to_char(upper(i.r) at time zone v_my_tz, 'HH24:MI') as my_end,
        (lower(i.r) at time zone v_partner_tz)::date as partner_local_date,
        to_char(lower(i.r) at time zone v_partner_tz, 'HH24:MI') as partner_start,
        to_char(upper(i.r) at time zone v_partner_tz, 'HH24:MI') as partner_end
    from intervals i
    order by lower(i.r);
end;
$$;
revoke execute on function public.common_call_slots(uuid, uuid, timestamptz, int) from public, anon, authenticated;
grant execute on function public.common_call_slots(uuid, uuid, timestamptz, int) to service_role;

-- Wrapper côté client authentifié pour calculer ses propres créneaux communs avec un partenaire.
create or replace function public.my_common_call_slots(
    p_partner uuid,
    p_now timestamptz default now(),
    p_days int default 7
)
returns table (
    slot_id text,
    starts_at timestamptz,
    ends_at timestamptz,
    duration_minutes int,
    my_local_date date,
    my_start text,
    my_end text,
    partner_local_date date,
    partner_start text,
    partner_end text
)
language sql stable security definer set search_path = '' as $$
    select * from public.common_call_slots(auth.uid(), p_partner, p_now, p_days);
$$;
revoke execute on function public.my_common_call_slots(uuid, timestamptz, int) from public, anon;
grant execute on function public.my_common_call_slots(uuid, timestamptz, int) to authenticated;

---------------------------------------------------------------------------
-- 4. Cache 1 h par duo pour le choix IA (Prompt B)
---------------------------------------------------------------------------
create table if not exists public.golden_slot_cache (
    user_id uuid not null references public.profiles (id) on delete cascade,
    partner_id uuid not null references public.profiles (id) on delete cascade,
    slots_hash text not null,
    result jsonb not null,
    created_at timestamptz not null default now(),
    primary key (user_id, partner_id)
);
alter table public.golden_slot_cache enable row level security;
revoke all on public.golden_slot_cache from public, anon, authenticated;
