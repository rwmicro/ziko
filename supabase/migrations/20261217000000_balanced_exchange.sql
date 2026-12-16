-- L'échange à parts égales : tout ce qui se compte est compté ici, sans IA.
-- À exécuter après 20261216000000_golden_slot.sql. Le fichier peut être relancé sans erreur.
--
--   - call_plan : le minuteur moitié-moitié d'un appel (durée réservée, langue de chaque moitié),
--     identique sur les deux téléphones ; « +2 min » et « Passer maintenant » passent ensuite par LiveKit ;
--   - record_call_speech : le temps parlé dans chaque langue, envoyé par chaque téléphone à la fin
--     (« speech » : mesuré par la transcription ; « timer » : d'après le minuteur, sans sous-titres) ;
--   - duo_balance_stats : corrections données et reçues (discussion et Fil) et minutes par langue ;
--   - balance_nudges : le petit mot de la semaine (écrit par la fonction « balance-nudge ») ;
--   - set_next_call_first : « Laisse-lui la première moitié » règle le prochain appel du duo.

---------------------------------------------------------------------------
-- 1. Le minuteur moitié-moitié
---------------------------------------------------------------------------
create table if not exists public.next_call_first (
    conversation_id uuid primary key references public.conversations (id) on delete cascade,
    language text not null check (language ~ '^[a-z]{2,3}$'),
    set_by uuid references public.profiles (id) on delete set null,
    -- L'appel qui l'a utilisée : les deux téléphones de cet appel lisent la même réponse.
    call_id uuid references public.calls (id) on delete set null,
    created_at timestamptz not null default now()
);
alter table public.next_call_first enable row level security;
revoke all on public.next_call_first from public, anon, authenticated;

-- Durée par défaut d'un appel non réservé.
create or replace function public.default_call_minutes()
returns int language sql immutable set search_path = '' as $$ select 20 $$;

create or replace function public.learning_language_of(p_user uuid)
returns text language sql stable security definer set search_path = '' as $$
    select l.language_code from public.user_languages l
    where l.user_id = p_user and not l.is_native
    order by l.level desc nulls last, l.language_code limit 1;
$$;

create or replace function public.native_language_of(p_user uuid)
returns text language sql stable security definer set search_path = '' as $$
    select l.language_code from public.user_languages l
    where l.user_id = p_user and l.is_native
    order by l.language_code limit 1;
$$;
revoke execute on function public.learning_language_of(uuid) from public, anon, authenticated;
revoke execute on function public.native_language_of(uuid) from public, anon, authenticated;

-- { answered_at, minutes, first, second } : même résultat pour les deux personnes de l'appel.
create or replace function public.call_plan(p_call uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    c record;
    v_minutes int;
    v_first text;
    v_second text;
    v_pref record;
    v_swap text;
begin
    select x.id, x.conversation_id, x.caller_id, x.callee_id, x.answered_at, x.created_at into c
    from public.calls x where x.id = p_call;
    if c.id is null or auth.uid() is null or auth.uid() not in (c.caller_id, c.callee_id) then
        return null;
    end if;

    -- La durée réservée : celle de la proposition d'appel acceptée qui tombe maintenant.
    select least(greatest(coalesce(nullif(public.safe_jsonb(m.body) ->> 'minutes', '')::int,
                                   public.default_call_minutes()), 4), 120)
      into v_minutes
    from public.messages m
    where m.conversation_id = c.conversation_id and m.kind = 'call_proposal'
      and m.created_at > now() - interval '30 days'
      and public.safe_jsonb(m.body) ? 'accepted_at'
      and coalesce(c.answered_at, c.created_at)
          between public.safe_timestamptz(public.safe_jsonb(m.body) ->> 'accepted_at') - interval '15 minutes'
              and public.safe_timestamptz(public.safe_jsonb(m.body) ->> 'accepted_at') + interval '2 hours'
    order by m.created_at desc limit 1;
    v_minutes := coalesce(v_minutes, public.default_call_minutes());

    -- D'abord la langue qu'apprend celui qui appelle, puis celle qu'apprend l'autre.
    v_first := coalesce(public.learning_language_of(c.caller_id), public.native_language_of(c.callee_id));
    v_second := coalesce(public.learning_language_of(c.callee_id), public.native_language_of(c.caller_id));
    if v_second is null or v_second = v_first then
        v_second := coalesce(public.native_language_of(c.caller_id), v_second);
    end if;

    -- « Laisse-lui la première moitié » : la langue demandée passe devant, pour cet appel seulement.
    select * into v_pref from public.next_call_first n
    where n.conversation_id = c.conversation_id and (n.call_id is null or n.call_id = p_call);
    if found then
        update public.next_call_first set call_id = p_call
        where conversation_id = c.conversation_id and call_id is null;
        if v_pref.language = v_second then
            v_swap := v_first;
            v_first := v_second;
            v_second := v_swap;
        end if;
    end if;

    return jsonb_build_object(
        'answered_at', c.answered_at,
        'minutes', v_minutes,
        'first', v_first,
        'second', v_second
    );
end;
$$;
revoke execute on function public.call_plan(uuid) from public, anon;
grant execute on function public.call_plan(uuid) to authenticated;

create or replace function public.set_next_call_first(p_conv uuid, p_language text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if p_language !~ '^[a-z]{2,3}$' then
        raise exception 'invalid language';
    end if;
    if not exists (select 1 from public.conversation_members m
                   where m.conversation_id = p_conv and m.user_id = auth.uid()) then
        raise exception 'not a member';
    end if;
    insert into public.next_call_first (conversation_id, language, set_by, call_id, created_at)
    values (p_conv, p_language, auth.uid(), null, now())
    on conflict (conversation_id) do update
        set language = excluded.language, set_by = excluded.set_by, call_id = null, created_at = now();
end;
$$;
revoke execute on function public.set_next_call_first(uuid, text) from public, anon;
grant execute on function public.set_next_call_first(uuid, text) to authenticated;

---------------------------------------------------------------------------
-- 2. Le temps parlé dans chaque langue
---------------------------------------------------------------------------
create table if not exists public.call_language_time (
    call_id uuid not null references public.calls (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    language text not null check (language ~ '^[a-z]{2,3}$'),
    source text not null check (source in ('speech', 'timer')),
    seconds int not null check (seconds between 0 and 14400),
    primary key (call_id, user_id, language, source)
);
alter table public.call_language_time enable row level security;
revoke all on public.call_language_time from public, anon, authenticated;

-- p_seconds : { "fr": 312, "id": 540 }. Renvoyer le même appel remplace les chiffres.
create or replace function public.record_call_speech(p_call uuid, p_seconds jsonb, p_source text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    k text;
    v jsonb;
begin
    if p_source not in ('speech', 'timer') or jsonb_typeof(p_seconds) <> 'object' then
        raise exception 'invalid input';
    end if;
    if not exists (select 1 from public.calls c
                   where c.id = p_call and auth.uid() in (c.caller_id, c.callee_id) and c.answered_at is not null) then
        raise exception 'call unavailable';
    end if;
    for k, v in select * from jsonb_each(p_seconds) loop
        continue when k !~ '^[a-z]{2,3}$' or jsonb_typeof(v) <> 'number';
        insert into public.call_language_time (call_id, user_id, language, source, seconds)
        values (p_call, auth.uid(), k, p_source, least(greatest((v #>> '{}')::numeric, 0), 14400)::int)
        on conflict (call_id, user_id, language, source) do update set seconds = excluded.seconds;
    end loop;
end;
$$;
revoke execute on function public.record_call_speech(uuid, jsonb, text) from public, anon;
grant execute on function public.record_call_speech(uuid, jsonb, text) to authenticated;

---------------------------------------------------------------------------
-- 3. Les chiffres d'un duo sur une période
---------------------------------------------------------------------------
-- Par duo : corrections données par chacun (discussion + Fil) et minutes d'appel par langue.
-- Minutes : la transcription si l'un des deux l'a mesurée (somme des deux voix), sinon le minuteur.
create or replace function public.duo_balance_stats(p_since timestamptz, p_until timestamptz, p_conv uuid default null)
returns table (
    conversation_id uuid,
    user_a uuid,
    user_b uuid,
    a_given int,
    b_given int,
    minutes jsonb
) language sql stable security definer set search_path = '' as $$
    with duos as (
        select c.id as conv, min(m.user_id::text)::uuid as a, max(m.user_id::text)::uuid as b
        from public.conversations c
        join public.conversation_members m on m.conversation_id = c.id
        where c.status = 'accepted' and (p_conv is null or c.id = p_conv)
        group by c.id
        having count(*) = 2
    ),
    chat as (
        select x.conversation_id as conv, x.sender_id as giver, count(*)::int as n
        from public.messages x
        join duos d on d.conv = x.conversation_id
        where x.kind = 'correction' and x.created_at >= p_since and x.created_at < p_until
        group by 1, 2
    ),
    feed as (
        select d.conv, pc.author_id as giver, count(*)::int as n
        from public.post_corrections pc
        join public.posts p on p.id = pc.post_id
        join duos d on (pc.author_id = d.a and p.author_id = d.b) or (pc.author_id = d.b and p.author_id = d.a)
        where pc.created_at >= p_since and pc.created_at < p_until
        group by 1, 2
    ),
    given as (
        select conv, giver, sum(n)::int as n from (select * from chat union all select * from feed) g group by 1, 2
    ),
    per_lang as (
        select t.call_id, k.conversation_id as conv, t.language,
               coalesce(sum(t.seconds) filter (where t.source = 'speech'), 0) as speech,
               coalesce(max(t.seconds) filter (where t.source = 'timer'), 0) as timer
        from public.call_language_time t
        join public.calls k on k.id = t.call_id
        join duos d on d.conv = k.conversation_id
        where k.created_at >= p_since and k.created_at < p_until
        group by 1, 2, 3
    ),
    per_call as (
        select call_id, bool_or(speech > 0) as has_speech from per_lang group by 1
    ),
    mins as (
        select l.conv, l.language,
               round(sum(case when pc.has_speech then l.speech else l.timer end) / 60.0)::int as m
        from per_lang l join per_call pc using (call_id)
        group by 1, 2
    )
    select d.conv, d.a, d.b,
           coalesce((select g.n from given g where g.conv = d.conv and g.giver = d.a), 0),
           coalesce((select g.n from given g where g.conv = d.conv and g.giver = d.b), 0),
           coalesce((select jsonb_object_agg(x.language, x.m) from mins x where x.conv = d.conv), '{}'::jsonb)
    from duos d;
$$;
revoke execute on function public.duo_balance_stats(timestamptz, timestamptz, uuid) from public, anon, authenticated;

-- Pour l'app : les chiffres de mon duo depuis le début du mois.
create or replace function public.my_duo_balance(p_conv uuid)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
    s record;
begin
    if not exists (select 1 from public.conversation_members m
                   where m.conversation_id = p_conv and m.user_id = auth.uid()) then
        return null;
    end if;
    select * into s from public.duo_balance_stats(date_trunc('month', now()), now(), p_conv);
    if s.conversation_id is null then
        return null;
    end if;
    return jsonb_build_object(
        'given', case when s.user_a = auth.uid() then s.a_given else s.b_given end,
        'received', case when s.user_a = auth.uid() then s.b_given else s.a_given end,
        'minutes', s.minutes
    );
end;
$$;
revoke execute on function public.my_duo_balance(uuid) from public, anon;
grant execute on function public.my_duo_balance(uuid) to authenticated;

---------------------------------------------------------------------------
-- 4. Le petit mot de la semaine
---------------------------------------------------------------------------
create table if not exists public.balance_nudges (
    id uuid primary key default gen_random_uuid(),
    conversation_id uuid not null references public.conversations (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    week_start date not null,
    title text not null check (char_length(title) <= 120),
    body text not null check (char_length(body) <= 400),
    action text check (action in ('corriger', 'laisser_moitie', 'proposer_appel')),
    -- La langue à mettre en premier si action = laisser_moitie (celle qu'apprend le partenaire).
    first_language text check (first_language ~ '^[a-z]{2,3}$'),
    created_at timestamptz not null default now(),
    dismissed_at timestamptz,
    unique (conversation_id, user_id, week_start)
);
alter table public.balance_nudges enable row level security;
revoke all on public.balance_nudges from public, anon, authenticated;
grant select, insert on public.balance_nudges to service_role;

create or replace function public.my_balance_nudge(p_conv uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object('id', n.id, 'title', n.title, 'body', n.body, 'action', n.action,
                              'first_language', n.first_language)
    from public.balance_nudges n
    where n.conversation_id = p_conv and n.user_id = auth.uid()
      and n.dismissed_at is null and n.created_at > now() - interval '8 days'
    order by n.created_at desc limit 1;
$$;
revoke execute on function public.my_balance_nudge(uuid) from public, anon;
grant execute on function public.my_balance_nudge(uuid) to authenticated;

create or replace function public.dismiss_balance_nudge(p_id uuid)
returns void language sql security definer set search_path = '' as $$
    update public.balance_nudges set dismissed_at = now() where id = p_id and user_id = auth.uid();
$$;
revoke execute on function public.dismiss_balance_nudge(uuid) from public, anon;
grant execute on function public.dismiss_balance_nudge(uuid) to authenticated;

-- Chaque lundi matin : la fonction « balance-nudge » calcule et écrit les mots.
create or replace function public.run_balance_nudges()
returns void language sql security definer set search_path = '' as $$
    delete from public.balance_nudges where created_at < now() - interval '60 days';
    select public.call_edge_function('balance-nudge');
$$;
revoke execute on function public.run_balance_nudges() from public, anon, authenticated;

do $$
begin
    perform cron.schedule('kiko-balance-nudges', '0 8 * * 1', 'select public.run_balance_nudges()');
exception when others then
    raise notice 'pg_cron indisponible (base locale ?) : %', sqlerrm;
end;
$$;
