-- Tableau de bord d'administration (dépôt ziko-dashboard) : rôles de l'équipe, journal d'audit,
-- files de modération, sanctions, RGPD, contenu et réglages.
--
-- Principes :
--   - l'équipe se connecte avec un compte Supabase ordinaire, inscrit dans admin_members, ET avec la
--     double authentification (TOTP, jeton « aal2 »). Sans les deux, chaque fonction admin_* refuse ;
--   - le tableau de bord ne lit JAMAIS directement les tables de l'app (profils, messages) : il passe
--     par les fonctions admin_* ci-dessous, qui ne renvoient que ce dont l'écran a besoin ;
--   - toute écriture passe par une fonction qui inscrit l'action au journal d'audit dans la même
--     transaction. Le journal ne peut être ni modifié ni effacé (sauf la purge des 3 ans) ;
--   - trois rôles : admin (tout), moderator (files de modération, sanctions, recours), support
--     (lecture, réponses au support).
-- À exécuter après 20261122000000_calls.sql. Le fichier peut être relancé sans erreur.

---------------------------------------------------------------------------
-- 1. Équipe et rôles
---------------------------------------------------------------------------
do $$ begin
    create type public.admin_role as enum ('admin', 'moderator', 'support');
exception when duplicate_object then null; end $$;

create table if not exists public.admin_members (
    user_id uuid primary key references auth.users (id) on delete cascade,
    display_name text not null check (char_length(display_name) between 1 and 40),
    role public.admin_role not null,
    invited_by uuid references auth.users (id) on delete set null,
    created_at timestamptz not null default now()
);
alter table public.admin_members enable row level security;
revoke all on public.admin_members from public, anon, authenticated;

-- Rôle de la personne connectée, seulement si elle a passé la double authentification.
create or replace function public.admin_role()
returns public.admin_role language sql stable security definer set search_path = '' as $$
    select m.role from public.admin_members m
    where m.user_id = auth.uid()
      and coalesce(auth.jwt() ->> 'aal', '') = 'aal2';
$$;

-- Rôle sans exiger la double authentification : sert uniquement à l'écran de connexion, pour savoir
-- s'il faut proposer l'enrôlement TOTP ou refuser l'accès.
create or replace function public.admin_whoami()
returns table (display_name text, role public.admin_role, mfa_passed boolean)
language sql stable security definer set search_path = '' as $$
    select m.display_name, m.role, coalesce(auth.jwt() ->> 'aal', '') = 'aal2'
    from public.admin_members m where m.user_id = auth.uid();
$$;

-- Refuse si la personne n'a pas au moins le rôle demandé. admin > moderator > support.
create or replace function public.admin_require(min_role public.admin_role default 'support')
returns public.admin_role language plpgsql stable security definer set search_path = '' as $$
declare
    r public.admin_role := public.admin_role();
begin
    if r is null then
        raise exception 'admin access denied' using errcode = '42501';
    end if;
    if (min_role = 'admin' and r <> 'admin')
       or (min_role = 'moderator' and r not in ('admin', 'moderator')) then
        raise exception 'admin role % required', min_role using errcode = '42501';
    end if;
    return r;
end;
$$;

create or replace function public.admin_can_read()
returns boolean language sql stable security definer set search_path = '' as $$
    select public.admin_role() is not null;
$$;

---------------------------------------------------------------------------
-- 2. Journal d'audit : ajout seul, conservé 3 ans
---------------------------------------------------------------------------
create table if not exists public.admin_audit_log (
    id bigint generated always as identity primary key,
    at timestamptz not null default now(),
    actor_id uuid references auth.users (id) on delete set null,
    actor_name text not null,
    action text not null check (action in
        ('verification', 'sanction', 'data_view', 'setting', 'appeal', 'gdpr', 'security', 'content', 'team')),
    target_id uuid,
    target_label text not null default '',
    reason text not null default '',
    details jsonb not null default '{}'
);
create index if not exists admin_audit_log_at_idx on public.admin_audit_log (at desc);
create index if not exists admin_audit_log_target_idx on public.admin_audit_log (target_id, at desc);
alter table public.admin_audit_log enable row level security;
revoke all on public.admin_audit_log from public, anon, authenticated;
grant select on public.admin_audit_log to authenticated;
drop policy if exists "team reads the audit log" on public.admin_audit_log;
create policy "team reads the audit log"
    on public.admin_audit_log for select to authenticated using (public.admin_can_read());

create or replace function public.admin_audit_immutable()
returns trigger language plpgsql set search_path = '' as $$
begin
    if tg_op = 'DELETE' and current_setting('ziko.audit_purge', true) = 'on'
       and old.at < now() - interval '3 years' then
        return old;
    end if;
    raise exception 'audit log is append-only';
end;
$$;
revoke execute on function public.admin_audit_immutable() from public, anon, authenticated;
drop trigger if exists admin_audit_log_immutable on public.admin_audit_log;
create trigger admin_audit_log_immutable
    before update or delete on public.admin_audit_log
    for each row execute function public.admin_audit_immutable();

-- Inscription au journal. Appelée par les fonctions admin_* ; jamais directement par l'API.
create or replace function public.admin_log(
    p_action text, p_target uuid, p_label text, p_reason text default '', p_details jsonb default '{}')
returns void language sql security definer set search_path = '' as $$
    insert into public.admin_audit_log (actor_id, actor_name, action, target_id, target_label, reason, details)
    values (
        auth.uid(),
        coalesce((select m.display_name from public.admin_members m where m.user_id = auth.uid()), 'système'),
        p_action, p_target, coalesce(p_label, ''), coalesce(p_reason, ''), coalesce(p_details, '{}'));
$$;
revoke execute on function public.admin_log(text, uuid, text, text, jsonb) from public, anon, authenticated;

-- Pour les actions faites côté serveur du tableau de bord (fichiers, compte Supabase Auth) : la
-- personne connectée inscrit elle-même l'action, avec son rôle vérifié.
create or replace function public.admin_record(
    p_action text, p_target uuid, p_label text, p_reason text default '', p_details jsonb default '{}')
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    perform public.admin_log(p_action, p_target, p_label, p_reason, p_details);
end;
$$;

create or replace function public.purge_audit_log()
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform set_config('ziko.audit_purge', 'on', true);
    delete from public.admin_audit_log where at < now() - interval '3 years';
    perform set_config('ziko.audit_purge', 'off', true);
end;
$$;
revoke execute on function public.purge_audit_log() from public, anon, authenticated;

---------------------------------------------------------------------------
-- 3. Réglages de l'app (interrupteurs, limites, mots interdits, seuils, alertes)
---------------------------------------------------------------------------
create table if not exists public.app_settings (
    key text primary key check (key ~ '^[a-z_]+$'),
    value jsonb not null,
    updated_at timestamptz not null default now(),
    updated_by uuid references auth.users (id) on delete set null
);
alter table public.app_settings enable row level security;
revoke all on public.app_settings from public, anon, authenticated;
grant select on public.app_settings to authenticated;
drop policy if exists "team reads settings" on public.app_settings;
create policy "team reads settings"
    on public.app_settings for select to authenticated using (public.admin_can_read());

insert into public.app_settings (key, value) values
    ('kill_switches', '{"signups": true, "signups_id": true, "video": true, "photos": false, "maintenance": false}'),
    ('limits', '{"requests": 30, "messages": 30, "calls": 10, "reports": 20}'),
    ('banned_words', '["whatsapp", "telegram", "line.me", "bit.ly", "transfer uang", "crypto", "investasi", "sugar daddy"]'),
    ('comfort', '{"blur": true, "mute": true, "pause": true}'),
    ('risk_thresholds', '{"review": 60, "limit": 80}'),
    ('business_alerts', '{"al-1": {"enabled": true, "channel": "telephone"}, "al-2": {"enabled": true, "channel": "telephone-email"},
                          "al-3": {"enabled": true, "channel": "telephone"}, "al-4": {"enabled": true, "channel": "telephone"},
                          "al-5": {"enabled": true, "channel": "rapport"}, "al-6": {"enabled": false, "channel": "email"}}'),
    ('weekly_report', '{"enabled": true, "recipients": []}'),
    -- Factures saisies à la main chaque mois (aucune API de facturation branchée) ; null = pas encore saisi.
    ('monthly_costs', '{"budget": 150, "items": [{"label": "Supabase Pro", "value": 25}, {"label": "LiveKit (appels)", "value": null},
                        {"label": "Stockage et sauvegardes", "value": null}]}'),
    ('maintenance_message', '"Ziko fait une petite pause, retour très vite"'),
    ('interests', '["Cuisine", "Cinéma", "Musique", "Voyages", "Football", "Badminton", "Jeux vidéo", "K-pop", "Photo", "Lecture", "Randonnée", "Mode"]'),
    ('topics', '[{"fr": "Quel plat de ton pays me conseilles-tu ?", "id": "Makanan apa dari negaramu yang kamu sarankan?"},
                 {"fr": "Comment se passe une journée type chez toi ?", "id": "Seperti apa hari biasa di tempatmu?"},
                 {"fr": "Un mot de ta langue intraduisible ?", "id": "Satu kata dari bahasamu yang tak bisa diterjemahkan?"},
                 {"fr": "Ta chanson du moment ?", "id": "Lagu favoritmu sekarang?"}]'),
    ('faq', '[{"q": "Pourquoi mon selfie a été refusé ?"}, {"q": "Comment signaler quelqu''un ?"},
              {"q": "Mes appels coupent, que faire ?"}, {"q": "Comment supprimer mon compte ?"}]')
on conflict (key) do nothing;

create or replace function public.admin_set_setting(p_key text, p_value jsonb, p_reason text default '')
returns void language plpgsql security definer set search_path = '' as $$
declare
    previous jsonb;
begin
    perform public.admin_require('admin');
    select s.value into previous from public.app_settings s where s.key = p_key;
    insert into public.app_settings (key, value, updated_at, updated_by)
    values (p_key, p_value, now(), auth.uid())
    on conflict (key) do update set value = excluded.value, updated_at = now(), updated_by = auth.uid();
    perform public.admin_log('setting', null, p_key, p_reason,
        jsonb_build_object('before', previous, 'after', p_value));
end;
$$;

-- Ce que l'app lit au démarrage : interrupteurs et versions minimales (sans connexion : maintenance).
create table if not exists public.app_versions (
    platform text primary key check (platform in ('ios', 'android')),
    min_version text not null,
    latest_version text not null,
    updated_at timestamptz not null default now()
);
alter table public.app_versions enable row level security;
revoke all on public.app_versions from public, anon, authenticated;
grant select on public.app_versions to authenticated;
drop policy if exists "team reads versions" on public.app_versions;
create policy "team reads versions"
    on public.app_versions for select to authenticated using (public.admin_can_read());
insert into public.app_versions (platform, min_version, latest_version)
values ('ios', '1.0.0', '1.0.0'), ('android', '1.0.0', '1.0.0')
on conflict (platform) do nothing;

create or replace function public.app_config()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    return jsonb_build_object(
        'switches', (select s.value from public.app_settings s where s.key = 'kill_switches'),
        'maintenance_message', (select s.value from public.app_settings s where s.key = 'maintenance_message'),
        'limits', (select s.value from public.app_settings s where s.key = 'limits'),
        'interests', (select s.value from public.app_settings s where s.key = 'interests'),
        'topics', (select s.value from public.app_settings s where s.key = 'topics'),
        'versions', (select coalesce(jsonb_object_agg(v.platform,
                        jsonb_build_object('min', v.min_version, 'latest', v.latest_version)), '{}')
                     from public.app_versions v),
        -- Bandeau en cours : le plus récent des 7 derniers jours.
        'banner', (select jsonb_build_object('fr', a.body_fr, 'id', a.body_id, 'audience', a.audience)
                   from public.announcements a
                   where a.kind = 'banner' and a.cancelled_at is null
                     and a.scheduled_at <= now() and a.scheduled_at > now() - interval '7 days'
                   order by a.scheduled_at desc limit 1));
end;
$$;
revoke execute on function public.app_config() from public;
grant execute on function public.app_config() to anon, authenticated;

