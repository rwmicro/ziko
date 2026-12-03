-- Ziko Plus côté serveur : l'abonnement vérifié auprès des magasins, les cadeaux, Duo,
-- la limite de saluts gratuits, les gels de série et le mode voyage.
--
-- L'app ne décide jamais seule qu'une personne est membre : seule la fonction « plus »
-- (supabase/functions/plus), après avoir interrogé l'App Store ou Google Play, écrit ici.

---------------------------------------------------------------------------
-- 1. Abonnements
---------------------------------------------------------------------------
-- Une ligne par personne. platform dit d'où vient l'accès : un magasin, un cadeau,
-- ou la formule Duo d'un·e partenaire (duo_owner_id).
-- store_id : originalTransactionId (Apple) ou purchaseToken (Google) de l'abonnement.
create table if not exists public.subscriptions (
    user_id uuid primary key references auth.users (id) on delete cascade,
    plan text not null check (plan in ('monthly', 'yearly', 'duo')),
    platform text not null check (platform in ('ios', 'android', 'gift', 'duo')),
    status text not null check (status in ('trial', 'active', 'grace', 'paused', 'cancelled', 'expired')),
    store_id text,
    product_id text,
    trial_ends_at timestamptz,
    expires_at timestamptz,
    renews boolean not null default true,
    renewal_price text,
    paused_until timestamptz,
    duo_owner_id uuid references auth.users (id) on delete cascade,
    member_since date not null default (now() at time zone 'UTC')::date,
    member_number bigint generated always as identity unique,
    updated_at timestamptz not null default now(),
    check ((platform = 'duo') = (duo_owner_id is not null))
);
create unique index if not exists subscriptions_store_idx on public.subscriptions (platform, store_id)
    where store_id is not null;
create index if not exists subscriptions_duo_idx on public.subscriptions (duo_owner_id) where duo_owner_id is not null;
alter table public.subscriptions enable row level security;
revoke all on public.subscriptions from public, anon, authenticated;
grant select on public.subscriptions to authenticated;
drop policy if exists "own subscription" on public.subscriptions;
create policy "own subscription" on public.subscriptions for select to authenticated using (user_id = auth.uid());
grant select, insert, update, delete on public.subscriptions to service_role;

-- Chaque reçu vérifié, une seule fois : un même achat ne peut pas servir deux comptes.
create table if not exists public.store_receipts (
    platform text not null check (platform in ('ios', 'android')),
    transaction_id text not null,
    user_id uuid references auth.users (id) on delete set null,
    product_id text not null,
    kind text not null check (kind in ('subscription', 'gift')),
    recipient_id uuid references auth.users (id) on delete set null,
    created_at timestamptz not null default now(),
    primary key (platform, transaction_id)
);
alter table public.store_receipts enable row level security;
revoke all on public.store_receipts from public, anon, authenticated;
grant select, insert on public.store_receipts to service_role;

-- Cadeaux : appliqués tout de suite, ou mis de côté si la personne paie déjà son abonnement.
create table if not exists public.plus_gifts (
    id bigint generated always as identity primary key,
    from_id uuid references auth.users (id) on delete set null,
    to_id uuid not null references auth.users (id) on delete cascade,
    months int not null check (months in (1, 3)),
    platform text not null,
    transaction_id text not null,
    created_at timestamptz not null default now(),
    applied_at timestamptz,
    unique (platform, transaction_id)
);
alter table public.plus_gifts enable row level security;
revoke all on public.plus_gifts from public, anon, authenticated;
grant select, insert, update on public.plus_gifts to service_role;

-- L'accès Plus tient tant que la ligne est valide, et pour Duo, tant que celle du titulaire l'est.
create or replace function public.subscription_live(s public.subscriptions)
returns boolean language sql stable set search_path = '' as $$
    select s.status in ('trial', 'active', 'grace') and coalesce(s.expires_at, 'infinity') > now();
