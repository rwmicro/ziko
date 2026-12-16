-- Salons : des salles audio en direct (exploration design/explorations/salons.html).
--
-- Une personne anime (abonnement Plus obligatoire), six personnes au plus sont sur scène,
-- les autres écoutent et lèvent la main. Trois sortes : cours, culture, conversation.
-- Le son passe par LiveKit (salle « salon-<id> », jetons de la fonction Edge « salon-token ») ;
-- les sous-titres viennent de l'agent LiveKit « salon-captions » (voir livekit/salon-captions).
-- Rien n'est enregistré : il reste le bilan (temps d'écoute et sur scène) et les mots épinglés.
--
-- 1. Tables
-- 2. Règles et ménage
-- 3. Ce que voit l'app (liste, salle, bilan)
-- 4. Ce que fait l'app (ouvrir, entrer, main levée, scène, épingles, rappels, suivre)
-- 5. Notifications (salon qui commence, rappel 10 min avant)
-- 6. Côté fonction Edge (service_role)
-- 7. Droits et tâches planifiées

---------------------------------------------------------------------------
-- 1. Tables
---------------------------------------------------------------------------
create table if not exists public.salons (
    id uuid primary key default gen_random_uuid(),
    host_id uuid not null references public.profiles (id) on delete cascade,
    kind text not null check (kind in ('lesson', 'culture', 'conversation')),
    title text not null check (char_length(btrim(title)) between 3 and 80),
    language text not null check (language ~ '^[a-z]{2}$'),
    -- Le niveau conseillé (« B1 et plus ») ; null : tous niveaux.
    level text check (level in ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    captions boolean not null default true,
    starts_at timestamptz not null default now(),
    started_at timestamptz,
    ended_at timestamptz,
    created_at timestamptz not null default now()
);
create index if not exists salons_open_idx on public.salons (starts_at) where ended_at is null;
create index if not exists salons_host_idx on public.salons (host_id, created_at desc);

-- Une ligne par personne passée dans le salon. Présente tant que l'app interroge la salle
-- (last_seen_at récent) et qu'elle n'est pas partie (left_at).
create table if not exists public.salon_members (
    salon_id uuid not null references public.salons (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    role text not null default 'listener' check (role in ('host', 'speaker', 'listener')),
    hand_raised_at timestamptz,
    invited_at timestamptz,
    removed boolean not null default false,
    joined_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now(),
    left_at timestamptz,
    listened_seconds int not null default 0,
    stage_seconds int not null default 0,
    primary key (salon_id, user_id)
);
create index if not exists salon_members_user_idx on public.salon_members (user_id);

create table if not exists public.salon_pins (
    id bigint generated always as identity primary key,
    salon_id uuid not null references public.salons (id) on delete cascade,
    term text not null check (char_length(btrim(term)) between 1 and 60),
    meaning text check (meaning is null or char_length(meaning) <= 120),
    created_at timestamptz not null default now()
);
create index if not exists salon_pins_salon_idx on public.salon_pins (salon_id, id desc);

create table if not exists public.salon_reminders (
    salon_id uuid not null references public.salons (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (salon_id, user_id)
);

create table if not exists public.salon_follows (
    follower_id uuid not null references public.profiles (id) on delete cascade,
    host_id uuid not null references public.profiles (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (follower_id, host_id),
    check (follower_id <> host_id)
);
create index if not exists salon_follows_host_idx on public.salon_follows (host_id);

-- Tout passe par les fonctions ci-dessous : aucun accès direct aux tables.
do $$
declare
    t text;
begin
    foreach t in array array['salons', 'salon_members', 'salon_pins', 'salon_reminders', 'salon_follows'] loop
        execute format('alter table public.%I enable row level security', t);
        execute format('revoke all on public.%I from public, anon, authenticated', t);
    end loop;
end;
$$;

-- Le carnet accepte les mots venus d'un salon (mot épinglé par l'animateur).
do $$
declare
    c text;
begin
    for c in select con.conname from pg_constraint con
              where con.conrelid = 'public.notebook_entries'::regclass and con.contype = 'c'
                and pg_get_constraintdef(con.oid) like '%''manual''%' loop
        execute format('alter table public.notebook_entries drop constraint %I', c);
    end loop;
end;
$$;
alter table public.notebook_entries add constraint notebook_entries_source_check
    check (source in ('correction', 'call', 'note', 'post', 'manual', 'salon'));

---------------------------------------------------------------------------
-- 2. Règles et ménage
---------------------------------------------------------------------------
-- Six personnes sur scène au plus (animateur compris), deux cents dans la salle.
create or replace function public.salon_stage_max()
returns int language sql immutable set search_path = '' as $$ select 6 $$;

create or replace function public.salon_audience_max()
returns int language sql immutable set search_path = '' as $$ select 200 $$;

-- L'app interroge la salle toutes les 2 à 3 secondes : au-delà de 45 s sans nouvelle, on n'y est plus.
create or replace function public.salon_member_present(m public.salon_members)
returns boolean language sql stable set search_path = '' as $$
    select m.left_at is null and not m.removed and m.last_seen_at > now() - interval '45 seconds';
$$;

-- Ferme les salons abandonnés : animateur parti depuis 2 min, salon prévu jamais commencé
-- (30 min après l'heure), ou ouvert depuis plus de 4 h.
create or replace function public.expire_salons()
returns void language sql security definer set search_path = '' as $$
    update public.salons s set ended_at = now()
     where s.ended_at is null
       and (
           (s.started_at is not null and s.started_at < now() - interval '2 minutes'
            and not exists (select 1 from public.salon_members m
                             where m.salon_id = s.id and m.user_id = s.host_id
                               and m.left_at is null and m.last_seen_at > now() - interval '2 minutes'))
           or (s.started_at is null and s.starts_at < now() - interval '30 minutes')
           or (s.started_at is not null and s.started_at < now() - interval '4 hours')
       );
$$;

-- Ajoute le temps passé depuis la dernière nouvelle (au plus une minute : une app en pause ne compte pas).
create or replace function public.salon_tick(p_salon uuid, p_user uuid)
returns void language sql security definer set search_path = '' as $$
    update public.salon_members m
       set listened_seconds = m.listened_seconds + d.secs,
           stage_seconds = m.stage_seconds + case when m.role in ('host', 'speaker') then d.secs else 0 end,
           last_seen_at = now()
      from (select least(greatest(extract(epoch from now() - x.last_seen_at), 0), 60)::int as secs
              from public.salon_members x where x.salon_id = p_salon and x.user_id = p_user) d
     where m.salon_id = p_salon and m.user_id = p_user and m.left_at is null and not m.removed;
$$;

-- Le salon que cette personne peut voir : pas fini, et pas animé par quelqu'un avec qui il y a un blocage.
create or replace function public.salon_visible(p_salon uuid, p_user uuid)
returns public.salons language sql stable security definer set search_path = '' as $$
    select s.* from public.salons s
     where s.id = p_salon and not public.is_blocked_between(s.host_id, p_user);
$$;

create or replace function public.salon_stage_count(p_salon uuid)
returns int language sql stable security definer set search_path = '' as $$
    select count(*)::int from public.salon_members m
     where m.salon_id = p_salon and public.salon_member_present(m)
       and (m.role in ('host', 'speaker') or m.invited_at > now() - interval '2 minutes');
$$;

create or replace function public.salon_member_json(m public.salon_members)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'id', m.user_id, 'name', p.first_name, 'avatar_path', p.avatar_path,
        'city', case when p.show_city then p.city end,
        'role', m.role, 'hand_raised_at', m.hand_raised_at, 'invited', m.invited_at is not null
    )
    from public.profiles p where p.id = m.user_id;
$$;

---------------------------------------------------------------------------
-- 3. Ce que voit l'app
---------------------------------------------------------------------------
-- Les salons en direct (les plus écoutés d'abord), puis ceux des 14 prochains jours.
create or replace function public.salons_list()
returns table (
    id uuid,
    kind text,
    title text,
    language text,
    level text,
    captions boolean,
    starts_at timestamptz,
    live boolean,
    host_id uuid,
    host_name text,
    host_avatar_path text,
    listeners int,
    faces jsonb,
    reminded boolean,
    mine boolean
)
language plpgsql security definer set search_path = '' as $$
begin
    perform public.expire_salons();
    return query
    select s.id, s.kind, s.title, s.language, s.level, s.captions, s.starts_at,
           s.started_at is not null,
           s.host_id, p.first_name, p.avatar_path,
           (select count(*)::int from public.salon_members m where m.salon_id = s.id and public.salon_member_present(m)),
           coalesce((select jsonb_agg(f.j) from (
               select jsonb_build_object('id', m.user_id, 'name', q.first_name, 'avatar_path', q.avatar_path) j
                 from public.salon_members m join public.profiles q on q.id = m.user_id
                where m.salon_id = s.id and public.salon_member_present(m) and m.role in ('host', 'speaker')
                order by (m.role = 'host') desc, m.joined_at
                limit 3) f), '[]'::jsonb),
           exists (select 1 from public.salon_reminders r where r.salon_id = s.id and r.user_id = auth.uid()),
           s.host_id = auth.uid()
      from public.salons s
      join public.profiles p on p.id = s.host_id
     where s.ended_at is null
       and s.starts_at < now() + interval '14 days'
       and not public.is_blocked_between(s.host_id, auth.uid())
       and not exists (select 1 from public.salon_members x
                        where x.salon_id = s.id and x.user_id = auth.uid() and x.removed)
     order by (s.started_at is not null) desc, 12 desc, s.starts_at
     limit 60;
end;
$$;

-- La salle, vue par la personne connectée : appelée toutes les 2 à 3 secondes pendant l'écoute.
-- Compte aussi le temps passé (salon_tick).
create or replace function public.salon_poll(p_salon uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    s public.salons;
    mine public.salon_members;
begin
    perform public.expire_salons();
    s := public.salon_visible(p_salon, me);
    if s.id is null then
        raise exception 'salon_unavailable';
    end if;
    perform public.salon_tick(p_salon, me);
    select * into mine from public.salon_members m where m.salon_id = p_salon and m.user_id = me;
    -- Une invitation sans réponse au bout de 2 minutes tombe.
    if mine.invited_at is not null and mine.invited_at < now() - interval '2 minutes' then
        update public.salon_members m set invited_at = null where m.salon_id = p_salon and m.user_id = me;
        mine.invited_at := null;
    end if;
    return jsonb_build_object(
        'salon', jsonb_build_object(
            'id', s.id, 'kind', s.kind, 'title', s.title, 'language', s.language, 'level', s.level,
            'captions', s.captions, 'starts_at', s.starts_at, 'started_at', s.started_at, 'ended_at', s.ended_at,
            'host_id', s.host_id),
        'me', jsonb_build_object(
            'id', me,
            'role', coalesce(mine.role, 'listener'),
            'hand_raised', mine.hand_raised_at is not null,
            'invited', mine.invited_at is not null,
            'removed', coalesce(mine.removed, false),
            'present', mine.user_id is not null and mine.left_at is null and not mine.removed),
        'members', coalesce((
            select jsonb_agg(public.salon_member_json(m)
                             order by (m.role = 'host') desc, (m.role = 'speaker') desc, m.joined_at)
              from (select * from public.salon_members m
                     where m.salon_id = p_salon and public.salon_member_present(m)
                     order by (m.role = 'host') desc, (m.role = 'speaker') desc,
                              m.hand_raised_at nulls last, m.joined_at
                     limit 80) m), '[]'::jsonb),
        'listeners', (select count(*) from public.salon_members m
                       where m.salon_id = p_salon and public.salon_member_present(m)),
        'pins', coalesce((
            select jsonb_agg(jsonb_build_object('id', x.id, 'term', x.term, 'meaning', x.meaning) order by x.id desc)
              from (select * from public.salon_pins x where x.salon_id = p_salon order by x.id desc limit 10) x),
            '[]'::jsonb)
    );
end;
$$;

-- Le bilan d'un salon pour la personne connectée (maquette « Salon terminé »).
create or replace function public.salon_recap(p_salon uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    s public.salons;
    mine public.salon_members;
begin
    s := public.salon_visible(p_salon, me);
    select * into mine from public.salon_members m where m.salon_id = p_salon and m.user_id = me;
    if s.id is null or mine.user_id is null then
        raise exception 'salon_unavailable';
    end if;
    return jsonb_build_object(
        'id', s.id, 'title', s.title, 'kind', s.kind, 'language', s.language,
        'host_id', s.host_id,
        'host_name', (select p.first_name from public.profiles p where p.id = s.host_id),
        'host_avatar_path', (select p.avatar_path from public.profiles p where p.id = s.host_id),
        'listened_seconds', mine.listened_seconds,
        'stage_seconds', mine.stage_seconds,
        'following', exists (select 1 from public.salon_follows f where f.follower_id = me and f.host_id = s.host_id),
        'next_starts_at', (select min(n.starts_at) from public.salons n
                            where n.host_id = s.host_id and n.id <> s.id and n.ended_at is null
                              and n.started_at is null and n.starts_at > now()),
        'pins', coalesce((select jsonb_agg(jsonb_build_object('id', x.id, 'term', x.term, 'meaning', x.meaning)
                                           order by x.id)
                            from public.salon_pins x where x.salon_id = p_salon), '[]'::jsonb)
    );
end;
$$;

---------------------------------------------------------------------------
-- 4. Ce que fait l'app
---------------------------------------------------------------------------
-- Ouvrir un salon, tout de suite (p_starts_at null) ou plus tard. Réservé à l'abonnement Plus.
create or replace function public.open_salon(
    p_kind text, p_title text, p_language text, p_level text default null,
    p_starts_at timestamptz default null, p_captions boolean default true
)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    now_live boolean := p_starts_at is null or p_starts_at <= now() + interval '1 minute';
    new_id uuid;
begin
    if me is null then
        raise exception 'not_signed_in';
    end if;
    if not public.is_plus(me) then
        raise exception 'plus_required';
    end if;
    perform public.expire_salons();
    if p_kind not in ('lesson', 'culture', 'conversation')
       or char_length(btrim(coalesce(p_title, ''))) not between 3 and 80
       or coalesce(p_language, '') !~ '^[a-z]{2}$'
       or (p_level is not null and p_level not in ('A1', 'A2', 'B1', 'B2', 'C1', 'C2'))
       or (not now_live and p_starts_at > now() + interval '30 days') then
        raise exception 'salon_invalid';
    end if;
    if (select count(*) from public.salons s where s.host_id = me and s.created_at > now() - interval '1 day') >= 10
       or (not now_live and (select count(*) from public.salons s
                              where s.host_id = me and s.ended_at is null and s.started_at is null) >= 3) then
        raise exception 'too_many_salons';
    end if;
    if now_live and exists (select 1 from public.salons s
                             where s.host_id = me and s.started_at is not null and s.ended_at is null) then
        raise exception 'salon_already_live';
    end if;
    insert into public.salons (host_id, kind, title, language, level, captions, starts_at, started_at)
    values (me, p_kind, btrim(p_title), p_language, p_level, coalesce(p_captions, true),
            case when now_live then now() else p_starts_at end,
            case when now_live then now() end)
    returning id into new_id;
    if now_live then
        insert into public.salon_members (salon_id, user_id, role) values (new_id, me, 'host');
        perform public.notify_salon_live(new_id);
    end if;
    return new_id;
end;
$$;

-- Commencer un salon prévu (au plus tôt 15 min avant l'heure).
create or replace function public.start_salon(p_salon uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    s public.salons;
begin
    perform public.expire_salons();
    select * into s from public.salons x where x.id = p_salon and x.host_id = me for update;
    if s.id is null or s.ended_at is not null then
        raise exception 'salon_unavailable';
    end if;
    if s.started_at is not null then
        return;
    end if;
    if s.starts_at > now() + interval '15 minutes' then
        raise exception 'salon_too_early';
    end if;
    if exists (select 1 from public.salons x
                where x.host_id = me and x.started_at is not null and x.ended_at is null) then
        raise exception 'salon_already_live';
    end if;
    update public.salons x set started_at = now() where x.id = p_salon;
    insert into public.salon_members (salon_id, user_id, role) values (p_salon, me, 'host')
    on conflict (salon_id, user_id) do update set role = 'host', left_at = null, last_seen_at = now();
    perform public.notify_salon_live(p_salon);
end;
$$;

-- Terminer (ou annuler, s'il n'a pas commencé) son salon.
create or replace function public.end_salon(p_salon uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.salon_tick(p_salon, auth.uid());
    update public.salons s set ended_at = now()
     where s.id = p_salon and s.host_id = auth.uid() and s.ended_at is null;
    if not found then
        raise exception 'salon_unavailable';
    end if;
end;
$$;

-- Entrer dans un salon en direct : toujours en écoute (l'animateur reprend sa place).
create or replace function public.join_salon(p_salon uuid)
returns text language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    s public.salons;
    mine public.salon_members;
    r text;
begin
    perform public.expire_salons();
    s := public.salon_visible(p_salon, me);
    if s.id is null then
        raise exception 'salon_unavailable';
    end if;
    if s.ended_at is not null then
        raise exception 'salon_over';
    end if;
    if s.started_at is null then
        raise exception 'salon_not_started';
    end if;
    select * into mine from public.salon_members m where m.salon_id = p_salon and m.user_id = me;
    if mine.removed then
        raise exception 'salon_removed';
    end if;
    if (mine.user_id is null or not public.salon_member_present(mine))
       and (select count(*) from public.salon_members m
             where m.salon_id = p_salon and public.salon_member_present(m)) >= public.salon_audience_max() then
        raise exception 'salon_full';
    end if;
    r := case when me = s.host_id then 'host' else 'listener' end;
    insert into public.salon_members (salon_id, user_id, role) values (p_salon, me, r)
    on conflict (salon_id, user_id) do update
        set role = excluded.role, left_at = null, last_seen_at = now(), hand_raised_at = null, invited_at = null;
    return r;
end;
$$;

-- Partir. L'animateur qui part termine le salon.
create or replace function public.leave_salon(p_salon uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
begin
    perform public.salon_tick(p_salon, me);
    update public.salon_members m
       set left_at = now(), role = case when m.role = 'host' then 'host' else 'listener' end,
           hand_raised_at = null, invited_at = null
     where m.salon_id = p_salon and m.user_id = me and m.left_at is null;
    update public.salons s set ended_at = now()
     where s.id = p_salon and s.host_id = me and s.ended_at is null and s.started_at is not null;
end;
$$;

create or replace function public.raise_hand(p_salon uuid, p_up boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    update public.salon_members m
       set hand_raised_at = case when p_up then coalesce(m.hand_raised_at, now()) end
     where m.salon_id = p_salon and m.user_id = auth.uid() and m.role = 'listener'
       and public.salon_member_present(m);
    if not found then
        raise exception 'salon_unavailable';
    end if;
end;
$$;

-- L'animateur invite quelqu'un de la salle à monter sur scène.
create or replace function public.invite_to_stage(p_salon uuid, p_user uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if not exists (select 1 from public.salons s
                    where s.id = p_salon and s.host_id = auth.uid() and s.ended_at is null) then
        raise exception 'salon_not_host';
    end if;
    if public.salon_stage_count(p_salon) >= public.salon_stage_max() then
        raise exception 'stage_full';
    end if;
    update public.salon_members m set invited_at = now(), hand_raised_at = null
     where m.salon_id = p_salon and m.user_id = p_user and m.role = 'listener'
       and public.salon_member_present(m);
    if not found then
        raise exception 'salon_member_gone';
    end if;
end;
$$;

-- Répondre à l'invitation. Retourne le rôle (speaker si on monte).
create or replace function public.answer_stage_invite(p_salon uuid, p_accept boolean)
returns text language plpgsql security definer set search_path = '' as $$
declare
    me uuid := auth.uid();
    mine public.salon_members;
begin
    select * into mine from public.salon_members m where m.salon_id = p_salon and m.user_id = me for update;
    if mine.user_id is null or mine.invited_at is null or mine.invited_at < now() - interval '2 minutes'
       or not public.salon_member_present(mine) then
        raise exception 'salon_invite_expired';
    end if;
    if p_accept then
        -- L'invitation compte déjà dans salon_stage_count : la place est gardée.
        update public.salon_members m set role = 'speaker', invited_at = null, hand_raised_at = null
         where m.salon_id = p_salon and m.user_id = me;
        return 'speaker';
    end if;
    update public.salon_members m set invited_at = null where m.salon_id = p_salon and m.user_id = me;
    return 'listener';
end;
$$;

-- Redescendre dans la salle : soi-même, ou quelqu'un que l'animateur fait redescendre.
create or replace function public.leave_stage(p_salon uuid, p_user uuid default null)
returns void language plpgsql security definer set search_path = '' as $$
declare
    target uuid := coalesce(p_user, auth.uid());
begin
    if target <> auth.uid() and not exists (select 1 from public.salons s
                                             where s.id = p_salon and s.host_id = auth.uid()) then
        raise exception 'salon_not_host';
    end if;
    update public.salon_members m set role = 'listener', invited_at = null
     where m.salon_id = p_salon and m.user_id = target and m.role = 'speaker';
end;
$$;

-- Retirer quelqu'un du salon (il ne peut plus y revenir).
create or replace function public.remove_from_salon(p_salon uuid, p_user uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if p_user = auth.uid() or not exists (select 1 from public.salons s
                                           where s.id = p_salon and s.host_id = auth.uid()) then
        raise exception 'salon_not_host';
    end if;
    update public.salon_members m
       set removed = true, left_at = coalesce(m.left_at, now()), role = 'listener',
           hand_raised_at = null, invited_at = null
     where m.salon_id = p_salon and m.user_id = p_user;
end;
$$;

-- L'animateur épingle un mot : il s'affiche chez tout le monde, et part au carnet d'un toucher.
create or replace function public.pin_salon_word(p_salon uuid, p_term text, p_meaning text default null)
returns bigint language plpgsql security definer set search_path = '' as $$
declare
    new_id bigint;
begin
    if not exists (select 1 from public.salons s
                    where s.id = p_salon and s.host_id = auth.uid()
                      and s.started_at is not null and s.ended_at is null) then
        raise exception 'salon_not_host';
    end if;
    if char_length(btrim(coalesce(p_term, ''))) not between 1 and 60
       or char_length(coalesce(p_meaning, '')) > 120 then
        raise exception 'salon_invalid';
    end if;
    if (select count(*) from public.salon_pins x where x.salon_id = p_salon) >= 30 then
        raise exception 'too_many_pins';
    end if;
    insert into public.salon_pins (salon_id, term, meaning)
    values (p_salon, btrim(p_term), nullif(btrim(coalesce(p_meaning, '')), ''))
    returning id into new_id;
    return new_id;
end;
$$;

-- « Me rappeler » : une notification 10 minutes avant, et quand le salon commence.
create or replace function public.set_salon_reminder(p_salon uuid, p_on boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare
    s public.salons;
begin
    s := public.salon_visible(p_salon, auth.uid());
    if s.id is null or s.ended_at is not null then
        raise exception 'salon_unavailable';
    end if;
    if p_on then
        insert into public.salon_reminders (salon_id, user_id) values (p_salon, auth.uid())
        on conflict do nothing;
    else
        delete from public.salon_reminders r where r.salon_id = p_salon and r.user_id = auth.uid();
    end if;
end;
$$;

-- Suivre un animateur : prévenu quand il ouvre un salon.
create or replace function public.follow_salon_host(p_host uuid, p_on boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if p_host = auth.uid() or public.is_blocked_between(p_host, auth.uid()) then
        raise exception 'salon_unavailable';
    end if;
    if p_on then
        insert into public.salon_follows (follower_id, host_id) values (auth.uid(), p_host)
        on conflict do nothing;
    else
        delete from public.salon_follows f where f.follower_id = auth.uid() and f.host_id = p_host;
    end if;
end;
$$;

---------------------------------------------------------------------------
-- 5. Notifications
---------------------------------------------------------------------------
-- Le salon commence : prévient les personnes qui suivent l'animateur et celles qui ont demandé un rappel.
create or replace function public.notify_salon_live(p_salon uuid)
returns void language sql security definer set search_path = '' as $$
    insert into public.push_outbox (user_id, kind, dedupe_key, payload)
    select u.user_id, 'salon_live', 'salon_live:' || s.id || ':' || u.user_id,
           jsonb_build_object('salon_id', s.id, 'title', s.title, 'host_name', p.first_name)
      from public.salons s
      join public.profiles p on p.id = s.host_id
      join (select f.follower_id as user_id from public.salon_follows f
             where f.host_id = (select host_id from public.salons where id = p_salon)
            union
            select r.user_id from public.salon_reminders r where r.salon_id = p_salon) u on true
     where s.id = p_salon and u.user_id <> s.host_id
       and not public.is_blocked_between(s.host_id, u.user_id)
    on conflict (dedupe_key) do nothing;
$$;

-- Chaque minute : rappel aux personnes inscrites, 10 minutes avant un salon prévu.
create or replace function public.queue_salon_reminders()
returns void language sql security definer set search_path = '' as $$
    insert into public.push_outbox (user_id, kind, dedupe_key, payload)
    select r.user_id, 'salon_soon', 'salon_soon:' || s.id || ':' || r.user_id,
           jsonb_build_object('salon_id', s.id, 'title', s.title, 'host_name', p.first_name, 'at', s.starts_at)
      from public.salons s
      join public.salon_reminders r on r.salon_id = s.id
      join public.profiles p on p.id = s.host_id
     where s.ended_at is null and s.started_at is null
       and s.starts_at between now() and now() + interval '10 minutes'
       and not public.is_blocked_between(s.host_id, r.user_id)
    on conflict (dedupe_key) do nothing;
$$;

-- Ménage : un salon fini depuis 30 jours disparaît, avec ses membres et ses épingles.
create or replace function public.purge_salons()
returns void language sql security definer set search_path = '' as $$
    select public.expire_salons();
    delete from public.salons where ended_at < now() - interval '30 days';
$$;

---------------------------------------------------------------------------
-- 6. Côté fonction Edge « salon-token » (service_role uniquement)
---------------------------------------------------------------------------
-- La salle LiveKit et les droits de cette personne, si elle est dans le salon en direct.
create or replace function public.salon_room_for(p_salon uuid, p_user uuid)
returns table (room text, can_publish boolean, captions boolean, language text)
language plpgsql security definer set search_path = '' as $$
begin
    perform public.expire_salons();
    return query
    select 'salon-' || s.id, m.role in ('host', 'speaker'), s.captions, s.language
      from public.salons s
      join public.salon_members m on m.salon_id = s.id and m.user_id = p_user
     where s.id = p_salon and s.started_at is not null and s.ended_at is null
       and m.left_at is null and not m.removed
       and not public.is_blocked_between(s.host_id, p_user);
end;
$$;

-- Ce que LiveKit doit appliquer à [p_user] après un changement de rôle : demandé par l'animateur,
-- ou par la personne elle-même (elle vient de monter sur scène). Rien pour les autres.
create or replace function public.salon_member_state(p_salon uuid, p_actor uuid, p_user uuid)
returns table (room text, can_publish boolean, removed boolean, ended boolean)
language sql stable security definer set search_path = '' as $$
    select 'salon-' || s.id, m.role in ('host', 'speaker') and m.left_at is null, m.removed, s.ended_at is not null
      from public.salons s
      join public.salon_members m on m.salon_id = s.id and m.user_id = p_user
     where s.id = p_salon and (p_actor = s.host_id or p_actor = p_user);
$$;

---------------------------------------------------------------------------
-- 7. Droits et tâches planifiées
---------------------------------------------------------------------------
do $$
declare
    f text;
begin
    foreach f in array array[
        'public.salons_list()', 'public.salon_poll(uuid)', 'public.salon_recap(uuid)',
        'public.open_salon(text, text, text, text, timestamptz, boolean)', 'public.start_salon(uuid)',
        'public.end_salon(uuid)', 'public.join_salon(uuid)', 'public.leave_salon(uuid)',
        'public.raise_hand(uuid, boolean)', 'public.invite_to_stage(uuid, uuid)',
        'public.answer_stage_invite(uuid, boolean)', 'public.leave_stage(uuid, uuid)',
        'public.remove_from_salon(uuid, uuid)', 'public.pin_salon_word(uuid, text, text)',
        'public.set_salon_reminder(uuid, boolean)', 'public.follow_salon_host(uuid, boolean)'
    ] loop
        execute format('revoke execute on function %s from public, anon', f);
        execute format('grant execute on function %s to authenticated', f);
    end loop;
    foreach f in array array[
        'public.salon_room_for(uuid, uuid)', 'public.salon_member_state(uuid, uuid, uuid)'
    ] loop
        execute format('revoke execute on function %s from public, anon, authenticated', f);
        execute format('grant execute on function %s to service_role', f);
    end loop;
    foreach f in array array[
        'public.expire_salons()', 'public.salon_tick(uuid, uuid)', 'public.salon_visible(uuid, uuid)',
        'public.salon_stage_count(uuid)', 'public.salon_member_json(public.salon_members)',
        'public.notify_salon_live(uuid)', 'public.queue_salon_reminders()', 'public.purge_salons()',
        'public.salon_member_present(public.salon_members)', 'public.salon_stage_max()',
        'public.salon_audience_max()'
    ] loop
        execute format('revoke execute on function %s from public, anon, authenticated', f);
    end loop;
end;
$$;

do $$
begin
    perform cron.schedule('kiko-salon-reminders', '* * * * *', 'select public.queue_salon_reminders()');
    perform cron.schedule('kiko-salons-cleanup', '57 3 * * *', 'select public.purge_salons()');
exception when others then
    raise notice 'pg_cron indisponible (base locale ?) : %', sqlerrm;
end;
$$;