create or replace function public.admin_set_version(p_platform text, p_min text, p_latest text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('admin');
    update public.app_versions
       set min_version = p_min, latest_version = p_latest, updated_at = now()
     where platform = p_platform;
    if not found then raise exception 'unknown platform'; end if;
    perform public.admin_log('content', null, 'version ' || p_platform, '',
        jsonb_build_object('min', p_min, 'latest', p_latest));
end;
$$;


-- Les limites anti-spam réglées dans le tableau de bord s'appliquent dans la base :
-- demandes de discussion par jour (send_greeting) et signalements par jour (report_user).
create or replace function public.app_limit(p_key text, p_default int)
returns int language sql stable security definer set search_path = '' as $$
    select coalesce((select (s.value ->> p_key)::int from public.app_settings s where s.key = 'limits'), p_default);
$$;
revoke execute on function public.app_limit(text, int) from public, anon, authenticated;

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
    if (
        select count(*) from public.conversations c
        where c.requested_by = auth.uid() and c.created_at > now() - interval '1 day'
    ) >= public.app_limit('requests', 30) then
        raise exception 'too many greetings';
    end if;

    insert into public.conversations (requested_by) values (auth.uid()) returning id into conv;
    insert into public.conversation_members (conversation_id, user_id)
        values (conv, auth.uid()), (conv, partner);
    insert into public.messages (id, conversation_id, sender_id, kind, body)
        values (gen_random_uuid(), conv, auth.uid(), 'text', btrim(greeting));
    return conv;
end;
$$;

create or replace function public.report_user(target uuid, reason text, details text default null, conv uuid default null)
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
    if (select count(*) from public.reports r
        where r.reporter_id = auth.uid() and r.created_at > now() - interval '1 day') >= public.app_limit('reports', 20) then
        raise exception 'too many reports';
    end if;
    insert into public.reports (reporter_id, reported_id, conversation_id, reason, details)
    values (auth.uid(), target, conv, reason, nullif(btrim(details), ''));
end;
$$;

---------------------------------------------------------------------------
-- 4. Sanctions : avertissement, masquage, suspension, bannissement
---------------------------------------------------------------------------
-- La suspension et le bannissement passent par auth.users.banned_until : Supabase Auth refuse alors
-- la connexion et le renouvellement de session. Le bannissement bloque aussi la réinscription avec la
-- même adresse (empreinte SHA-256, pas l'adresse elle-même).
create table if not exists public.sanctions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    kind text not null check (kind in ('warning', 'hide', 'suspension', 'ban', 'limit')),
    reason text not null default '',
    explanation text not null default '' check (char_length(explanation) <= 2000),
    report_id uuid,
    decided_by uuid references auth.users (id) on delete set null,
    decided_by_name text not null default '',
    created_at timestamptz not null default now(),
    ends_at timestamptz,
    lifted_at timestamptz,
    lifted_by uuid references auth.users (id) on delete set null
);
create index if not exists sanctions_user_idx on public.sanctions (user_id, created_at desc);
alter table public.sanctions enable row level security;
revoke all on public.sanctions from public, anon, authenticated;
grant select on public.sanctions to authenticated;
-- La personne sanctionnée voit ses sanctions et leur explication (DSA), l'équipe voit tout.
drop policy if exists "members see their sanctions" on public.sanctions;
create policy "members see their sanctions"
    on public.sanctions for select to authenticated
    using (user_id = auth.uid() or public.admin_can_read());

create table if not exists public.banned_email_hashes (
    hash text primary key,
    sanction_id uuid references public.sanctions (id) on delete set null,
    created_at timestamptz not null default now()
);
alter table public.banned_email_hashes enable row level security;
revoke all on public.banned_email_hashes from public, anon, authenticated;

create or replace function public.email_hash(email text)
returns text language sql immutable set search_path = '' as $$
    select encode(sha256(convert_to(lower(btrim(email)), 'UTF8')), 'hex');
$$;

create or replace function public.refuse_banned_signup()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if new.email is not null
       and exists (select 1 from public.banned_email_hashes b where b.hash = public.email_hash(new.email)) then
        raise exception 'account closed' using errcode = '42501';
    end if;
    return new;
end;
$$;
revoke execute on function public.refuse_banned_signup() from public, anon, authenticated;
drop trigger if exists users_refuse_banned_signup on auth.users;
create trigger users_refuse_banned_signup
    before insert on auth.users
    for each row execute function public.refuse_banned_signup();

---------------------------------------------------------------------------
-- 5. Signalements : priorité, messages partagés, décision
---------------------------------------------------------------------------
alter table public.reports add column if not exists shared_messages jsonb not null default '[]';
alter table public.reports add column if not exists decision text;
alter table public.reports add column if not exists explanation text;
alter table public.reports add column if not exists decided_by uuid references auth.users (id) on delete set null;
alter table public.reports add column if not exists decided_at timestamptz;
alter table public.reports drop constraint if exists reports_decision_check;
alter table public.reports add constraint reports_decision_check
    check (decision is null or decision in ('dismissed', 'warning', 'hide', 'suspension', 'ban'));
alter table public.sanctions drop constraint if exists sanctions_report_id_fkey;
alter table public.sanctions add constraint sanctions_report_id_fkey
    foreign key (report_id) references public.reports (id) on delete set null;

-- Signaler depuis une discussion partage ses 8 derniers messages avec l'équipe (texte seulement) :
-- c'est ce que l'app annonce au moment de signaler. Rien d'autre n'est lisible par l'équipe.
create or replace function public.snapshot_reported_messages()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if new.conversation_id is not null then
        new.shared_messages := coalesce((
            select jsonb_agg(jsonb_build_object(
                       'author', coalesce(p.first_name, 'compte supprimé'),
                       'at', m.created_at,
                       'text', m.body,
                       'reported', m.sender_id = new.reported_id) order by m.created_at)
            from (select * from public.messages x
                  where x.conversation_id = new.conversation_id and x.body is not null
                  order by x.created_at desc limit 8) m
            left join public.profiles p on p.id = m.sender_id), '[]');
    end if;
    return new;
end;
$$;
revoke execute on function public.snapshot_reported_messages() from public, anon, authenticated;
drop trigger if exists reports_snapshot_messages on public.reports;
create trigger reports_snapshot_messages
    before insert on public.reports
    for each row execute function public.snapshot_reported_messages();

---------------------------------------------------------------------------
-- 6. Vérification selfie
---------------------------------------------------------------------------
-- L'app dépose la photo dans le seau privé « selfies » (<uid>/<fichier>), puis appelle
-- submit_selfie_verification. La photo est effacée dès la décision ; seuls le résultat et la date restent.
create table if not exists public.selfie_verifications (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    selfie_path text,
    gesture text not null check (char_length(gesture) between 1 and 60),
    attempt int not null default 1,
    store_age_signal text,
    status text not null default 'pending' check (status in ('pending', 'approved', 'retry', 'rejected')),
    reason text,
    submitted_at timestamptz not null default now(),
    decided_at timestamptz,
    decided_by uuid references auth.users (id) on delete set null
);
create index if not exists selfie_verifications_pending_idx
    on public.selfie_verifications (submitted_at) where status = 'pending';
alter table public.selfie_verifications enable row level security;
revoke all on public.selfie_verifications from public, anon, authenticated;
grant select on public.selfie_verifications to authenticated;
drop policy if exists "members see their verification" on public.selfie_verifications;
create policy "members see their verification"
    on public.selfie_verifications for select to authenticated
    using (user_id = auth.uid() or public.admin_can_read());

do $$
begin
    insert into storage.buckets (id, name, public) values ('selfies', 'selfies', false)
    on conflict (id) do nothing;
    -- Archives d'export RGPD : déposées et signées (7 jours) par le serveur du tableau de bord.
    insert into storage.buckets (id, name, public) values ('gdpr-exports', 'gdpr-exports', false)
    on conflict (id) do nothing;
exception when others then
    raise notice 'stockage indisponible : %', sqlerrm;
end;
$$;

drop policy if exists "members upload their selfie" on storage.objects;
create policy "members upload their selfie"
    on storage.objects for insert to authenticated
    with check (bucket_id = 'selfies' and name like auth.uid()::text || '/%');

create or replace function public.submit_selfie_verification(p_path text, p_gesture text, p_store_signal text default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    v uuid;
    tries int;
begin
    if auth.uid() is null or p_path is null or p_path not like auth.uid()::text || '/%' then
        raise exception 'invalid selfie';
    end if;
    if exists (select 1 from public.selfie_verifications s where s.user_id = auth.uid() and s.status = 'pending') then
        raise exception 'already pending';
    end if;
    select count(*) + 1 into tries from public.selfie_verifications s where s.user_id = auth.uid();
    if tries > 5 then raise exception 'too many attempts'; end if;
    insert into public.selfie_verifications (user_id, selfie_path, gesture, attempt, store_age_signal)
    values (auth.uid(), p_path, p_gesture, tries, p_store_signal)
    returning id into v;
    return v;
end;
$$;
revoke execute on function public.submit_selfie_verification(text, text, text) from public, anon;
grant execute on function public.submit_selfie_verification(text, text, text) to authenticated;

---------------------------------------------------------------------------
-- 7. Recours et support
---------------------------------------------------------------------------
create table if not exists public.support_tickets (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references public.profiles (id) on delete set null,
    member_label text not null default '',
    kind text not null check (kind in ('appeal', 'question', 'bug')),
    language text not null default 'fr' check (language in ('fr', 'id')),
    subject text not null check (char_length(subject) between 1 and 140),
    message text not null check (char_length(message) between 1 and 4000),
    sanction_id uuid references public.sanctions (id) on delete set null,
    status text not null default 'open' check (status in ('open', 'answered', 'closed')),
    outcome text check (outcome in ('upheld', 'overturned')),
    assigned_to uuid references auth.users (id) on delete set null,
    reply text,
    replied_at timestamptz,
    replied_by uuid references auth.users (id) on delete set null,
    created_at timestamptz not null default now(),
    -- DSA : un recours reçoit une réponse sous 24 h, une question sous 72 h.
    due_at timestamptz not null default now() + interval '72 hours'
);
create index if not exists support_tickets_open_idx on public.support_tickets (due_at) where status = 'open';
alter table public.support_tickets enable row level security;
revoke all on public.support_tickets from public, anon, authenticated;
grant select on public.support_tickets to authenticated;
drop policy if exists "members and team read tickets" on public.support_tickets;
create policy "members and team read tickets"
    on public.support_tickets for select to authenticated
    using (user_id = auth.uid() or public.admin_can_read());

create or replace function public.contact_support(
    p_kind text, p_subject text, p_message text, p_sanction uuid default null, p_language text default 'fr')
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    t uuid;
begin
    if auth.uid() is null then raise exception 'not signed in'; end if;
    if p_sanction is not null and not exists (
        select 1 from public.sanctions s where s.id = p_sanction and s.user_id = auth.uid()) then
        raise exception 'invalid sanction';
    end if;
    if (select count(*) from public.support_tickets x
        where x.user_id = auth.uid() and x.created_at > now() - interval '1 day') >= 5 then
        raise exception 'too many tickets';
    end if;
    insert into public.support_tickets (user_id, member_label, kind, language, subject, message, sanction_id, due_at)
    select auth.uid(), p.first_name, p_kind, coalesce(p_language, 'fr'), btrim(p_subject), btrim(p_message), p_sanction,
           now() + case when p_kind = 'appeal' then interval '24 hours' else interval '72 hours' end
    from public.profiles p where p.id = auth.uid()
    returning id into t;
    if t is null then raise exception 'no profile'; end if;
    return t;
end;
$$;
revoke execute on function public.contact_support(text, text, text, uuid, text) from public, anon;
grant execute on function public.contact_support(text, text, text, uuid, text) to authenticated;

---------------------------------------------------------------------------
-- 8. RGPD, urgences, mineurs, réquisitions
---------------------------------------------------------------------------
create table if not exists public.gdpr_requests (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references public.profiles (id) on delete set null,
    member_label text not null default '',
    kind text not null check (kind in ('deletion', 'export', 'rectification', 'access')),
    state text not null default 'verification' check (state in ('verification', 'preparing', 'done')),
    identity_note text not null default 'Identité confirmée par connexion au compte, pas besoin de pièce d''identité.',
    steps jsonb not null default '[]',
    received_at timestamptz not null default now(),
    due_at timestamptz not null default now() + interval '30 days',
    completed_at timestamptz
);
alter table public.gdpr_requests enable row level security;
revoke all on public.gdpr_requests from public, anon, authenticated;
grant select on public.gdpr_requests to authenticated;
drop policy if exists "members and team read gdpr requests" on public.gdpr_requests;
create policy "members and team read gdpr requests"
    on public.gdpr_requests for select to authenticated
    using (user_id = auth.uid() or public.admin_can_read());

create or replace function public.gdpr_steps(p_kind text)
returns jsonb language sql immutable set search_path = '' as $$
    select case p_kind
        when 'deletion' then '[
            {"title": "Demande reçue", "detail": "depuis l''app", "done": true},
            {"title": "Vérifier les sanctions en cours", "detail": "une réquisition en cours bloque la suppression", "done": false},
            {"title": "Lancer le script de suppression", "detail": "efface profil, photos, messages, fichiers", "done": false},
            {"title": "Confirmer par e-mail", "detail": "modèle FR / ID", "done": false}]'::jsonb
        when 'export' then '[
            {"title": "Demande reçue", "detail": "depuis l''app", "done": true},
            {"title": "Préparer l''archive", "detail": "profil, langues, messages envoyés, signalements faits", "done": false},
            {"title": "Envoyer le lien", "detail": "valable 7 jours", "done": false}]'::jsonb
        else '[
            {"title": "Demande reçue", "detail": "depuis l''app", "done": true},
            {"title": "Traiter la demande", "detail": "", "done": false},
            {"title": "Répondre", "detail": "modèle FR / ID", "done": false}]'::jsonb
    end;
$$;

create or replace function public.request_my_data(p_kind text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    r uuid;
begin
    if auth.uid() is null or p_kind not in ('deletion', 'export', 'rectification', 'access') then
        raise exception 'invalid request';
    end if;
    if exists (select 1 from public.gdpr_requests g
               where g.user_id = auth.uid() and g.kind = p_kind and g.state <> 'done') then
        raise exception 'already requested';
    end if;
    insert into public.gdpr_requests (user_id, member_label, kind, steps)
    select auth.uid(), p.first_name, p_kind, public.gdpr_steps(p_kind)
    from public.profiles p where p.id = auth.uid()
    returning id into r;
    return r;
end;
$$;
revoke execute on function public.request_my_data(text) from public, anon;
grant execute on function public.request_my_data(text) to authenticated;

create table if not exists public.safety_cases (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references public.profiles (id) on delete set null,
    member_label text not null default '',
    reporter_label text not null default '',
    report_id uuid references public.reports (id) on delete set null,
    title text not null,
    level text not null check (level in ('critical', 'high')),
    original text,
    translation text,
    steps jsonb not null default '[]',
    status text not null default 'open' check (status in ('open', 'closed')),
    created_at timestamptz not null default now(),
    closed_at timestamptz
);
alter table public.safety_cases enable row level security;
revoke all on public.safety_cases from public, anon, authenticated;
grant select on public.safety_cases to authenticated;
drop policy if exists "team reads safety cases" on public.safety_cases;
create policy "team reads safety cases"
    on public.safety_cases for select to authenticated using (public.admin_can_read());

create table if not exists public.minor_checks (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references public.profiles (id) on delete set null,
    member_label text not null default '',
    declared_age int,
    store_signal text not null default 'aucun',
    source text not null check (source in ('store', 'selfie', 'report')),
    source_label text not null default '',
    state text not null default 'to_check' check (state in ('to_check', 'blocked', 'erased', 'cleared')),
    created_at timestamptz not null default now(),
    erase_at timestamptz
);
alter table public.minor_checks enable row level security;
revoke all on public.minor_checks from public, anon, authenticated;
grant select on public.minor_checks to authenticated;
drop policy if exists "team reads minor checks" on public.minor_checks;
create policy "team reads minor checks"
    on public.minor_checks for select to authenticated using (public.admin_can_read());

-- Un signalement « mineur » ouvre une vérification d'âge.
create or replace function public.open_minor_check()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if new.reason = 'minor' and not exists (
        select 1 from public.minor_checks c where c.user_id = new.reported_id and c.state = 'to_check') then
        insert into public.minor_checks (user_id, member_label, declared_age, source, source_label)
        select p.id, p.first_name, extract(year from age(p.birth_date))::int, 'report', 'Signalement d''un membre'
        from public.profiles p where p.id = new.reported_id;
    end if;
    return null;
end;
$$;
revoke execute on function public.open_minor_check() from public, anon, authenticated;
drop trigger if exists reports_open_minor_check on public.reports;
create trigger reports_open_minor_check
    after insert on public.reports
    for each row execute function public.open_minor_check();

create sequence if not exists public.legal_requests_seq;
create table if not exists public.legal_requests (
    id text primary key default 'REQ-' || lpad(nextval('public.legal_requests_seq')::text, 3, '0'),
    authority text not null,
    received_at timestamptz not null default now(),
    user_id uuid references public.profiles (id) on delete set null,
    target_label text not null default '',
    state text not null default 'verification' check (state in ('verification', 'refused', 'answered')),
    steps jsonb not null default '[
        {"title": "Vérifier l''authenticité", "detail": "signature, adresse officielle, rappel du service", "done": false},
        {"title": "Vérifier le cadre légal", "detail": "réquisition ou décision de justice, périmètre précis", "done": false},
        {"title": "Extraire uniquement ce qui est demandé", "detail": "export chiffré, pas tout le compte", "done": false},
        {"title": "Envoyer par un canal sûr", "detail": "plateforme officielle ou lien chiffré", "done": false},
        {"title": "Tracer", "detail": "qui, quand, quoi, copie de la demande", "done": false}]'
);
alter table public.legal_requests enable row level security;
revoke all on public.legal_requests from public, anon, authenticated;
grant select on public.legal_requests to authenticated;
drop policy if exists "team reads legal requests" on public.legal_requests;
create policy "team reads legal requests"
    on public.legal_requests for select to authenticated using (public.admin_can_read());