$$;
revoke execute on function public.subscription_live(public.subscriptions) from public, anon, authenticated;

create or replace function public.is_plus(uid uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.subscriptions s
        left join public.subscriptions o on o.user_id = s.duo_owner_id
        where s.user_id = uid
          and public.subscription_live(s)
          and (s.duo_owner_id is null or (o.plan = 'duo' and public.subscription_live(o)))
    );
$$;
revoke execute on function public.is_plus(uuid) from public, anon, authenticated;

-- Enregistre l'état d'un abonnement lu chez le magasin (fonction « plus » uniquement).
-- Un abonnement magasin déjà rattaché à un autre compte est refusé : pas de partage de reçu.
create or replace function public.plus_record_subscription(
    p_user uuid, p_platform text, p_store_id text, p_product text, p_plan text, p_status text,
    p_expires timestamptz, p_trial_ends timestamptz, p_renews boolean,
    p_renewal_price text default null, p_paused_until timestamptz default null
) returns void language plpgsql security definer set search_path = '' as $$
begin
    if exists (select 1 from public.subscriptions s
               where s.platform = p_platform and s.store_id = p_store_id and s.user_id <> p_user) then
        raise exception 'receipt belongs to another account';
    end if;
    insert into public.subscriptions as s (user_id, plan, platform, status, store_id, product_id,
                                           trial_ends_at, expires_at, renews, renewal_price, paused_until)
    values (p_user, p_plan, p_platform, p_status, p_store_id, p_product,
            p_trial_ends, p_expires, p_renews, p_renewal_price, p_paused_until)
    on conflict (user_id) do update set
        plan = excluded.plan, platform = excluded.platform, status = excluded.status,
        store_id = excluded.store_id, product_id = excluded.product_id,
        trial_ends_at = excluded.trial_ends_at, expires_at = excluded.expires_at,
        renews = excluded.renews, renewal_price = excluded.renewal_price,
        paused_until = excluded.paused_until, duo_owner_id = null, updated_at = now();
    -- Quitter Duo libère le ou la partenaire invité·e.
    if p_plan <> 'duo' or p_status = 'expired' then
        delete from public.subscriptions d where d.duo_owner_id = p_user;
    end if;
    -- Un abonnement magasin qui s'arrête laisse place aux cadeaux mis de côté.
    if p_status = 'expired' then
        perform public.plus_apply_pending_gifts(p_user);
    end if;
end;
$$;
revoke execute on function public.plus_record_subscription(uuid, text, text, text, text, text, timestamptz,
    timestamptz, boolean, text, timestamptz) from public, anon, authenticated;
grant execute on function public.plus_record_subscription(uuid, text, text, text, text, text, timestamptz,
    timestamptz, boolean, text, timestamptz) to service_role;

-- Prolonge (ou ouvre) un accès « cadeau » de [p_months] mois.
create or replace function public.plus_extend_gift(p_user uuid, p_months int)
returns void language sql security definer set search_path = '' as $$
    insert into public.subscriptions as s (user_id, plan, platform, status, expires_at, renews)
    values (p_user, 'monthly', 'gift', 'active', now() + make_interval(months => p_months), false)
    on conflict (user_id) do update set
        plan = 'monthly', platform = 'gift', status = 'active', store_id = null, product_id = null,
        trial_ends_at = null, renews = false, renewal_price = null, paused_until = null, duo_owner_id = null,
        expires_at = greatest(coalesce(s.expires_at, now()), now()) + make_interval(months => p_months),
        updated_at = now();
$$;
revoke execute on function public.plus_extend_gift(uuid, int) from public, anon, authenticated;

create or replace function public.plus_apply_pending_gifts(p_user uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare
    g record;
begin
    for g in select * from public.plus_gifts where to_id = p_user and applied_at is null order by id for update loop
        perform public.plus_extend_gift(p_user, g.months);
        update public.plus_gifts set applied_at = now() where id = g.id;
    end loop;
end;
$$;
revoke execute on function public.plus_apply_pending_gifts(uuid) from public, anon, authenticated;

-- Un cadeau payé et vérifié : 'applied', 'pending' (la personne paie déjà) ou 'duplicate'.
create or replace function public.plus_record_gift(
    p_platform text, p_transaction_id text, p_from uuid, p_to uuid, p_months int
) returns text language plpgsql security definer set search_path = '' as $$
declare
    paying boolean;
begin
    if exists (select 1 from public.plus_gifts where platform = p_platform and transaction_id = p_transaction_id) then
        return 'duplicate';
    end if;
    if p_to is null or p_from = p_to or not exists (select 1 from public.profiles where id = p_to) then
        raise exception 'invalid partner';
    end if;
    insert into public.plus_gifts (from_id, to_id, months, platform, transaction_id)
    values (p_from, p_to, p_months, p_platform, p_transaction_id);
    select exists (select 1 from public.subscriptions s
                   where s.user_id = p_to and s.platform in ('ios', 'android') and public.subscription_live(s))
      into paying;
    if paying then
        return 'pending';
    end if;
    perform public.plus_apply_pending_gifts(p_to);
    return 'applied';
end;
$$;
revoke execute on function public.plus_record_gift(text, text, uuid, uuid, int) from public, anon, authenticated;
grant execute on function public.plus_record_gift(text, text, uuid, uuid, int) to service_role;

-- On peut offrir Plus à quelqu'un avec qui on a une discussion acceptée.
create or replace function public.can_gift_plus(partner uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select auth.uid() is not null and partner <> auth.uid() and exists (
        select 1
        from public.conversation_members mine
        join public.conversation_members theirs on theirs.conversation_id = mine.conversation_id
        join public.conversations c on c.id = mine.conversation_id and c.status = 'accepted'
        where mine.user_id = auth.uid() and theirs.user_id = partner
    );
$$;
revoke execute on function public.can_gift_plus(uuid) from public, anon;
grant execute on function public.can_gift_plus(uuid) to authenticated;

-- Duo : le ou la titulaire invite un·e partenaire de discussion, qui profite de Plus
-- tant que l'abonnement Duo tient. Une seule personne à la fois ; l'inviter à nouveau la remplace.
create or replace function public.invite_duo(partner uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if not exists (select 1 from public.subscriptions s
                   where s.user_id = auth.uid() and s.plan = 'duo' and s.duo_owner_id is null
                     and public.subscription_live(s)) then
        raise exception 'duo required';
    end if;
    if not public.can_gift_plus(partner) then
        raise exception 'invalid partner';
    end if;
    if exists (select 1 from public.subscriptions s
               where s.user_id = partner and (s.platform <> 'duo' or s.duo_owner_id <> auth.uid())
                 and public.subscription_live(s)) then
        raise exception 'already plus';
    end if;
    delete from public.subscriptions d where d.duo_owner_id = auth.uid() and d.user_id <> partner;
    insert into public.subscriptions as s (user_id, plan, platform, status, duo_owner_id, renews)
    values (partner, 'duo', 'duo', 'active', auth.uid(), false)
    on conflict (user_id) do update set
        plan = 'duo', platform = 'duo', status = 'active', store_id = null, product_id = null,
        trial_ends_at = null, expires_at = null, renews = false, renewal_price = null,
        paused_until = null, duo_owner_id = auth.uid(), updated_at = now();
end;
$$;
revoke execute on function public.invite_duo(uuid) from public, anon;
grant execute on function public.invite_duo(uuid) to authenticated;

---------------------------------------------------------------------------
-- 2. Saluts : 10 par jour sans Plus, remis à zéro à 8 h chez la personne
---------------------------------------------------------------------------
-- Depuis quand compter les saluts gratuits : le dernier « 8 h » passé, à l'heure de la personne.
create or replace function public.greetings_window_start(uid uuid, at_time timestamptz default now())
returns timestamptz language sql stable security definer set search_path = '' as $$
    with tz as (
        select public.safe_time_zone(coalesce((select p.time_zone from public.profiles p where p.id = uid), 'UTC')) as z
    ),
    local as (select (at_time at time zone tz.z) as t, tz.z from tz)
    select (case when l.t >= date_trunc('day', l.t) + interval '8 hours'
                 then date_trunc('day', l.t) + interval '8 hours'
                 else date_trunc('day', l.t) - interval '16 hours' end) at time zone l.z
    from local l;
$$;
revoke execute on function public.greetings_window_start(uuid, timestamptz) from public, anon, authenticated;

create or replace function public.send_greeting(partner uuid, greeting text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    conv uuid;
begin
    if auth.uid() is null or partner is null or partner = auth.uid() then
        raise exception 'invalid partner';
    end if;
    if greeting is null or char_length(btrim(greeting)) = 0 then
        raise exception 'empty greeting';
    end if;
    if not exists (select 1 from public.profiles where id = auth.uid())
       or not exists (select 1 from public.profiles where id = partner) then
        raise exception 'invalid partner';
    end if;
    if exists (
        select 1 from public.blocks b
        where (b.blocker_id = partner and b.blocked_id = auth.uid())
           or (b.blocker_id = auth.uid() and b.blocked_id = partner)
    ) then
        raise exception 'blocked';
    end if;
    if exists (
        select 1
        from public.conversation_members mine
        join public.conversation_members theirs on theirs.conversation_id = mine.conversation_id
        where mine.user_id = auth.uid() and theirs.user_id = partner
    ) then
        raise exception 'already greeted';
    end if;
    -- Garde-fou anti-spam, pour tout le monde, membres Plus compris.
    if (
        select count(*) from public.conversations c
        where c.requested_by = auth.uid() and c.created_at > now() - interval '1 day'
    ) >= public.app_limit('requests', 30) then
        raise exception 'too many greetings';
    end if;
    -- Limite de la formule gratuite (maquette 11) : Plus la lève.
    if not public.is_plus(auth.uid()) and (
        select count(*) from public.conversations c
        where c.requested_by = auth.uid() and c.created_at >= public.greetings_window_start(auth.uid())
    ) >= public.app_limit('free_greetings', 10) then
        raise exception 'free greeting limit';
    end if;

    insert into public.conversations (requested_by) values (auth.uid()) returning id into conv;
    insert into public.conversation_members (conversation_id, user_id)
        values (conv, auth.uid()), (conv, partner);
    insert into public.messages (id, conversation_id, sender_id, kind, body)
        values (gen_random_uuid(), conv, auth.uid(), 'text', btrim(greeting));
    return conv;
end;
$$;

---------------------------------------------------------------------------
-- 3. Gels de série : un jour sans message qui ne casse pas la série
---------------------------------------------------------------------------
-- Un par mois sans Plus, trois avec (PlusLimits dans l'app). Un gel couvre un jour UTC
-- d'une discussion, pour les deux personnes.
create table if not exists public.streak_freezes (
    conversation_id uuid not null references public.conversations (id) on delete cascade,
    day date not null,
    user_id uuid references auth.users (id) on delete set null,
    created_at timestamptz not null default now(),
    primary key (conversation_id, day)
);
create index if not exists streak_freezes_user_idx on public.streak_freezes (user_id, day);
alter table public.streak_freezes enable row level security;
revoke all on public.streak_freezes from public, anon, authenticated;
grant select on public.streak_freezes to authenticated;
drop policy if exists "members see freezes" on public.streak_freezes;
create policy "members see freezes" on public.streak_freezes for select to authenticated
    using (public.is_conversation_member(conversation_id));

-- La série, jours gelés compris, sans contrôle d'appartenance (pour la base elle-même).
create or replace function public.streak_days(conv uuid)
returns int language sql stable security definer set search_path = '' as $$
    with days as (
        select (m.created_at at time zone 'UTC')::date as d
        from public.messages m
        where m.conversation_id = conv
        group by 1
        having count(distinct m.sender_id) >= 2
        union
        select f.day from public.streak_freezes f where f.conversation_id = conv
    ),
    ranked as (
        select d, d + (row_number() over (order by d desc))::int - 1 as anchor from days
    )
    select case
        when (select max(d) from days) is null
          or (select max(d) from days) < (now() at time zone 'UTC')::date - 1 then 0
        else (select count(*)::int from ranked where anchor = (select max(d) from days))
    end;
$$;
revoke execute on function public.streak_days(uuid) from public, anon, authenticated;

create or replace function public.conversation_streak(conv uuid)
returns int language sql stable security definer set search_path = '' as $$
    select case when public.is_conversation_member(conv) then public.streak_days(conv) end;
$$;
revoke execute on function public.conversation_streak(uuid) from public, anon;
grant execute on function public.conversation_streak(uuid) to authenticated;

create or replace function public.freezes_allowance(uid uuid)
returns int language sql stable security definer set search_path = '' as $$
    select case when public.is_plus(uid) then public.app_limit('plus_freezes', 3)
                else public.app_limit('free_freezes', 1) end;
$$;
revoke execute on function public.freezes_allowance(uuid) from public, anon, authenticated;

-- Gels restants ce mois-ci (mois UTC).
create or replace function public.freezes_left()
returns int language sql stable security definer set search_path = '' as $$
    select case when auth.uid() is null then 0 else greatest(0,
        public.freezes_allowance(auth.uid()) - (
            select count(*)::int from public.streak_freezes f
            where f.user_id = auth.uid()
              and f.day >= date_trunc('month', now() at time zone 'UTC')::date
        )) end;
$$;
revoke execute on function public.freezes_left() from public, anon;
grant execute on function public.freezes_left() to authenticated;

-- Geler aujourd'hui (UTC) : la série doit tenir encore, et aujourd'hui ne pas être déjà acquis.
-- Renvoie les gels restants. Geler deux fois le même jour ne coûte qu'un gel.
create or replace function public.use_streak_freeze(conv uuid)
returns int language plpgsql security definer set search_path = '' as $$
declare
    today date := (now() at time zone 'UTC')::date;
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
    -- Un appel à la fois par personne, pour ne pas dépasser le compte en tapant deux fois.
    perform pg_advisory_xact_lock(hashtext('streak_freeze:' || auth.uid()));
    if public.freezes_left() <= 0 then
        raise exception 'no freezes left';
    end if;
    insert into public.streak_freezes (conversation_id, day, user_id) values (conv, today, auth.uid())
    on conflict do nothing;
    return public.freezes_left();
end;
$$;
revoke execute on function public.use_streak_freeze(uuid) from public, anon;
grant execute on function public.use_streak_freeze(uuid) to authenticated;

---------------------------------------------------------------------------
-- 4. Mode voyage : le profil remonte dans la ville où l'on part (Plus)
---------------------------------------------------------------------------
-- Ces colonnes ne sont ni lisibles ni modifiables directement : seul set_travel les écrit.
alter table public.profiles
    add column if not exists travel_city text check (travel_city is null or char_length(travel_city) between 1 and 80),
    add column if not exists travel_arrives date;

-- Le voyage compte de 7 jours avant l'arrivée à 14 jours après.
create or replace function public.travel_active(arrives date)
returns boolean language sql stable set search_path = '' as $$
    select arrives is not null and (now() at time zone 'UTC')::date between arrives - 7 and arrives + 14;
$$;
revoke execute on function public.travel_active(date) from public, anon, authenticated;

create or replace function public.set_travel(city text, arrives date)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'not signed in';
    end if;
    if city is null or char_length(btrim(city)) = 0 then
        update public.profiles set travel_city = null, travel_arrives = null where id = auth.uid();
        return;
    end if;
    if not public.is_plus(auth.uid()) then
        raise exception 'plus required';
    end if;
    if arrives is null or arrives < (now() at time zone 'UTC')::date - 14
       or arrives > (now() at time zone 'UTC')::date + 365 then
        raise exception 'invalid date';
    end if;
    update public.profiles set travel_city = left(btrim(set_travel.city), 80), travel_arrives = set_travel.arrives
    where id = auth.uid();
end;
$$;
revoke execute on function public.set_travel(text, date) from public, anon;
grant execute on function public.set_travel(text, date) to authenticated;

create or replace function public.my_travel()
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object('city', p.travel_city, 'arrives', p.travel_arrives)
    from public.profiles p where p.id = auth.uid();
$$;
revoke execute on function public.my_travel() from public, anon;
grant execute on function public.my_travel() to authenticated;

-- Combien de partenaires possibles (même paire de langues) vivent dans cette ville.
-- Seules les personnes qui montrent leur ville comptent.
create or replace function public.travel_partners(city text)
returns int language sql stable security definer set search_path = '' as $$
    select count(distinct p.id)::int
    from public.profiles me
    join public.profiles p on p.id <> me.id and p.show_city
         and lower(btrim(p.city)) = lower(btrim(travel_partners.city))
    join public.user_languages their_native
      on their_native.user_id = p.id and their_native.is_native
     and their_native.language_code in (
         select l.language_code from public.user_languages l where l.user_id = me.id and not l.is_native)
    join public.user_languages their_learning
      on their_learning.user_id = p.id and not their_learning.is_native
     and their_learning.language_code in (
         select l.language_code from public.user_languages l where l.user_id = me.id and l.is_native)
    where me.id = auth.uid()
      and char_length(btrim(coalesce(travel_partners.city, ''))) > 0
      and not exists (
          select 1 from public.blocks b
          where (b.blocker_id = me.id and b.blocked_id = p.id)
             or (b.blocker_id = p.id and b.blocked_id = me.id)
      );
$$;
revoke execute on function public.travel_partners(text) from public, anon;
grant execute on function public.travel_partners(text) to authenticated;

-- Les suggestions mettent en tête les voyageurs : ceux qui arrivent dans ma ville,
-- et, quand je pars, les gens de ma destination. Le reste ne change pas.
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
    order by c.travel_match desc, cardinality(c.common_interests) desc, c.last_seen_at desc
    limit least(greatest(coalesce(max_results, 50), 1), 100);
$$;
revoke execute on function public.partner_suggestions(int) from public, anon;
grant execute on function public.partner_suggestions(int) to authenticated;

---------------------------------------------------------------------------
-- 5. L'état Plus lu par l'app
---------------------------------------------------------------------------
-- Ce que l'app affiche : formule, dates, numéro de membre, partenaire Duo.
create or replace function public.my_plus()
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'active', public.is_plus(auth.uid()),
        'plan', s.plan,
        'platform', s.platform,
        'status', s.status,
        'trial_ends_at', s.trial_ends_at,
        'renews_at', case when s.renews then s.expires_at end,
        'expires_at', s.expires_at,
        'renewal_price', s.renewal_price,
        'paused_until', s.paused_until,
        'cancelled', s.status = 'cancelled' or (s.platform in ('ios', 'android') and not s.renews),
        'member_since', s.member_since,
        'member_number', s.member_number,
        'duo_partner_id', (select d.user_id from public.subscriptions d where d.duo_owner_id = auth.uid() limit 1),
        'freezes_left', public.freezes_left()
    )
    from (select 1) one
    left join public.subscriptions s on s.user_id = auth.uid();
$$;

revoke execute on function public.my_plus() from public, anon;
grant execute on function public.my_plus() to authenticated;