revoke all on sequence public.legal_requests_seq from public, anon, authenticated;

---------------------------------------------------------------------------
-- 9. Retours des membres, annonces, état des services
---------------------------------------------------------------------------
create table if not exists public.bug_reports (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references public.profiles (id) on delete set null,
    title text not null check (char_length(title) between 1 and 140),
    details text check (char_length(details) <= 4000),
    platform text check (platform in ('ios', 'android')),
    app_version text,
    votes int not null default 1,
    status text not null default 'new' check (status in ('new', 'tracked', 'fixed', 'closed')),
    issue_url text,
    created_at timestamptz not null default now()
);
alter table public.bug_reports enable row level security;
revoke all on public.bug_reports from public, anon, authenticated;
grant select on public.bug_reports to authenticated;
drop policy if exists "team reads bugs" on public.bug_reports;
create policy "team reads bugs"
    on public.bug_reports for select to authenticated using (public.admin_can_read());

create or replace function public.report_bug(p_title text, p_details text, p_platform text, p_version text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    b uuid;
begin
    if auth.uid() is null then raise exception 'not signed in'; end if;
    if (select count(*) from public.bug_reports x
        where x.user_id = auth.uid() and x.created_at > now() - interval '1 day') >= 10 then
        raise exception 'too many bugs';
    end if;
    insert into public.bug_reports (user_id, title, details, platform, app_version)
    values (auth.uid(), btrim(p_title), nullif(btrim(p_details), ''), p_platform, p_version)
    returning id into b;
    return b;
end;
$$;
revoke execute on function public.report_bug(text, text, text, text) from public, anon;
grant execute on function public.report_bug(text, text, text, text) to authenticated;

-- Avis des stores : remplis par une tâche d'import (App Store Connect, Google Play), rôle service_role.
create table if not exists public.store_reviews (
    id text primary key,
    store text not null check (store in ('apple', 'google')),
    author text not null default '',
    rating int not null check (rating between 1 and 5),
    body text not null default '',
    language text,
    created_at timestamptz not null,
    reply text,
    replied_at timestamptz,
    replied_by uuid references auth.users (id) on delete set null
);
alter table public.store_reviews enable row level security;
revoke all on public.store_reviews from public, anon, authenticated;
grant select on public.store_reviews to authenticated;
drop policy if exists "team reads store reviews" on public.store_reviews;
create policy "team reads store reviews"
    on public.store_reviews for select to authenticated using (public.admin_can_read());

create table if not exists public.announcements (
    id uuid primary key default gen_random_uuid(),
    title_fr text not null, body_fr text not null,
    title_id text not null, body_id text not null,
    audience text not null default 'all' check (audience in ('all', 'fr', 'id', 'inactive')),
    kind text not null default 'push' check (kind in ('push', 'banner')),
    scheduled_at timestamptz not null default now(),
    created_by uuid references auth.users (id) on delete set null,
    created_at timestamptz not null default now(),
    cancelled_at timestamptz,
    sent_at timestamptz,
    recipients int
);
alter table public.announcements enable row level security;
revoke all on public.announcements from public, anon, authenticated;
grant select on public.announcements to authenticated;
drop policy if exists "team reads announcements" on public.announcements;
create policy "team reads announcements"
    on public.announcements for select to authenticated using (public.admin_can_read());

-- Sondes : écrites par la tâche de surveillance (service_role) ; certaines sont calculées en direct.
create table if not exists public.service_probes (
    id text primary key,
    layer text not null,
    name text not null,
    state text not null default 'unknown' check (state in ('ok', 'warn', 'down', 'unknown')),
    value text not null default '—',
    sub text not null default 'pas encore mesuré',
    usage numeric,
    checked_at timestamptz,
    history jsonb not null default '[]'
);
alter table public.service_probes enable row level security;
revoke all on public.service_probes from public, anon, authenticated;
grant select on public.service_probes to authenticated;
drop policy if exists "team reads probes" on public.service_probes;
create policy "team reads probes"
    on public.service_probes for select to authenticated using (public.admin_can_read());

create table if not exists public.service_incidents (
    id uuid primary key default gen_random_uuid(),
    probe_id text references public.service_probes (id) on delete set null,
    title text not null,
    started_at timestamptz not null default now(),
    resolved_at timestamptz,
    note text
);
alter table public.service_incidents enable row level security;
revoke all on public.service_incidents from public, anon, authenticated;
grant select on public.service_incidents to authenticated;
drop policy if exists "team reads incidents" on public.service_incidents;
create policy "team reads incidents"
    on public.service_incidents for select to authenticated using (public.admin_can_read());

---------------------------------------------------------------------------
-- 10. Score de risque (calculé, jamais stocké)
---------------------------------------------------------------------------
-- Les points viennent des faits observés sur 30 jours. Le détail est montré dans la fiche.
create or replace function public.risk_factors(p_user uuid)
returns table (label text, points int) language sql stable security definer set search_path = '' as $$
    with f as (
        select
            (select count(*) from public.reports r where r.reported_id = p_user and r.created_at > now() - interval '30 days') as reports30,
            (select count(*) from public.blocks b where b.blocked_id = p_user and b.created_at > now() - interval '7 days') as blocks7,
            (select count(*) from public.conversations c where c.requested_by = p_user and c.created_at > now() - interval '2 days') as requests2,
            (select count(*) from public.conversations c where c.requested_by = p_user and c.status = 'declined' and c.created_at > now() - interval '30 days') as declined30,
            (select count(*) from public.messages m where m.sender_id = p_user and m.created_at > now() - interval '1 minute') as burst,
            (select p.is_verified from public.profiles p where p.id = p_user) as verified,
            (select count(*) from public.sanctions s where s.user_id = p_user and s.kind in ('warning', 'suspension')) as sanctions,
            (select count(*) from public.messages m
               join public.app_settings s on s.key = 'banned_words'
              where m.sender_id = p_user and m.created_at > now() - interval '30 days'
                and exists (select 1 from jsonb_array_elements_text(s.value) w where m.body ilike '%' || w || '%')) as banned
    )
    select v.label, v.points from f cross join lateral (values
        (reports30 || ' signalement(s) reçu(s) sur 30 jours', least(reports30 * 15, 45)::int),
        ('Bloqué(e) par ' || blocks7 || ' personne(s) en 7 jours', least(blocks7 * 8, 32)::int),
        (requests2 || ' demandes de discussion en 2 jours', case when requests2 > 20 then 25 when requests2 > 10 then 10 else 0 end),
        (declined30 || ' demandes refusées sur 30 jours', least(declined30 * 2, 20)::int),
        ('Mots interdits dans ' || banned || ' message(s)', least(banned * 10, 30)::int),
        ('Rafale de ' || burst || ' messages en 1 minute', case when burst > 30 then 20 else 0 end),
        ('Selfie non vérifié', case when verified then 0 else 10 end),
        (sanctions || ' sanction(s) passée(s)', least(sanctions * 10, 20)::int)
    ) v(label, points)
    where v.points > 0;
$$;
revoke execute on function public.risk_factors(uuid) from public, anon, authenticated;

create or replace function public.risk_score(p_user uuid)
returns int language sql stable security definer set search_path = '' as $$
    select least(100, coalesce(sum(points), 0))::int from public.risk_factors(p_user);
$$;
revoke execute on function public.risk_score(uuid) from public, anon, authenticated;

-- Statut d'un compte, déduit des sanctions en cours.
create or replace function public.member_status(p_user uuid)
returns text language sql stable security definer set search_path = '' as $$
    select coalesce((
        select case s.kind when 'ban' then 'banned' else 'suspended' end
        from public.sanctions s
        where s.user_id = p_user and s.kind in ('ban', 'suspension') and s.lifted_at is null
          and (s.ends_at is null or s.ends_at > now())
        order by (s.kind = 'ban') desc limit 1),
        case when exists (select 1 from public.selfie_verifications v where v.user_id = p_user and v.status = 'pending')
             then 'pending' else 'active' end);
$$;
revoke execute on function public.member_status(uuid) from public, anon, authenticated;

---------------------------------------------------------------------------
-- 11. Lectures du tableau de bord
---------------------------------------------------------------------------
-- Annuaire des membres (recherche par prénom ou ville).
create or replace function public.admin_members_directory(p_search text default null, p_limit int default 500)
returns table (
    id uuid, first_name text, native text, learning text, level text, city text, country_code text, age int,
    verified boolean, risk int, status text, joined timestamptz, last_seen timestamptz,
    conversations int, reports int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select p.id, p.first_name,
           (select l.language_code from public.user_languages l where l.user_id = p.id and l.is_native limit 1),
           (select l.language_code from public.user_languages l where l.user_id = p.id and not l.is_native limit 1),
           (select l.level::text from public.user_languages l where l.user_id = p.id and not l.is_native limit 1),
           p.city, p.country_code::text, extract(year from age(p.birth_date))::int, p.is_verified,
           public.risk_score(p.id), public.member_status(p.id), p.created_at, p.last_seen_at,
           (select count(*) from public.conversation_members m where m.user_id = p.id)::int,
           (select count(*) from public.reports r where r.reported_id = p.id)::int
    from public.profiles p
    where p_search is null or p.first_name ilike '%' || p_search || '%' or p.city ilike '%' || p_search || '%'
    order by p.last_seen_at desc
    limit least(greatest(coalesce(p_limit, 500), 1), 2000);
end;
$$;

-- Fiche d'un membre. Ouvrir une fiche est inscrit au journal (« Donnée vue »).
create or replace function public.admin_member_file(p_user uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    name text;
    result jsonb;
begin
    perform public.admin_require('support');
    select p.first_name into name from public.profiles p where p.id = p_user;
    if name is null then raise exception 'unknown member'; end if;
    perform public.admin_log('data_view', p_user, name, 'Ouverture de la fiche');

    select jsonb_build_object(
        'factors', coalesce((select jsonb_agg(jsonb_build_object('label', f.label, 'points', f.points) order by f.points desc)
                             from public.risk_factors(p_user) f), '[]'),
        'history', coalesce((select jsonb_agg(h order by h->>'at' desc) from (
            select jsonb_build_object('kind', 'sanction', 'sanction', s.kind, 'reason', s.reason,
                       'by', s.decided_by_name, 'at', s.created_at, 'ends_at', s.ends_at, 'lifted', s.lifted_at is not null) h
            from public.sanctions s where s.user_id = p_user
            union all
            select jsonb_build_object('kind', 'report', 'reason', r.reason, 'status', r.status,
                       'decision', r.decision, 'at', r.created_at)
            from public.reports r where r.reported_id = p_user
            union all
            select jsonb_build_object('kind', 'verification', 'status', v.status, 'reason', v.reason,
                       'at', coalesce(v.decided_at, v.submitted_at))
            from public.selfie_verifications v where v.user_id = p_user) x), '[]'),
        'partners', coalesce((select jsonb_agg(jsonb_build_object(
                'id', o.user_id, 'name', coalesce(op.first_name, 'compte supprimé'),
                'messages', (select count(*) from public.messages m where m.conversation_id = c.id),
                'since', c.created_at, 'status', c.status,
                'blocked', exists (select 1 from public.blocks b
                                   where (b.blocker_id = p_user and b.blocked_id = o.user_id)
                                      or (b.blocker_id = o.user_id and b.blocked_id = p_user)))
                order by c.last_message_at desc)
            from public.conversation_members me
            join public.conversations c on c.id = me.conversation_id
            join public.conversation_members o on o.conversation_id = c.id and o.user_id <> p_user
            left join public.profiles op on op.id = o.user_id
            where me.user_id = p_user), '[]'),
        'messages', (select count(*) from public.messages m where m.sender_id = p_user),
        'calls', (select count(*) from public.calls c where (c.caller_id = p_user or c.callee_id = p_user) and c.answered_at is not null),
        'call_minutes', (select coalesce(sum(extract(epoch from (c.ended_at - c.answered_at)) / 60), 0)::int
                         from public.calls c where (c.caller_id = p_user or c.callee_id = p_user)
                           and c.answered_at is not null and c.ended_at is not null),
        'blocks', (select count(*) from public.blocks b where b.blocked_id = p_user),
        'notes', coalesce((select jsonb_agg(jsonb_build_object('by', a.actor_name, 'at', a.at, 'text', a.reason) order by a.at desc)
                           from public.admin_audit_log a
                           where a.target_id = p_user and a.details ->> 'note' = 'true'), '[]')
    ) into result;
    return result;
end;
$$;

create or replace function public.admin_add_note(p_user uuid, p_text text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('moderator');
    if p_text is null or char_length(btrim(p_text)) = 0 then raise exception 'empty note'; end if;
    perform public.admin_log('data_view', p_user,
        (select p.first_name from public.profiles p where p.id = p_user), btrim(p_text), '{"note": "true"}');
end;
$$;

-- Signalements, regroupés par personne signalée et par statut.
create or replace function public.admin_reports()
returns table (
    id uuid, reported_id uuid, person text, reporter text, reason text, place text, count int, risk int,
    created_at timestamptz, status text, details text, messages jsonb, history text, appeal boolean)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select r.id, r.reported_id, coalesce(p.first_name, 'compte supprimé'), coalesce(rp.first_name, 'compte supprimé'),
           r.reason, case when r.conversation_id is null then 'Profil' else 'Chat' end,
           (select count(*) from public.reports x where x.reported_id = r.reported_id and x.status = r.status)::int,
           public.risk_score(r.reported_id), r.created_at, r.status, r.details, r.shared_messages,
           (select count(*) from public.reports x where x.reported_id = r.reported_id)::text || ' signalement(s) au total, '
             || (select count(*) from public.sanctions s where s.user_id = r.reported_id)::text || ' sanction(s)',
           exists (select 1 from public.support_tickets t join public.sanctions s on s.id = t.sanction_id
                   where s.report_id = r.id and t.kind = 'appeal' and t.status = 'open')
    from public.reports r
    left join public.profiles p on p.id = r.reported_id
    left join public.profiles rp on rp.id = r.reporter_id
    where r.status = 'open' or r.created_at > now() - interval '30 days'
    order by r.created_at;
end;
$$;

-- Comptes au score élevé, signalés ou non.
create or replace function public.admin_suspicious(p_min int default null)
returns table (id uuid, name text, score int, reason text)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select x.id, x.first_name, x.score,
           (select string_agg(f.label, ', ' order by f.points desc) from public.risk_factors(x.id) f)
    from (select p.id, p.first_name, public.risk_score(p.id) as score
          from public.profiles p where p.last_seen_at > now() - interval '7 days') x
    where x.score >= coalesce(p_min, (select (s.value ->> 'review')::int from public.app_settings s where s.key = 'risk_thresholds'), 60)
      and public.member_status(x.id) not in ('banned', 'suspended')
    order by x.score desc limit 50;
end;
$$;

create or replace function public.admin_verification_queue()
returns table (id uuid, user_id uuid, name text, country text, attempt int, submitted_at timestamptz,
               gesture text, declared_age int, store_signal text, signed_up timestamptz,
               selfie_path text, avatar_path text)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('moderator');
    return query
    select v.id, v.user_id, p.first_name, p.country_code::text, v.attempt, v.submitted_at, v.gesture,
           extract(year from age(p.birth_date))::int, coalesce(v.store_age_signal, 'aucun signal'),
           p.created_at, v.selfie_path, p.avatar_path
    from public.selfie_verifications v join public.profiles p on p.id = v.user_id
    where v.status = 'pending'
    order by v.submitted_at;
end;
$$;

-- Vue d'ensemble : files, chiffres de la semaine, entonnoir.
create or replace function public.admin_overview()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
    result jsonb;
begin
    perform public.admin_require('support');
    with
    week as (select now() - interval '7 days' as since, now() - interval '14 days' as before),
    active_days as (
        select date_trunc('day', m.created_at) d, count(distinct m.sender_id) n
        from public.messages m where m.created_at > now() - interval '14 days' group by 1)
    select jsonb_build_object(
        'queues', jsonb_build_object(
            'selfies', (select count(*) from public.selfie_verifications v where v.status = 'pending'),
            'selfies_oldest', (select min(v.submitted_at) from public.selfie_verifications v where v.status = 'pending'),
            'reports', (select count(*) from public.reports r where r.status = 'open'),
            'reports_late', (select count(*) from public.reports r where r.status = 'open' and r.created_at < now() - interval '24 hours'),
            'gdpr', (select count(*) from public.gdpr_requests g where g.state <> 'done'),
            'gdpr_deletion', (select count(*) from public.gdpr_requests g where g.state <> 'done' and g.kind = 'deletion'),
            'gdpr_export', (select count(*) from public.gdpr_requests g where g.state <> 'done' and g.kind = 'export'),
            'emergencies', (select count(*) from public.safety_cases s where s.status = 'open'),
            'tickets', (select count(*) from public.support_tickets t where t.status = 'open'),
            'bugs', (select count(*) from public.bug_reports b where b.status = 'new'),
            'probes_down', (select count(*) from public.service_probes s where s.state in ('warn', 'down'))),
        'signups', (select count(*) from public.profiles p, week w where p.created_at > w.since),
        'signups_prev', (select count(*) from public.profiles p, week w where p.created_at between w.before and w.since),
        'dau', (select coalesce(avg(n), 0)::int from active_days where d > now() - interval '7 days'),
        'dau_prev', (select coalesce(avg(n), 0)::int from active_days where d <= now() - interval '7 days'),
        'wau', (select count(distinct m.sender_id) from public.messages m, week w where m.created_at > w.since),
        'wau_prev', (select count(distinct m.sender_id) from public.messages m, week w where m.created_at between w.before and w.since),
        'conversations', (select count(*) from public.conversations c, week w where c.created_at > w.since),
        'conversations_prev', (select count(*) from public.conversations c, week w where c.created_at between w.before and w.since),
        'call_minutes', (select coalesce(sum(extract(epoch from (c.ended_at - c.answered_at)) / 60), 0)::int
                         from public.calls c, week w where c.answered_at > w.since and c.ended_at is not null),
        'call_minutes_prev', (select coalesce(sum(extract(epoch from (c.ended_at - c.answered_at)) / 60), 0)::int
                              from public.calls c, week w where c.answered_at between w.before and w.since and c.ended_at is not null),
        'funnel', (with cohort as (select p.id, p.created_at, p.is_verified from public.profiles p, week w where p.created_at > w.since)
            select jsonb_build_object(
                'signups', (select count(*) from cohort),
                'verified', (select count(*) from cohort where is_verified),
                'first_message', (select count(*) from cohort c where exists (
                    select 1 from public.messages m where m.sender_id = c.id and m.created_at < c.created_at + interval '24 hours')),
                'long_chat', (select count(*) from cohort c where exists (
                    select 1 from public.conversation_members cm where cm.user_id = c.id
                      and (select count(*) from public.messages m where m.conversation_id = cm.conversation_id) > 10)),
                'first_call', (select count(*) from cohort c where exists (
                    select 1 from public.calls k where (k.caller_id = c.id or k.callee_id = c.id) and k.answered_at is not null))))
    ) into result;
    return result;
end;
$$;

-- Activité par jour : personnes qui ont écrit, nouveaux inscrits.
create or replace function public.admin_daily_activity(p_days int default 90)
returns table (day date, active int, signups int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select d::date,
           (select count(distinct m.sender_id) from public.messages m
             where m.created_at >= d and m.created_at < d + interval '1 day')::int,
           (select count(*) from public.profiles p
             where p.created_at >= d and p.created_at < d + interval '1 day')::int
    from generate_series(date_trunc('day', now()) - make_interval(days => least(greatest(p_days, 1), 365) - 1),
                         date_trunc('day', now()), interval '1 day') d;
end;
$$;

-- Cohortes hebdomadaires : part des inscrits d'une semaine qui écrivent encore à J1, J7, J14 et J30.
-- J1 = pendant le 2e jour ; J7, J14, J30 = pendant les 7 jours qui suivent. Une personne ne compte
-- qu'une fois sa fenêtre passée : la dernière cohorte se remplit au fil des jours.
create or replace function public.admin_cohorts(p_weeks int default 8)
returns table (week date, size int, d1 int, d7 int, d14 int, d30 int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    with c as (
        select date_trunc('week', p.created_at at time zone 'Europe/Paris')::date as w, p.id, p.created_at
        from public.profiles p
        where p.created_at >= date_trunc('week', now()) - make_interval(weeks => least(greatest(p_weeks, 1), 26) - 1)),
    a as (
        select c.w,
               c.created_at + interval '2 days' <= now() as e1,
               exists (select 1 from public.messages m where m.sender_id = c.id
                       and m.created_at >= c.created_at + interval '1 day' and m.created_at < c.created_at + interval '2 days') as a1,
               c.created_at + interval '14 days' <= now() as e7,
               exists (select 1 from public.messages m where m.sender_id = c.id
                       and m.created_at >= c.created_at + interval '7 days' and m.created_at < c.created_at + interval '14 days') as a7,
               c.created_at + interval '21 days' <= now() as e14,
               exists (select 1 from public.messages m where m.sender_id = c.id
                       and m.created_at >= c.created_at + interval '14 days' and m.created_at < c.created_at + interval '21 days') as a14,
               c.created_at + interval '37 days' <= now() as e30,
               exists (select 1 from public.messages m where m.sender_id = c.id
                       and m.created_at >= c.created_at + interval '30 days' and m.created_at < c.created_at + interval '37 days') as a30
        from c)
    select a.w, count(*)::int,
           (100.0 * count(*) filter (where a.e1 and a.a1) / nullif(count(*) filter (where a.e1), 0))::int,
           (100.0 * count(*) filter (where a.e7 and a.a7) / nullif(count(*) filter (where a.e7), 0))::int,
           (100.0 * count(*) filter (where a.e14 and a.a14) / nullif(count(*) filter (where a.e14), 0))::int,
           (100.0 * count(*) filter (where a.e30 and a.a30) / nullif(count(*) filter (where a.e30), 0))::int
    from a group by a.w order by a.w;
end;
$$;

-- Départs : un compte supprimé ne laisse qu'une ligne anonyme (date, langue maternelle, ancienneté),
-- pour compter les départs. Aucun identifiant n'est gardé.
create table if not exists public.account_deletions (
    id bigint generated always as identity primary key,
    deleted_at timestamptz not null default now(),
    native text,
    age_days int
);
alter table public.account_deletions enable row level security;
revoke all on public.account_deletions from public, anon, authenticated;

create or replace function public.count_account_deletion()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    insert into public.account_deletions (native, age_days)
    values ((select l.language_code from public.user_languages l where l.user_id = old.id and l.is_native limit 1),
            extract(day from now() - old.created_at)::int);
    return old;
end;
$$;
revoke execute on function public.count_account_deletion() from public, anon, authenticated;
drop trigger if exists profiles_count_deletion on public.profiles;
create trigger profiles_count_deletion before delete on public.profiles
    for each row execute function public.count_account_deletion();

-- « Pourquoi tu pars ? » : l'app peut demander la raison juste avant la suppression. Réponse anonyme.
create table if not exists public.exit_reasons (
    id bigint generated always as identity primary key,
    at timestamptz not null default now(),
    reason text not null check (reason in ('partners', 'no_reply', 'time', 'calls', 'bad_experience', 'other'))
);
alter table public.exit_reasons enable row level security;
revoke all on public.exit_reasons from public, anon, authenticated;

create or replace function public.record_exit_reason(p_reason text)
returns void language sql security definer set search_path = '' as $$
    insert into public.exit_reasons (reason) select p_reason where auth.uid() is not null;
$$;
revoke execute on function public.record_exit_reason(text) from public, anon;
grant execute on function public.record_exit_reason(text) to authenticated;

-- Statistiques sur une période (dates de Paris, bornes incluses), avec la période précédente de même durée.
create or replace function public.admin_stats(p_from date, p_to date)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
    t0 timestamptz := p_from::timestamp at time zone 'Europe/Paris';
    t1 timestamptz := (p_to + 1)::timestamp at time zone 'Europe/Paris';
    span interval;
    days int := greatest(1, p_to - p_from + 1);
    result jsonb;
begin
    perform public.admin_require('support');
    if p_to < p_from or p_to - p_from > 366 then
        raise exception 'invalid range' using errcode = '22023';
    end if;
    span := t1 - t0;
    with natives as (
        select l.user_id, l.language_code from public.user_languages l where l.is_native),
    learners as (
        select p.id, n.language_code as native
        from public.profiles p join natives n on n.user_id = p.id
        where p.last_seen_at >= t1 - interval '30 days' and p.created_at < t1
          and exists (select 1 from public.user_languages l where l.user_id = p.id and not l.is_native
                      and l.language_code = case n.language_code when 'fr' then 'id' else 'fr' end)),
    first_reply as (
        select n.language_code as side,
               (select min(m.created_at) from public.messages m
                 where m.conversation_id = c.id and m.sender_id <> c.requested_by) - c.created_at as wait
        from public.conversations c left join natives n on n.user_id = c.requested_by
        where c.created_at >= t0 and c.created_at < t1),
    cohort as (
        select p.id from public.profiles p where p.is_verified and p.created_at >= t0 and p.created_at < t1),
    calls_in as (
        select c.status, c.answered_at, c.ended_at from public.calls c where c.created_at >= t0 and c.created_at < t1)
    select jsonb_build_object(
        'days', days,
        'mau', (select count(distinct m.sender_id) from public.messages m
                 where m.created_at >= t1 - interval '30 days' and m.created_at < t1),
        'mau_prev', (select count(distinct m.sender_id) from public.messages m
                      where m.created_at >= t1 - interval '60 days' and m.created_at < t1 - interval '30 days'),
        'dau', round((select count(distinct (m.sender_id, (m.created_at at time zone 'Europe/Paris')::date))
                        from public.messages m where m.created_at >= t0 and m.created_at < t1)::numeric / days),
        'conversations', (select count(*) from public.conversations c where c.created_at >= t0 and c.created_at < t1),
        'conversations_prev', (select count(*) from public.conversations c where c.created_at >= t0 - span and c.created_at < t0),
        'calls', (select count(*) from public.calls c where c.answered_at >= t0 and c.answered_at < t1),
        'calls_prev', (select count(*) from public.calls c where c.answered_at >= t0 - span and c.answered_at < t0),
        'deletions', (select count(*) from public.account_deletions d where d.deleted_at >= t0 and d.deleted_at < t1),
        'deletions_prev', (select count(*) from public.account_deletions d where d.deleted_at >= t0 - span and d.deleted_at < t0),
        'balance', jsonb_build_object(
            'fr', (select count(*) from learners where native = 'fr'),
            'id', (select count(*) from learners where native = 'id')),
        'first_reply_minutes', jsonb_build_object(
            'fr', (select round(percentile_cont(0.5) within group (order by extract(epoch from wait)) / 60)
                     from first_reply where side = 'fr' and wait is not null),
            'id', (select round(percentile_cont(0.5) within group (order by extract(epoch from wait)) / 60)
                     from first_reply where side = 'id' and wait is not null)),
        'funnel', jsonb_build_object(
            'verified', (select count(*) from cohort),
            'requested', (select count(*) from cohort k where exists (
                select 1 from public.conversations c where c.requested_by = k.id)),
            'accepted', (select count(*) from cohort k where exists (
                select 1 from public.conversation_members cm join public.conversations c on c.id = cm.conversation_id
                where cm.user_id = k.id and c.status = 'accepted')),
            'ten_messages', (select count(*) from cohort k where exists (
                select 1 from public.conversation_members cm
                where cm.user_id = k.id
                  and (select count(*) from public.messages m where m.conversation_id = cm.conversation_id) >= 10)),
            'called', (select count(*) from cohort k where exists (
                select 1 from public.calls c where c.answered_at is not null and k.id in (c.caller_id, c.callee_id)))),
        'call_quality', jsonb_build_object(
            'total', (select count(*) from calls_in),
            'unanswered', (select count(*) from calls_in where status in ('missed', 'declined', 'cancelled')),
            'answered', (select count(*) from calls_in where answered_at is not null),
            'short', (select count(*) from calls_in where answered_at is not null and ended_at is not null
                        and ended_at - answered_at < interval '1 minute'),
            'median_minutes', (select round((percentile_cont(0.5) within group (
                                   order by extract(epoch from ended_at - answered_at)) / 60)::numeric, 1)
                               from calls_in where answered_at is not null and ended_at is not null))
    ) into result;
    return result;
end;
$$;

-- Fidélisation : conversations vivantes, activation, réciprocité, durée des partenariats, progrès, segments.
-- « Revenu à J7 / J30 » = la personne a rouvert l'app au moins 7 / 30 jours après son inscription.
create or replace function public.admin_retention()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
    result jsonb;
begin
    perform public.admin_require('support');
    with natives as (
        select l.user_id, l.language_code from public.user_languages l where l.is_native),
    two_way as (
        select c.id, c.created_at, c.requested_by,
               min(m.created_at) filter (where m.sender_id <> c.requested_by) as first_reply,
               max(m.created_at) as last_at
        from public.conversations c join public.messages m on m.conversation_id = c.id
        where c.status = 'accepted'
        group by c.id, c.created_at, c.requested_by
        having count(distinct m.sender_id) >= 2),
    signups as (
        select p.id, p.created_at, p.last_seen_at, p.country_code,
               (select l.level::text from public.user_languages l where l.user_id = p.id and not l.is_native
                order by l.level limit 1) as level,
               exists (select 1 from public.conversation_members cm
                       where cm.user_id = p.id
                         and (select count(distinct m.sender_id) from public.messages m
                              where m.conversation_id = cm.conversation_id
                                and m.created_at < p.created_at + interval '48 hours') >= 2) as activated,
               exists (select 1 from public.messages m where m.sender_id = p.id
                       and m.created_at < p.created_at + interval '48 hours') as wrote
        from public.profiles p where p.created_at > now() - interval '120 days'),
    replies as (
        select m.created_at,
               exists (select 1 from public.messages r where r.conversation_id = m.conversation_id
                       and r.sender_id is distinct from m.sender_id
                       and r.created_at > m.created_at and r.created_at <= m.created_at + interval '24 hours') as ok
        from public.messages m
        where m.created_at > now() - interval '60 days' and m.created_at < now() - interval '24 hours'
          and m.sender_id is not null),
    week_senders as (
        select m.sender_id, count(distinct (m.created_at at time zone 'Europe/Paris')::date) as days
        from public.messages m where m.created_at > now() - interval '7 days' and m.sender_id is not null
        group by m.sender_id),
    lengths as (
        select extract(epoch from t.last_at - t.created_at) / 86400 as d from two_way t),
    segs as (
        select s.*, s.created_at < now() - interval '48 hours' as e48,
               s.created_at < now() - interval '7 days' as e7,
               s.created_at < now() - interval '30 days' as e30
        from signups s where s.created_at > now() - interval '90 days')
    select jsonb_build_object(
        'live', (select count(*) from (select m.conversation_id from public.messages m
                  where m.created_at > now() - interval '7 days' group by 1 having count(distinct m.sender_id) >= 2) x),
        'live_prev', (select count(*) from (select m.conversation_id from public.messages m
                       where m.created_at between now() - interval '14 days' and now() - interval '7 days'
                       group by 1 having count(distinct m.sender_id) >= 2) x),
        'activated_48h', (select round(100.0 * count(*) filter (where activated) / nullif(count(*), 0))
                          from signups where created_at between now() - interval '30 days' and now() - interval '48 hours'),
        'reply_24h', (select round(100.0 * count(*) filter (where ok) / nullif(count(*), 0))
                      from replies where created_at > now() - interval '30 days'),
        'reply_24h_prev', (select round(100.0 * count(*) filter (where ok) / nullif(count(*), 0))
                           from replies where created_at <= now() - interval '30 days'),
        'long_partnerships', (select round(100.0 * count(*) filter (where d > 14) / nullif(count(*), 0)) from lengths),
        'median_days', (select round(percentile_cont(0.5) within group (order by d)::numeric) from lengths),
        'aha', (select jsonb_build_object(
                    'two_way', round(100.0 * count(*) filter (where activated and last_seen_at >= created_at + interval '30 days')
                                     / nullif(count(*) filter (where activated), 0)),
                    'no_reply', round(100.0 * count(*) filter (where wrote and not activated and last_seen_at >= created_at + interval '30 days')
                                      / nullif(count(*) filter (where wrote and not activated), 0)),
                    'silent', round(100.0 * count(*) filter (where not wrote and not activated and last_seen_at >= created_at + interval '30 days')
                                    / nullif(count(*) filter (where not wrote and not activated), 0)),
                    'sample', count(*))
                from signups where created_at < now() - interval '30 days'),
        'first_reply_minutes', jsonb_build_object(
            'all', (select round(percentile_cont(0.5) within group (order by extract(epoch from first_reply - created_at)) / 60)
                      from two_way where created_at > now() - interval '30 days'),
            'fr', (select round(percentile_cont(0.5) within group (order by extract(epoch from t.first_reply - t.created_at)) / 60)
                     from two_way t join natives n on n.user_id = t.requested_by and n.language_code = 'fr'
                    where t.created_at > now() - interval '30 days'),
            'id', (select round(percentile_cont(0.5) within group (order by extract(epoch from t.first_reply - t.created_at)) / 60)
                     from two_way t join natives n on n.user_id = t.requested_by and n.language_code = 'id'
                    where t.created_at > now() - interval '30 days')),
        'ghosting', (select round(100.0 * count(*) filter (where t.last_at < now() - interval '7 days'
                                  and not exists (select 1 from public.blocks b
                                                  join public.conversation_members x on x.conversation_id = t.id and x.user_id = b.blocker_id
                                                  join public.conversation_members y on y.conversation_id = t.id and y.user_id = b.blocked_id))
                            / nullif(count(*), 0))
                     from two_way t where t.created_at > now() - interval '90 days'),
        'lengths', jsonb_build_array(
            jsonb_build_object('bucket', '< 1 j', 'part', (select round(100.0 * count(*) filter (where d < 1) / nullif(count(*), 0)) from lengths)),
            jsonb_build_object('bucket', '1-3 j', 'part', (select round(100.0 * count(*) filter (where d >= 1 and d < 4) / nullif(count(*), 0)) from lengths)),
            jsonb_build_object('bucket', '4-7 j', 'part', (select round(100.0 * count(*) filter (where d >= 4 and d < 8) / nullif(count(*), 0)) from lengths)),
            jsonb_build_object('bucket', '1-2 sem', 'part', (select round(100.0 * count(*) filter (where d >= 8 and d < 15) / nullif(count(*), 0)) from lengths)),
            jsonb_build_object('bucket', '2-4 sem', 'part', (select round(100.0 * count(*) filter (where d >= 15 and d < 31) / nullif(count(*), 0)) from lengths)),
            jsonb_build_object('bucket', '> 1 mois', 'part', (select round(100.0 * count(*) filter (where d >= 31) / nullif(count(*), 0)) from lengths))),
        'corrections_week', (select count(*) from public.messages m where m.kind = 'correction' and m.created_at > now() - interval '7 days'),
        'corrections_per_member', (select round((select count(*) from public.messages m where m.kind = 'correction'
                                                  and m.created_at > now() - interval '7 days')::numeric
                                                / nullif((select count(*) from week_senders), 0), 1)),
        'streaks', (select round(100.0 * count(*) filter (where days >= 7) / nullif(count(*), 0)) from week_senders),
        'pairs_with_call', (select round(100.0 * count(*) filter (where exists (
                                select 1 from public.calls c where c.conversation_id = t.id and c.answered_at is not null))
                            / nullif(count(*), 0)) from two_way t),
        'exit_reasons', (select coalesce(jsonb_agg(jsonb_build_object('reason', reason, 'n', n) order by n desc), '[]')
                         from (select e.reason, count(*) n from public.exit_reasons e
                               where e.at > now() - interval '30 days' group by 1) x),
        'segments', jsonb_build_object(
            'pays', (select coalesce(jsonb_agg(jsonb_build_object(
                         'name', name, 'signups', n, 'activated', act, 'd7', d7, 'd30', d30) order by n desc), '[]')
                     from (select coalesce(country_code::text, '—') as name, count(*) n,
                                  round(100.0 * count(*) filter (where e48 and activated) / nullif(count(*) filter (where e48), 0)) act,
                                  round(100.0 * count(*) filter (where e7 and last_seen_at >= created_at + interval '7 days') / nullif(count(*) filter (where e7), 0)) d7,
                                  round(100.0 * count(*) filter (where e30 and last_seen_at >= created_at + interval '30 days') / nullif(count(*) filter (where e30), 0)) d30
                           from segs group by 1) x),
            'niveau', (select coalesce(jsonb_agg(jsonb_build_object(
                           'name', name, 'signups', n, 'activated', act, 'd7', d7, 'd30', d30) order by name), '[]')
                       from (select coalesce(level, '—') as name, count(*) n,
                                    round(100.0 * count(*) filter (where e48 and activated) / nullif(count(*) filter (where e48), 0)) act,
                                    round(100.0 * count(*) filter (where e7 and last_seen_at >= created_at + interval '7 days') / nullif(count(*) filter (where e7), 0)) d7,
                                    round(100.0 * count(*) filter (where e30 and last_seen_at >= created_at + interval '30 days') / nullif(count(*) filter (where e30), 0)) d30
                             from segs group by 1) x))
    ) into result;
    return result;
end;
$$;

-- Risque de départ : des signaux simples, additionnés. Aucune décision automatique : l'équipe relance.
create or replace function public.admin_churn_risk(p_limit int default 100)
returns table (id uuid, name text, score int, signals text[], action text)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    with base as (
        select p.id, p.first_name, p.last_seen_at,
               (select count(*) from public.conversations c where c.requested_by = p.id and c.status = 'requested'
                  and c.created_at < now() - interval '48 hours')::int as unanswered,
               (select max(c.last_message_at) from public.conversation_members cm
                  join public.conversations c on c.id = cm.conversation_id
                 where cm.user_id = p.id and c.status = 'accepted') as last_live,
               exists (select 1 from public.blocks b where b.blocked_id = p.id
                       and b.created_at > now() - interval '14 days') as blocked,
               exists (select 1 from public.conversation_members cm
                       join public.conversations c on c.id = cm.conversation_id and c.status = 'accepted'
                       join public.conversation_members o on o.conversation_id = cm.conversation_id and o.user_id <> cm.user_id
                       join public.profiles op on op.id = o.user_id
                       where cm.user_id = p.id and op.last_seen_at < now() - interval '14 days'
                         and c.last_message_at > now() - interval '45 days') as partner_gone,
               coalesce((select not n.messages from public.notification_prefs n where n.user_id = p.id), false) as muted
        from public.profiles p
        where p.is_verified and p.created_at < now() - interval '3 days'
          and p.last_seen_at > now() - interval '30 days'),
    scored as (
        select b.*,
               (b.last_live is null or b.last_live < now() - interval '7 days') as alone,
               least(100,
                   case when b.unanswered >= 2 then 25 else 0 end
                 + case when b.last_live is null or b.last_live < now() - interval '7 days' then 25 else 0 end
                 + case when b.blocked then 20 else 0 end
                 + case when b.partner_gone then 15 else 0 end
                 + case when b.muted then 10 else 0 end
                 + case when b.last_seen_at < now() - interval '5 days' then 20 else 0 end) as total
        from base b)
    select s.id, s.first_name, s.total,
           array_remove(array[
               case when s.unanswered >= 2 then s.unanswered || ' demandes sans réponse' end,
               case when s.last_live is null then 'aucune discussion'
                    when s.alone then 'seul depuis ' || extract(day from now() - s.last_live)::int || ' j' end,
               case when s.blocked then 'bloqué par un partenaire' end,
               case when s.partner_gone then 'partenaire parti' end,
               case when s.muted then 'notifications coupées' end,
               case when s.last_seen_at < now() - interval '5 days'
                    then 'absent depuis ' || extract(day from now() - s.last_seen_at)::int || ' j' end], null),
           case when s.blocked then 'Message de soutien'
                when s.alone or s.partner_gone or s.unanswered >= 2 then 'Suggérer un partenaire'
                else 'Relancer' end
    from scored s
    where s.total >= 50
    order by s.total desc, s.last_seen_at
    limit least(greatest(p_limit, 1), 500);
end;
$$;

-- Calendrier des pics : messages et signalements par jour de la semaine et par heure (Paris), 4 semaines.
create or replace function public.admin_heatmap()
returns table (dow int, hour int, messages int, reports int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    with m as (
        select (extract(isodow from x.created_at at time zone 'Europe/Paris')::int - 1) d,
               extract(hour from x.created_at at time zone 'Europe/Paris')::int h, count(*)::int n
        from public.messages x where x.created_at > now() - interval '28 days' group by 1, 2),
    r as (
        select (extract(isodow from x.created_at at time zone 'Europe/Paris')::int - 1) d,
               extract(hour from x.created_at at time zone 'Europe/Paris')::int h, count(*)::int n
        from public.reports x where x.created_at > now() - interval '28 days' group by 1, 2)
    select g.d, hh.h, coalesce(m.n, 0), coalesce(r.n, 0)
    from generate_series(0, 6) as g(d) cross join generate_series(0, 23) as hh(h)
    left join m on m.d = g.d and m.h = hh.h
    left join r on r.d = g.d and r.h = hh.h;
end;
$$;

-- Alertes métier : les chiffres qui disent que l'app va mal même quand tout fonctionne.
-- Les règles sont fixes ici ; l'équipe choisit lesquelles sont actives et qui prévenir (réglage business_alerts).
create table if not exists public.business_alert_events (
    id bigint generated always as identity primary key,
    alert_id text not null,
    at timestamptz not null default now(),
    value text not null,
    emailed_at timestamptz
);
create index if not exists business_alert_events_idx on public.business_alert_events (alert_id, at desc);
alter table public.business_alert_events enable row level security;
revoke all on public.business_alert_events from public, anon, authenticated;
grant select, update on public.business_alert_events to service_role;

-- Calcul brut, sans contrôle de rôle : appelé par admin_business_alerts et par la tâche planifiée.
create or replace function public.business_alert_values()
returns table (id text, value numeric, current text, near boolean, triggered boolean)
language plpgsql stable security definer set search_path = '' as $$
declare
    id_now int; id_prev int; change numeric;
    fr_n int; id_n int; ratio numeric;
    reports_h int;
    selfies int; oldest_h int;
    isolated int;
    costs jsonb; cost numeric;
begin
    select count(*) filter (where p.created_at > now() - interval '3 days'),
           count(*) filter (where p.created_at <= now() - interval '3 days')
      into id_now, id_prev
    from public.profiles p join public.user_languages l on l.user_id = p.id and l.is_native and l.language_code = 'id'
    where p.created_at > now() - interval '6 days';
    change := case when id_prev > 0 then round(100.0 * (id_now - id_prev) / id_prev) end;

    select count(*) filter (where n.language_code = 'fr'), count(*) filter (where n.language_code = 'id')
      into fr_n, id_n
    from public.profiles p join public.user_languages n on n.user_id = p.id and n.is_native
    where p.last_seen_at > now() - interval '30 days';
    ratio := case when id_n > 0 then round(fr_n::numeric / id_n, 2) end;

    select count(*) into reports_h from public.reports r where r.created_at > now() - interval '1 hour';
    select count(*), extract(epoch from now() - min(v.submitted_at))::int / 3600
      into selfies, oldest_h from public.selfie_verifications v where v.status = 'pending';
    select count(*) into isolated from public.profiles p
    where p.is_verified and p.created_at < now() - interval '3 days' and p.last_seen_at > now() - interval '14 days'
      and not exists (select 1 from public.conversation_members m join public.conversations c on c.id = m.conversation_id
                      where m.user_id = p.id and c.status = 'accepted' and c.last_message_at > now() - interval '7 days');
    select s.value into costs from public.app_settings s where s.key = 'monthly_costs';
    select sum((i ->> 'value')::numeric) into cost from jsonb_array_elements(coalesce(costs -> 'items', '[]')) i
    where jsonb_typeof(i -> 'value') = 'number';

    return query values
        ('al-1', change, coalesce(case when change > 0 then '+' else '' end || change || ' %', '—'),
         coalesce(change < -20, false), coalesce(change < -30, false)),
        ('al-2', ratio, coalesce(replace(ratio::text, '.', ','), '—'),
         coalesce(ratio >= 1.7, false), coalesce(ratio > 2, false)),
        ('al-3', reports_h::numeric, reports_h || ' / h', reports_h > 7, reports_h > 10),
        ('al-4', selfies::numeric, selfies || coalesce(' · ' || oldest_h || ' h', ''),
         selfies > 20 or coalesce(oldest_h > 12, false), selfies > 30 or coalesce(oldest_h > 24, false)),
        ('al-5', isolated::numeric, isolated::text, isolated > 80, isolated > 100),
        ('al-6', cost, coalesce(cost || ' $', '—'), coalesce(cost > 100, false), coalesce(cost > 120, false));
end;
$$;
revoke execute on function public.business_alert_values() from public, anon, authenticated;

create or replace function public.admin_business_alerts()
returns table (id text, current text, near boolean, triggered boolean, last_at timestamptz, last_value text)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select v.id, v.current, v.near, v.triggered, e.at, e.value
    from public.business_alert_values() v
    left join lateral (select x.at, x.value from public.business_alert_events x
                       where x.alert_id = v.id order by x.at desc limit 1) e on true;
end;
$$;

-- Toutes les heures : une alerte active qui se déclenche est notée (une fois par 24 h au plus) et part
-- sur le téléphone des membres de l'équipe qui ont aussi un compte dans l'app. L'e-mail part par « team-mail ».
create or replace function public.run_business_alerts()
returns int language plpgsql security definer set search_path = '' as $$
declare
    config jsonb;
    a record;
    n int := 0;
    names constant jsonb := '{"al-1": "Inscriptions indonésiennes", "al-2": "Ratio FR / ID", "al-3": "Pic de signalements",
                              "al-4": "Selfies en attente", "al-5": "Membres isolés", "al-6": "Coût du mois"}';
begin
    select s.value into config from public.app_settings s where s.key = 'business_alerts';
    for a in select v.* from public.business_alert_values() v where v.triggered loop
        continue when coalesce((config -> a.id ->> 'enabled')::boolean, true) is false;
        continue when exists (select 1 from public.business_alert_events e
                              where e.alert_id = a.id and e.at > now() - interval '24 hours');
        insert into public.business_alert_events (alert_id, value) values (a.id, a.current);
        n := n + 1;
        if coalesce(config -> a.id ->> 'channel', 'telephone') like 'telephone%' then
            insert into public.push_outbox (user_id, kind, dedupe_key, payload)
            select t.user_id, 'announcement', 'alert:' || a.id || ':' || t.user_id || ':' || current_date,
                   jsonb_build_object('title', 'Alerte Ziko : ' || (names ->> a.id), 'body', 'Valeur actuelle : ' || a.current)
            from public.admin_members t join public.profiles p on p.id = t.user_id
            on conflict (dedupe_key) do nothing;
        end if;
    end loop;
    return n;
end;
$$;
revoke execute on function public.run_business_alerts() from public, anon, authenticated;

-- Rapport du lundi : la semaine écoulée (lundi → dimanche, heure de Paris) et la précédente.
create table if not exists public.weekly_report_runs (
    week date primary key,
    sent_at timestamptz not null default now(),
    recipients int not null default 0
);
alter table public.weekly_report_runs enable row level security;
revoke all on public.weekly_report_runs from public, anon, authenticated;
grant select, insert, update on public.weekly_report_runs to service_role;

create or replace function public.weekly_report_data()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
    w1 timestamptz := date_trunc('week', now() at time zone 'Europe/Paris') at time zone 'Europe/Paris';
    w0 timestamptz := w1 - interval '7 days';
    wp timestamptz := w0 - interval '7 days';
    costs jsonb;
    result jsonb;
begin
    select s.value into costs from public.app_settings s where s.key = 'monthly_costs';
    select jsonb_build_object(
        'week_start', (w0 at time zone 'Europe/Paris')::date,
        'week_end', (w1 at time zone 'Europe/Paris')::date - 1,
        'active', (select count(distinct m.sender_id) from public.messages m where m.created_at >= w0 and m.created_at < w1),
        'active_prev', (select count(distinct m.sender_id) from public.messages m where m.created_at >= wp and m.created_at < w0),
        'signups', (select count(*) from public.profiles p where p.created_at >= w0 and p.created_at < w1),
        'signups_prev', (select count(*) from public.profiles p where p.created_at >= wp and p.created_at < w0),
        'calls', (select count(*) from public.calls c where c.answered_at >= w0 and c.answered_at < w1),
        'calls_prev', (select count(*) from public.calls c where c.answered_at >= wp and c.answered_at < w0),
        'departures', (select count(*) from public.account_deletions d where d.deleted_at >= w0 and d.deleted_at < w1),
        'departures_prev', (select count(*) from public.account_deletions d where d.deleted_at >= wp and d.deleted_at < w0),
        'queues', jsonb_build_object(
            'selfies', (select count(*) from public.selfie_verifications v where v.status = 'pending'),
            'reports', (select count(*) from public.reports r where r.status = 'open'),
            'appeals', (select count(*) from public.support_tickets t where t.status = 'open'),
            'gdpr', (select count(*) from public.gdpr_requests g where g.state <> 'done')),
        'ratio', (select v.value from public.business_alert_values() v where v.id = 'al-2'),
        'isolated', (select v.value from public.business_alert_values() v where v.id = 'al-5'),
        'cost', (select v.value from public.business_alert_values() v where v.id = 'al-6'),
        'budget', (costs ->> 'budget')::numeric,
        'alerts', (select coalesce(jsonb_agg(jsonb_build_object('alert', e.alert_id, 'value', e.value, 'at', e.at) order by e.at), '[]')
                   from public.business_alert_events e where e.at >= w0 and e.at < w1)
    ) into result;
    return result;
end;
$$;
revoke execute on function public.weekly_report_data() from public, anon, authenticated;
grant execute on function public.weekly_report_data() to service_role;

create or replace function public.admin_weekly_report()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return public.weekly_report_data();
end;
$$;

-- Destinataires du rapport et des alertes par e-mail (lu par la fonction Edge « team-mail »).
create or replace function public.team_mail_recipients(p_kind text)
returns table (user_id uuid, display_name text, email text)
language sql stable security definer set search_path = '' as $$
    select t.user_id, t.display_name, u.email::text
    from public.admin_members t join auth.users u on u.id = t.user_id
    cross join (select coalesce((select s.value from public.app_settings s where s.key = 'weekly_report'), '{}') as v) cfg
    where u.email is not null
      and case when jsonb_array_length(coalesce(cfg.v -> 'recipients', '[]')) > 0
               then (cfg.v -> 'recipients') ? t.user_id::text
               else t.role = 'admin' end
      and (p_kind <> 'weekly' or coalesce((cfg.v ->> 'enabled')::boolean, true));
$$;
revoke execute on function public.team_mail_recipients(text) from public, anon, authenticated;
grant execute on function public.team_mail_recipients(text) to service_role;
grant execute on function public.business_alert_values() to service_role;

-- Communauté : membres vérifiés sans aucune discussion acceptée depuis 7 jours.
create or replace function public.admin_isolated()
returns table (id uuid, name text, native text, learning text, level text, city text, joined timestamptz, requests int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select p.id, p.first_name,
           (select l.language_code from public.user_languages l where l.user_id = p.id and l.is_native limit 1),
           (select l.language_code from public.user_languages l where l.user_id = p.id and not l.is_native limit 1),
           (select l.level::text from public.user_languages l where l.user_id = p.id and not l.is_native limit 1),
           p.city, p.created_at,
           (select count(*) from public.conversations c where c.requested_by = p.id)::int
    from public.profiles p
    where p.is_verified and p.created_at < now() - interval '3 days'
      and p.last_seen_at > now() - interval '14 days'
      and not exists (select 1 from public.conversation_members m join public.conversations c on c.id = m.conversation_id
                      where m.user_id = p.id and c.status = 'accepted' and c.last_message_at > now() - interval '7 days')
    order by p.created_at limit 100;
end;
$$;

-- Ménage RGPD fait la nuit, pour l'écran « Durées de conservation ».
create or replace function public.admin_retention_runs()
returns table (job text, last_run timestamptz, status text)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select j.jobname::text, max(d.start_time), (array_agg(d.status order by d.start_time desc))[1]::text
    from cron.job j left join cron.job_run_details d on d.jobid = j.jobid
    group by j.jobname;
exception when others then
    return; -- pg_cron absent (base locale)
end;
$$;

-- Sondes calculées dans la base, mises à jour à chaque ouverture de l'écran. Les autres sondes
-- (LiveKit, push, stores…) sont écrites par la tâche de surveillance avec la clé service_role.
create or replace function public.admin_refresh_live_probes()
returns void language plpgsql security definer set search_path = '' as $$
declare
    backlog int;
    oldest interval;
    started timestamptz := clock_timestamp();
    size_gb numeric;
    plan_gb numeric := 8; -- forfait Supabase Pro
    last_purge timestamptz;
    purge_status text;
begin
    perform public.admin_require('support');

    perform 1 from public.profiles limit 1;
    update public.service_probes set state = 'ok',
           value = greatest(1, extract(milliseconds from clock_timestamp() - started)::int) || ' ms',
           sub = 'requête de contrôle', checked_at = now()
    where id = 'db';

    select count(*), now() - min(o.created_at) into backlog, oldest from public.push_outbox o where o.sent_at is null;
    update public.service_probes set
        state = case when backlog > 500 or oldest > interval '30 minutes' then 'down'
                     when backlog > 100 or oldest > interval '5 minutes' then 'warn' else 'ok' end,
        value = backlog || ' tâche' || case when backlog > 1 then 's' else '' end,
        sub = case when backlog = 0 then 'file vide' else 'plus ancienne : ' || to_char(oldest, 'HH24"h"MI') end,
        checked_at = now()
    where id = 'queue';

    size_gb := round(pg_database_size(current_database()) / 1024.0 ^ 3, 1);
    update public.service_probes set
        state = case when size_gb / plan_gb >= 0.8 then 'warn' else 'ok' end,
        value = replace(size_gb::text, '.', ',') || ' / ' || plan_gb || ' Go',
        sub = round(100 * size_gb / plan_gb) || ' %', usage = round(100 * size_gb / plan_gb), checked_at = now()
    where id = 'q-db';

    begin
        select d.start_time, d.status into last_purge, purge_status
        from cron.job j join cron.job_run_details d on d.jobid = j.jobid
        where j.jobname = 'kiko-privacy-cleanup' order by d.start_time desc limit 1;
        update public.service_probes set
            state = case when last_purge is null then 'unknown'
                         when purge_status <> 'succeeded' or last_purge < now() - interval '26 hours' then 'warn' else 'ok' end,
            value = coalesce(to_char(last_purge at time zone 'Europe/Paris', 'DD/MM HH24:MI'), 'jamais'),
            sub = coalesce(purge_status, '—'), checked_at = now()
        where id = 'purge';
    exception when others then
        null; -- pg_cron absent (base locale)
    end;
exception when undefined_table then
    null;
end;
$$;

-- Même découpage que l'écran : 27 sondes en 5 couches.
insert into public.service_probes (id, layer, name) values
    ('db', 'Supabase', 'Base de données'),
    ('auth', 'Supabase', 'Connexion (Auth)'),
    ('storage', 'Supabase', 'Stockage photos'),
    ('realtime', 'Supabase', 'Temps réel (chat)'),
    ('edge', 'Supabase', 'Edge Functions'),
    ('queue', 'Supabase', 'Files d''attente'),
    ('lk-eu', 'Services externes', 'LiveKit Europe'),
    ('lk-sg', 'Services externes', 'LiveKit Singapour'),
    ('powersync', 'Services externes', 'PowerSync'),
    ('push', 'Services externes', 'Notifications push'),
    ('email', 'Services externes', 'E-mails'),
    ('purge', 'Filets de sécurité', 'Purge des données'),
    ('backup', 'Filets de sécurité', 'Sauvegarde'),
    ('domain', 'Filets de sécurité', 'Domaine et certificat'),
    ('scans', 'Filets de sécurité', 'Scans de sécurité'),
    ('q-db', 'Quotas des forfaits', 'Base de données (taille)'),
    ('q-storage', 'Quotas des forfaits', 'Stockage photos (quota)'),
    ('q-bw', 'Quotas des forfaits', 'Bande passante'),
    ('q-lk', 'Quotas des forfaits', 'Minutes LiveKit'),
    ('q-deepl', 'Quotas des forfaits', 'DeepL (caractères)'),
    ('crash-a', 'App et sécurité', 'Plantages Android'),
    ('crash-i', 'App et sécurité', 'Plantages iOS'),
    ('api', 'App et sécurité', 'Erreurs de l''API'),
    ('attack', 'App et sécurité', 'Signes d''attaque'),
    ('deliver', 'App et sécurité', 'Délivrabilité e-mails'),
    ('push-ok', 'App et sécurité', 'Notifications push'),
    ('stores', 'App et sécurité', 'Stores')
on conflict (id) do nothing;

---------------------------------------------------------------------------
-- 12. Actions du tableau de bord
---------------------------------------------------------------------------
-- Sanction sur un membre, depuis un signalement ou sa fiche.
create or replace function public.admin_sanction(
    p_user uuid, p_kind text, p_reason text, p_explanation text default '', p_days int default null, p_report uuid default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    s uuid;
    name text;
    until timestamptz;
    actor text;
begin
    perform public.admin_require(case when p_kind = 'ban' then 'admin' else 'moderator' end::public.admin_role);
    if p_kind not in ('warning', 'hide', 'suspension', 'ban', 'limit') then raise exception 'invalid sanction'; end if;
    select p.first_name into name from public.profiles p where p.id = p_user;
    if name is null then raise exception 'unknown member'; end if;
    if exists (select 1 from public.admin_members m where m.user_id = p_user) then
        raise exception 'cannot sanction a team member';
    end if;
    select m.display_name into actor from public.admin_members m where m.user_id = auth.uid();
    until := case when p_kind = 'suspension' then now() + make_interval(days => coalesce(p_days, 7)) end;

    insert into public.sanctions (user_id, kind, reason, explanation, report_id, decided_by, decided_by_name, ends_at)
    values (p_user, p_kind, coalesce(p_reason, ''), coalesce(p_explanation, ''), p_report, auth.uid(), actor, until)
    returning id into s;

    if p_kind = 'suspension' then
        update auth.users set banned_until = until where id = p_user;
    elsif p_kind = 'ban' then
        update auth.users set banned_until = now() + interval '100 years' where id = p_user;
        insert into public.banned_email_hashes (hash, sanction_id)
        select public.email_hash(u.email), s from auth.users u where u.id = p_user and u.email is not null
        on conflict (hash) do nothing;
    end if;

    if p_report is not null then
        update public.reports set status = 'reviewed', decision = p_kind, explanation = p_explanation,
               decided_by = auth.uid(), decided_at = now()
         where id = p_report;
    end if;

    perform public.admin_log('sanction', p_user, name, coalesce(p_reason, ''),
        jsonb_build_object('kind', p_kind, 'days', p_days, 'report', p_report, 'sanction', s));
    return s;
end;
$$;

-- Lever une sanction (annulation juste après, ou recours accepté).
drop function if exists public.admin_lift_sanction(uuid, text);
create or replace function public.admin_lift_sanction(p_sanction uuid, p_reason text default '', p_reopen boolean default true)
returns void language plpgsql security definer set search_path = '' as $$
declare
    s public.sanctions;
begin
    perform public.admin_require('moderator');
    select * into s from public.sanctions where id = p_sanction and lifted_at is null;
    if s.id is null then raise exception 'no active sanction'; end if;
    if s.kind = 'ban' then perform public.admin_require('admin'); end if;
    update public.sanctions set lifted_at = now(), lifted_by = auth.uid() where id = p_sanction;
    if s.kind in ('suspension', 'ban') and not exists (
        select 1 from public.sanctions x where x.user_id = s.user_id and x.id <> s.id and x.lifted_at is null
          and x.kind in ('suspension', 'ban') and (x.ends_at is null or x.ends_at > now())) then
        update auth.users set banned_until = null where id = s.user_id;
    end if;
    if s.kind = 'ban' then
        delete from public.banned_email_hashes where sanction_id = s.id;
    end if;
    if p_reopen and s.report_id is not null then
        update public.reports set status = 'open', decision = null, decided_by = null, decided_at = null
        where id = s.report_id;
    end if;
    perform public.admin_log('sanction', s.user_id, (select p.first_name from public.profiles p where p.id = s.user_id),
        coalesce(nullif(p_reason, ''), 'Sanction levée'), jsonb_build_object('lifted', s.id, 'kind', s.kind));
end;
$$;

-- Classer des signalements sans suite, ou les rouvrir (bouton « Annuler »).
create or replace function public.admin_set_reports(p_ids uuid[], p_open boolean, p_reason text default '')
returns void language plpgsql security definer set search_path = '' as $$
declare
    r record;
begin
    perform public.admin_require('moderator');
    for r in select x.id, x.reported_id, p.first_name from public.reports x
             left join public.profiles p on p.id = x.reported_id where x.id = any(p_ids) loop
        update public.reports set
            status = case when p_open then 'open' else 'dismissed' end,
            decision = case when p_open then null else 'dismissed' end,
            decided_by = case when p_open then null else auth.uid() end,
            decided_at = case when p_open then null else now() end
        where id = r.id;
        perform public.admin_log('sanction', r.reported_id, coalesce(r.first_name, 'compte supprimé'),
            case when p_open then 'Signalement rouvert' else coalesce(nullif(p_reason, ''), 'Classé sans suite') end,
            jsonb_build_object('report', r.id));
    end loop;
end;
$$;

-- Décision sur un selfie. « retry » demande une nouvelle photo, « rejected » refuse.
-- Renvoie le chemin de la photo pour que le serveur l'efface du stockage.
create or replace function public.admin_decide_selfie(p_id uuid, p_decision text, p_reason text default null)
returns text language plpgsql security definer set search_path = '' as $$
declare
    v public.selfie_verifications;
    name text;
begin
    perform public.admin_require('moderator');
    if p_decision not in ('approved', 'retry', 'rejected', 'pending') then raise exception 'invalid decision'; end if;
    select * into v from public.selfie_verifications where id = p_id;
    if v.id is null then raise exception 'unknown verification'; end if;
    if p_decision = 'pending' then
        -- Annuler juste après une décision : seulement si la photo n'a pas encore été effacée.
        if v.selfie_path is null then raise exception 'selfie already erased'; end if;
        update public.selfie_verifications set status = 'pending', reason = null, decided_at = null, decided_by = null where id = p_id;
        update public.profiles set is_verified = false where id = v.user_id and v.status = 'approved';
    else
        if v.status <> 'pending' then raise exception 'already decided'; end if;
        update public.selfie_verifications set status = p_decision, reason = p_reason, decided_at = now(), decided_by = auth.uid()
        where id = p_id;
        if p_decision = 'approved' then
            update public.profiles set is_verified = true where id = v.user_id;
        end if;
    end if;
    select p.first_name into name from public.profiles p where p.id = v.user_id;
    perform public.admin_log('verification', v.user_id, name, coalesce(p_reason, ''),
        jsonb_build_object('decision', p_decision, 'verification', p_id));
    return v.selfie_path;
end;
$$;

-- La photo est effacée du stockage : on oublie son chemin.
create or replace function public.admin_forget_selfie(p_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('moderator');
    update public.selfie_verifications set selfie_path = null where id = p_id and status <> 'pending';
end;
$$;

-- Recours et support : assignation (garde-fou DSA) et réponse.
create or replace function public.admin_assign_ticket(p_ticket uuid, p_to uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare
    t public.support_tickets;
begin
    perform public.admin_require('support');
    select * into t from public.support_tickets where id = p_ticket;
    if t.id is null then raise exception 'unknown ticket'; end if;
    if p_to is not null and not exists (select 1 from public.admin_members m where m.user_id = p_to) then
        raise exception 'unknown team member';
    end if;
    if t.kind = 'appeal' and p_to is not null and exists (
        select 1 from public.sanctions s where s.id = t.sanction_id and s.decided_by = p_to) then
        raise exception 'appeal must be reviewed by someone else' using errcode = '42501';
    end if;
    update public.support_tickets set assigned_to = p_to where id = p_ticket;
    perform public.admin_log('appeal', t.user_id, t.member_label, 'Assignation',
        jsonb_build_object('ticket', p_ticket, 'to', p_to));
end;
$$;

create or replace function public.admin_answer_ticket(p_ticket uuid, p_reply text, p_outcome text default null)
returns void language plpgsql security definer set search_path = '' as $$
declare
    t public.support_tickets;
    sanction_author uuid;
begin
    perform public.admin_require(case when p_outcome is not null then 'moderator' else 'support' end::public.admin_role);
    select * into t from public.support_tickets where id = p_ticket;
    if t.id is null then raise exception 'unknown ticket'; end if;
    if p_reply is null or char_length(btrim(p_reply)) = 0 then raise exception 'empty reply'; end if;
    if t.kind = 'appeal' then
        select s.decided_by into sanction_author from public.sanctions s where s.id = t.sanction_id;
        if sanction_author = auth.uid() then
            raise exception 'appeal must be reviewed by someone else' using errcode = '42501';
        end if;
        if p_outcome not in ('upheld', 'overturned') then raise exception 'appeal needs an outcome'; end if;
    end if;
    update public.support_tickets set status = 'answered', reply = btrim(p_reply), replied_at = now(),
           replied_by = auth.uid(), outcome = p_outcome
    where id = p_ticket;
    if p_outcome = 'overturned' and t.sanction_id is not null then
        perform public.admin_lift_sanction(t.sanction_id, 'Recours accepté', false);
    end if;
    perform public.admin_log('appeal', t.user_id, t.member_label, coalesce(p_outcome, 'Réponse envoyée'),
        jsonb_build_object('ticket', p_ticket));
end;
$$;

-- RGPD : cocher une étape, préparer l'export, terminer.
create or replace function public.admin_gdpr_step(p_request uuid, p_step int, p_done boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare
    g public.gdpr_requests;
begin
    perform public.admin_require('moderator');
    select * into g from public.gdpr_requests where id = p_request;
    if g.id is null then raise exception 'unknown request'; end if;
    update public.gdpr_requests
       set steps = jsonb_set(steps, array[p_step::text, 'done'], to_jsonb(p_done)),
           state = case when state = 'verification' then 'preparing' else state end
     where id = p_request;
    perform public.admin_log('gdpr', g.user_id, g.member_label, 'Étape ' || (p_step + 1) || case when p_done then ' faite' else ' décochée' end,
        jsonb_build_object('request', p_request));
end;
$$;

-- Avant une suppression : ni réquisition en cours, ni urgence ouverte sur ce compte.
create or replace function public.admin_gdpr_can_delete(p_request uuid)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    g public.gdpr_requests;
begin
    perform public.admin_require('admin');
    select * into g from public.gdpr_requests where id = p_request and kind = 'deletion' and state <> 'done';
    if g.id is null or g.user_id is null then raise exception 'nothing to delete'; end if;
    if exists (select 1 from public.legal_requests l where l.user_id = g.user_id and l.state = 'verification')
       or exists (select 1 from public.safety_cases s where s.user_id = g.user_id and s.status = 'open') then
        raise exception 'legal hold on this account';
    end if;
    perform public.admin_log('gdpr', g.user_id, g.member_label, 'Suppression lancée', jsonb_build_object('request', p_request));
    return g.user_id;
end;
$$;

create or replace function public.admin_gdpr_done(p_request uuid, p_note text default '')
returns void language plpgsql security definer set search_path = '' as $$
declare
    g public.gdpr_requests;
begin
    perform public.admin_require('moderator');
    select * into g from public.gdpr_requests where id = p_request;
    if g.id is null then raise exception 'unknown request'; end if;
    update public.gdpr_requests
       set state = 'done', completed_at = now(),
           steps = (select coalesce(jsonb_agg(e || '{"done": true}'), '[]') from jsonb_array_elements(steps) e)
     where id = p_request;
    perform public.admin_log('gdpr', g.user_id, g.member_label, coalesce(nullif(p_note, ''), 'Demande terminée'),
        jsonb_build_object('request', p_request, 'kind', g.kind));
end;
$$;

-- Export RGPD : ce que la personne a fourni ou produit (pas les messages des autres).
create or replace function public.admin_gdpr_export(p_request uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    g public.gdpr_requests;
    result jsonb;
begin
    perform public.admin_require('moderator');
    select * into g from public.gdpr_requests where id = p_request and kind in ('export', 'access');
    if g.id is null or g.user_id is null then raise exception 'nothing to export'; end if;
    select jsonb_build_object(
        'generated_at', now(),
        'profile', (select to_jsonb(p) - 'inactivity_warned_at' from public.profiles p where p.id = g.user_id),
        'languages', (select coalesce(jsonb_agg(to_jsonb(l) - 'user_id'), '[]') from public.user_languages l where l.user_id = g.user_id),
        'messages_sent', (select coalesce(jsonb_agg(jsonb_build_object('at', m.created_at, 'kind', m.kind, 'text', m.body) order by m.created_at), '[]')
                          from public.messages m where m.sender_id = g.user_id),
        'reports_made', (select coalesce(jsonb_agg(jsonb_build_object('at', r.created_at, 'reason', r.reason, 'details', r.details)), '[]')
                         from public.reports r where r.reporter_id = g.user_id),
        'sanctions', (select coalesce(jsonb_agg(jsonb_build_object('at', s.created_at, 'kind', s.kind, 'explanation', s.explanation)), '[]')
                      from public.sanctions s where s.user_id = g.user_id),
        'blocks', (select count(*) from public.blocks b where b.blocker_id = g.user_id),
        'notification_prefs', (select to_jsonb(n) - 'user_id' from public.notification_prefs n where n.user_id = g.user_id)
    ) into result;
    perform public.admin_log('gdpr', g.user_id, g.member_label, 'Export préparé', jsonb_build_object('request', p_request));
    return result;
end;
$$;

-- Urgences : cocher une étape, clore, ouvrir depuis un signalement.
create or replace function public.admin_safety_step(p_case uuid, p_step int, p_done boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare
    c public.safety_cases;
begin
    perform public.admin_require('moderator');
    select * into c from public.safety_cases where id = p_case;
    if c.id is null then raise exception 'unknown case'; end if;
    update public.safety_cases set steps = jsonb_set(steps, array[p_step::text, 'done'], to_jsonb(p_done)) where id = p_case;
    perform public.admin_log('security', c.user_id, c.member_label,
        (c.steps -> p_step ->> 'title') || case when p_done then ' : fait' else ' : décoché' end,
        jsonb_build_object('case', p_case));
end;
$$;

create or replace function public.admin_close_safety_case(p_case uuid, p_note text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    c public.safety_cases;
begin
    perform public.admin_require('moderator');
    select * into c from public.safety_cases where id = p_case;
    if c.id is null then raise exception 'unknown case'; end if;
    update public.safety_cases set status = 'closed', closed_at = now() where id = p_case;
    perform public.admin_log('security', c.user_id, c.member_label, coalesce(p_note, 'Urgence close'), jsonb_build_object('case', p_case));
end;
$$;

create or replace function public.admin_escalate_report(p_report uuid, p_title text, p_level text default 'critical')
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    r record;
    c uuid;
begin
    perform public.admin_require('moderator');
    select x.*, p.first_name as person, rp.first_name as reporter into r
    from public.reports x left join public.profiles p on p.id = x.reported_id left join public.profiles rp on rp.id = x.reporter_id
    where x.id = p_report;
    if r.id is null then raise exception 'unknown report'; end if;
    insert into public.safety_cases (user_id, member_label, reporter_label, report_id, title, level, original, steps)
    values (r.reported_id, coalesce(r.person, ''), coalesce(r.reporter, ''), r.id, p_title, p_level,
            (select string_agg(e ->> 'text', E'\n') from jsonb_array_elements(r.shared_messages) e where (e ->> 'reported')::boolean),
            '[{"title": "Appeler les secours du pays du membre", "detail": "119 en Indonésie, 112 en France", "done": false},
              {"title": "Envoyer au membre le message d''aide avec les numéros utiles", "detail": "modèle FR / ID", "done": false},
              {"title": "Prévenir les autorités (DSA, art. 18)", "detail": "formulaire Pharos ou police locale", "done": false},
              {"title": "Garder la conversation, ne rien supprimer", "detail": "gel automatique activé", "done": true},
              {"title": "Noter la décision et l''heure", "detail": "journal d''audit", "done": false}]')
    returning id into c;
    perform public.admin_log('security', r.reported_id, coalesce(r.person, ''), 'Urgence ouverte : ' || p_title, jsonb_build_object('case', c));
    return c;
end;
$$;

create or replace function public.admin_set_translation(p_case uuid, p_translation text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('moderator');
    update public.safety_cases set translation = p_translation where id = p_case;
end;
$$;

-- Mineurs : bloquer (suspension sans fin), classer majeur.
create or replace function public.admin_minor_decision(p_check uuid, p_state text)
returns void language plpgsql security definer set search_path = '' as $$
declare
    m public.minor_checks;
begin
    perform public.admin_require('moderator');
    if p_state not in ('blocked', 'cleared') then raise exception 'invalid state'; end if;
    select * into m from public.minor_checks where id = p_check;
    if m.id is null then raise exception 'unknown check'; end if;
    update public.minor_checks set state = p_state,
           erase_at = case when p_state = 'blocked' then now() + interval '48 hours' end
    where id = p_check;
    if p_state = 'blocked' and m.user_id is not null then
        update auth.users set banned_until = now() + interval '100 years' where id = m.user_id;
    end if;
    perform public.admin_log('security', m.user_id, m.member_label,
        case when p_state = 'blocked' then 'Mineur probable : compte bloqué' else 'Classé majeur' end,
        jsonb_build_object('check', p_check));
end;
$$;

create or replace function public.admin_flag_minor(p_user uuid)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    c uuid;
begin
    perform public.admin_require('moderator');
    insert into public.minor_checks (user_id, member_label, declared_age, source, source_label)
    select p.id, p.first_name, extract(year from age(p.birth_date))::int, 'selfie',
           coalesce((select m.display_name from public.admin_members m where m.user_id = auth.uid()), '') || ', depuis la fiche'
    from public.profiles p where p.id = p_user
    returning id into c;
    perform public.admin_log('security', p_user, (select p.first_name from public.profiles p where p.id = p_user),
        'Marqué mineur probable', jsonb_build_object('check', c));
    return c;
end;
$$;

-- Réquisitions.
create or replace function public.admin_create_legal_request(p_authority text, p_user uuid, p_label text)
returns text language plpgsql security definer set search_path = '' as $$
declare
    r text;
begin
    perform public.admin_require('admin');
    insert into public.legal_requests (authority, user_id, target_label)
    values (p_authority, p_user, coalesce(nullif(p_label, ''), (select p.first_name from public.profiles p where p.id = p_user), ''))
    returning id into r;
    perform public.admin_log('security', p_user, coalesce(p_label, ''), 'Réquisition reçue : ' || p_authority, jsonb_build_object('request', r));
    return r;
end;
$$;

create or replace function public.admin_legal_step(p_request text, p_step int, p_done boolean, p_state text default null)
returns void language plpgsql security definer set search_path = '' as $$
declare
    l public.legal_requests;
begin
    perform public.admin_require('admin');
    select * into l from public.legal_requests where id = p_request;
    if l.id is null then raise exception 'unknown request'; end if;
    update public.legal_requests
       set steps = case when p_step is null then steps else jsonb_set(steps, array[p_step::text, 'done'], to_jsonb(p_done)) end,
           state = coalesce(p_state, state)
     where id = p_request;
    perform public.admin_log('security', l.user_id, l.target_label,
        coalesce(p_state, (l.steps -> p_step ->> 'title')), jsonb_build_object('request', p_request));
end;
$$;

-- Retours : bug suivi (issue créée), réponse à un avis.
create or replace function public.admin_track_bug(p_bug uuid, p_issue_url text, p_status text default 'tracked')
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    update public.bug_reports set status = p_status, issue_url = coalesce(p_issue_url, issue_url) where id = p_bug;
    perform public.admin_log('content', null, 'bug ' || p_bug, p_status, jsonb_build_object('issue', p_issue_url));
end;
$$;

create or replace function public.admin_reply_review(p_review text, p_reply text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    update public.store_reviews set reply = p_reply, replied_at = now(), replied_by = auth.uid() where id = p_review;
    perform public.admin_log('content', null, 'avis ' || p_review, 'Réponse publiée');
end;
$$;

-- Annonces.
drop function if exists public.admin_create_announcement(text, text, text, text, text, timestamptz);
create or replace function public.admin_create_announcement(
    p_title_fr text, p_body_fr text, p_title_id text, p_body_id text, p_audience text, p_at timestamptz,
    p_kind text default 'push')
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    a uuid;
begin
    perform public.admin_require('admin');
    insert into public.announcements (title_fr, body_fr, title_id, body_id, audience, scheduled_at, created_by, kind)
    values (p_title_fr, p_body_fr, p_title_id, p_body_id, coalesce(p_audience, 'all'), coalesce(p_at, now()), auth.uid(),
            coalesce(p_kind, 'push'))
    returning id into a;
    perform public.admin_log('content', null, left(p_body_fr, 60), 'Annonce programmée',
        jsonb_build_object('announcement', a, 'audience', p_audience, 'at', p_at, 'kind', p_kind));
    return a;
end;
$$;

-- « M'envoyer un test » : seulement si la personne de l'équipe a aussi un profil dans l'app.
create or replace function public.admin_test_announcement(p_title text, p_body text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('admin');
    if not exists (select 1 from public.profiles p where p.id = auth.uid()) then
        raise exception 'no app profile';
    end if;
    insert into public.push_outbox (user_id, kind, payload)
    values (auth.uid(), 'announcement', jsonb_build_object('title', p_title, 'body', p_body));
end;
$$;

-- Annonces : chaque annonce due part dans la file des notifications (texte dans la langue maternelle).
create or replace function public.run_announcements()
returns void language plpgsql security definer set search_path = '' as $$
declare
    a public.announcements;
    n int;
begin
    for a in select * from public.announcements
             where kind = 'push' and sent_at is null and cancelled_at is null and scheduled_at <= now()
             for update skip locked loop
        insert into public.push_outbox (user_id, kind, dedupe_key, payload)
        select p.id, 'announcement', 'announcement:' || a.id || ':' || p.id,
               case when native.language_code = 'id'
                    then jsonb_build_object('title', a.title_id, 'body', a.body_id)
                    else jsonb_build_object('title', a.title_fr, 'body', a.body_fr) end
        from public.profiles p
        left join public.user_languages native on native.user_id = p.id and native.is_native
        where case a.audience
                when 'fr' then native.language_code = 'fr'
                when 'id' then native.language_code = 'id'
                when 'inactive' then p.last_seen_at < now() - interval '14 days'
                else true end
        on conflict (dedupe_key) do nothing;
        get diagnostics n = row_count;
        update public.announcements set sent_at = now(), recipients = n where id = a.id;
    end loop;
end;
$$;
revoke execute on function public.run_announcements() from public, anon, authenticated;

create or replace function public.admin_audience_sizes()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return jsonb_build_object(
        'all', (select count(*) from public.profiles),
        'fr', (select count(*) from public.user_languages l where l.is_native and l.language_code = 'fr'),
        'id', (select count(*) from public.user_languages l where l.is_native and l.language_code = 'id'),
        'inactive', (select count(*) from public.profiles p where p.last_seen_at < now() - interval '14 days'));
end;
$$;

create or replace function public.admin_cancel_announcement(p_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('admin');
    update public.announcements set cancelled_at = now() where id = p_id and sent_at is null;
    if not found then raise exception 'already sent'; end if;
    perform public.admin_log('content', null, (select a.title_fr from public.announcements a where a.id = p_id), 'Annonce annulée');
end;
$$;

-- Communauté : partenaires possibles pour un membre isolé (même logique que l'écran Partenaires).
create or replace function public.admin_suggestions(p_user uuid, p_limit int default 5)
returns table (id uuid, first_name text, city text, time_zone text, common_interests text[], score int)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select p.id, p.first_name, case when p.show_city then p.city end, p.time_zone,
           array(select unnest(p.interests) intersect select unnest(me.interests)),
           least(99, 50 + 10 * cardinality(array(select unnest(p.interests) intersect select unnest(me.interests)))
                     + case when p.last_seen_at > now() - interval '2 days' then 15 else 0 end
                     + case when p.is_verified then 10 else 0 end)::int
    from public.profiles me
    join public.profiles p on p.id <> me.id and p.is_verified
    where me.id = p_user
      and exists (select 1 from public.user_languages a join public.user_languages b
                    on b.user_id = p.id and not b.is_native and b.language_code = a.language_code
                  where a.user_id = me.id and a.is_native)
      and exists (select 1 from public.user_languages a join public.user_languages b
                    on b.user_id = me.id and not b.is_native and b.language_code = a.language_code
                  where a.user_id = p.id and a.is_native)
      and not exists (select 1 from public.blocks b where (b.blocker_id = me.id and b.blocked_id = p.id)
                                                     or (b.blocker_id = p.id and b.blocked_id = me.id))
      and not exists (select 1 from public.conversation_members x join public.conversation_members y
                        on y.conversation_id = x.conversation_id and y.user_id = p.id where x.user_id = me.id)
      and public.member_status(p.id) not in ('banned', 'suspended')
    order by 6 desc, p.last_seen_at desc
    limit least(greatest(p_limit, 1), 20);
end;
$$;

-- Relancer des membres isolés : une notification, une fois par jour au plus.
create or replace function public.admin_nudge(p_users uuid[], p_kind text default 'partners')
returns int language plpgsql security definer set search_path = '' as $$
declare
    n int;
begin
    perform public.admin_require('moderator');
    if p_kind not in ('partners', 'support') then raise exception 'unknown nudge %', p_kind using errcode = '22023'; end if;
    insert into public.push_outbox (user_id, kind, dedupe_key, payload)
    select p.id, 'reengage', 'nudge:' || p.id || ':' || current_date,
           case when p_kind = 'support' and native.language_code = 'id'
                then '{"title": "Semua baik-baik saja?", "body": "Tim Ziko ada di sini kalau kamu butuh bantuan."}'::jsonb
                when p_kind = 'support'
                then '{"title": "Tout va bien ?", "body": "L''équipe Ziko est là si tu as besoin d''aide."}'::jsonb
                when native.language_code = 'id'
                then '{"title": "Partner baru menunggumu", "body": "Ada orang yang belajar bahasamu. Sapa mereka!"}'::jsonb
                else '{"title": "De nouveaux partenaires t''attendent", "body": "Des membres apprennent ta langue. Dis-leur bonjour !"}'::jsonb end
    from public.profiles p
    left join public.user_languages native on native.user_id = p.id and native.is_native
    where p.id = any(p_users)
    on conflict (dedupe_key) do nothing;
    get diagnostics n = row_count;
    perform public.admin_log('content', null, n || ' membre(s)', 'Relance des membres isolés', jsonb_build_object('nudge', p_users));
    return n;
end;
$$;

-- Présenter deux membres : chacun reçoit une notification avec le prénom de l'autre.
create or replace function public.admin_introduce(p_a uuid, p_b uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('moderator');
    insert into public.push_outbox (user_id, kind, dedupe_key, payload)
    select me.id, 'reengage', 'intro:' || me.id || ':' || other.id,
           jsonb_build_object('title', 'Ziko pense que vous allez bien vous entendre',
                              'body', other.first_name || ' apprend ta langue. Envoie-lui un salut !',
                              'partner_id', other.id)
    from public.profiles me join public.profiles other on (me.id, other.id) in ((p_a, p_b), (p_b, p_a))
    on conflict (dedupe_key) do nothing;
    perform public.admin_log('content', p_a, (select p.first_name from public.profiles p where p.id = p_a),
        'Présenté·e à ' || (select p.first_name from public.profiles p where p.id = p_b), jsonb_build_object('introduce', p_b));
end;
$$;

create or replace function public.admin_community_stats()
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return jsonb_build_object(
        'unanswered', (select count(*) from public.conversations c where c.status = 'requested' and c.created_at < now() - interval '48 hours'),
        'nudged_week', (select coalesce(sum(jsonb_array_length(a.details -> 'nudge')), 0) from public.admin_audit_log a
                        where a.details ? 'nudge' and a.at > now() - interval '7 days'));
end;
$$;

-- Équipe : changer un rôle, retirer quelqu'un. L'invitation (e-mail) passe par le serveur.
create or replace function public.admin_set_member_role(p_user uuid, p_name text, p_role public.admin_role)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform public.admin_require('admin');
    if p_user = auth.uid() and p_role <> 'admin' then raise exception 'cannot demote yourself'; end if;
    insert into public.admin_members (user_id, display_name, role, invited_by)
    values (p_user, p_name, p_role, auth.uid())
    on conflict (user_id) do update set role = excluded.role, display_name = excluded.display_name;
    perform public.admin_log('team', p_user, p_name, 'Rôle : ' || p_role);
end;
$$;

create or replace function public.admin_remove_member(p_user uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare
    name text;
begin
    perform public.admin_require('admin');
    if p_user = auth.uid() then raise exception 'cannot remove yourself'; end if;
    delete from public.admin_members where user_id = p_user returning display_name into name;
    perform public.admin_log('team', p_user, coalesce(name, ''), 'Retiré de l''équipe');
end;
$$;

-- Téléphone perdu : un administrateur efface la double authentification d'un membre de l'équipe,
-- qui en enregistre une nouvelle à sa prochaine connexion. Ses sessions aal2 en cours restent
-- valables jusqu'à expiration du jeton (1 h au plus).
create or replace function public.admin_reset_mfa(p_user uuid)
returns int language plpgsql security definer set search_path = '' as $$
declare
    n int;
    name text;
begin
    perform public.admin_require('admin');
    if p_user = auth.uid() then raise exception 'cannot reset your own second factor'; end if;
    select m.display_name into name from public.admin_members m where m.user_id = p_user;
    if name is null then raise exception 'not a team member'; end if;
    delete from auth.mfa_factors f where f.user_id = p_user;
    get diagnostics n = row_count;
    perform public.admin_log('team', p_user, name, 'Double authentification réinitialisée');
    return n;
end;
$$;

-- Équipe, avec l'état de la double authentification de chacun.
create or replace function public.admin_team()
returns table (user_id uuid, display_name text, role public.admin_role, email text, two_factor boolean, pending boolean)
language plpgsql stable security definer set search_path = '' as $$
begin
    perform public.admin_require('support');
    return query
    select m.user_id, m.display_name, m.role, u.email::text,
           exists (select 1 from auth.mfa_factors f where f.user_id = m.user_id and f.status = 'verified'),
           u.last_sign_in_at is null
    from public.admin_members m join auth.users u on u.id = m.user_id
    order by m.created_at;
end;
$$;

---------------------------------------------------------------------------
-- 13. Droits : toutes les fonctions admin_* sont appelables connecté, et vérifient le rôle elles-mêmes
---------------------------------------------------------------------------
do $$
declare
    f regprocedure;
begin
    for f in
        select p.oid::regprocedure from pg_proc p join pg_namespace n on n.oid = p.pronamespace
        where n.nspname = 'public' and (p.proname like 'admin\_%' or p.proname in ('admin_role'))
    loop
        execute format('revoke execute on function %s from public, anon', f);
        execute format('grant execute on function %s to authenticated', f);
    end loop;
end;
$$;
-- admin_log n'est pas appelable par l'API : seulement depuis les autres fonctions.
revoke execute on function public.admin_log(text, uuid, text, text, jsonb) from authenticated;
revoke execute on function public.admin_audit_immutable() from authenticated;
revoke execute on function public.email_hash(text) from public, anon, authenticated;
revoke execute on function public.gdpr_steps(text) from public, anon;
revoke execute on function public.admin_can_read() from anon;

-- Ménage : les selfies décidés depuis plus de 24 h et encore présents sont signalés par la sonde ;
-- le journal d'audit est purgé après 3 ans.
do $$
begin
    perform cron.schedule('ziko-audit-purge', '17 4 * * 0', 'select public.purge_audit_log()');
    perform cron.schedule('ziko-announcements', '*/5 * * * *', 'select public.run_announcements()');
    -- Toutes les heures : alertes métier, puis e-mails de l'équipe (alertes, et rapport le lundi à 8 h).
    perform cron.schedule('ziko-business-alerts', '7 * * * *',
        'select public.run_business_alerts(); select public.call_edge_function(''team-mail'');');
exception when others then
    raise notice 'pg_cron indisponible (base locale ?) : %', sqlerrm;
end;
$$;
