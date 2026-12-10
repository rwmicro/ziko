-- Le carnet, les avis et les réglages de l'onglet Moi (maquettes 21, 22, 31 et 32).
--
-- - Carnet : les mots gardés depuis une correction, un appel ou une note, révisés à intervalles
--   croissants (1, 2, 4, 8, 16 puis 32 jours).
-- - Avis : un·e partenaire laisse une note et un mot après une conversation ; affichés sur le profil.
-- - Qui peut m'écrire : tout le monde, ou seulement les profils vérifiés.
-- - Cette semaine : les jours où l'on a parlé et le temps passé en appel.

---------------------------------------------------------------------------
-- 1. Carnet
---------------------------------------------------------------------------
create table if not exists public.notebook_entries (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    language text not null check (language ~ '^[a-z]{2,3}$'),
    term text not null check (char_length(term) between 1 and 200),
    meaning text check (char_length(meaning) <= 300),
    example text check (char_length(example) <= 500),
    source text not null default 'manual' check (source in ('correction', 'call', 'note', 'post', 'manual')),
    -- Le prénom de la personne qui a appris ce mot, pour « Lucia t'a appris… ».
    source_name text check (char_length(source_name) <= 40),
    -- Boîte de révision : 0 = à revoir bientôt, 5 = connu.
    box int not null default 0 check (box between 0 and 5),
    due_at timestamptz not null default now(),
    reviewed_at timestamptz,
    created_at timestamptz not null default now()
);
create unique index if not exists notebook_entries_term_idx on public.notebook_entries (user_id, language, lower(term));
create index if not exists notebook_entries_due_idx on public.notebook_entries (user_id, due_at);
alter table public.notebook_entries enable row level security;
revoke all on public.notebook_entries from public, anon, authenticated;

-- Garder un mot. Le même mot gardé deux fois remet seulement à jour son sens et son exemple.
create or replace function public.add_to_notebook(
    p_term text,
    p_language text,
    p_meaning text default null,
    p_example text default null,
    p_source text default 'manual',
    p_source_name text default null
)
returns uuid language plpgsql security definer set search_path = '' as $$
declare entry uuid;
begin
    if auth.uid() is null or not exists (select 1 from public.profiles where id = auth.uid()) then
        raise exception 'not signed in';
    end if;
    if btrim(coalesce(p_term, '')) = '' then
        raise exception 'empty term';
    end if;
    if (select count(*) from public.notebook_entries n where n.user_id = auth.uid()) >= 5000 then
        raise exception 'notebook full';
    end if;
    insert into public.notebook_entries (user_id, language, term, meaning, example, source, source_name)
    values (auth.uid(), p_language, btrim(p_term), nullif(btrim(coalesce(p_meaning, '')), ''),
            nullif(btrim(coalesce(p_example, '')), ''), coalesce(p_source, 'manual'), nullif(btrim(coalesce(p_source_name, '')), ''))
    on conflict (user_id, language, lower(term)) do update
        set meaning = coalesce(excluded.meaning, public.notebook_entries.meaning),
            example = coalesce(excluded.example, public.notebook_entries.example)
    returning id into entry;
    return entry;
end;
$$;
revoke execute on function public.add_to_notebook(text, text, text, text, text, text) from public, anon;
grant execute on function public.add_to_notebook(text, text, text, text, text, text) to authenticated;

-- Mon carnet : les mots à revoir d'abord, puis les plus récents.
create or replace function public.my_notebook(p_due_only boolean default false)
returns table (id uuid, language text, term text, meaning text, example text, source text, source_name text,
               box int, due_at timestamptz, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select n.id, n.language, n.term, n.meaning, n.example, n.source, n.source_name, n.box, n.due_at, n.created_at
    from public.notebook_entries n
    where n.user_id = auth.uid() and (not coalesce(p_due_only, false) or n.due_at <= now())
    order by (n.due_at <= now()) desc, n.due_at, n.created_at desc
    limit 500;
$$;
revoke execute on function public.my_notebook(boolean) from public, anon;
grant execute on function public.my_notebook(boolean) to authenticated;

-- Je connaissais ce mot (il monte d'une boîte) ou pas (il revient dans 10 minutes).
create or replace function public.review_word(p_entry uuid, p_known boolean)
returns void language sql security definer set search_path = '' as $$
    update public.notebook_entries n
    set box = case when p_known then least(n.box + 1, 5) else 0 end,
        due_at = case when p_known
                      then now() + make_interval(days => (array[1, 2, 4, 8, 16, 32])[least(n.box + 1, 5) + 1])
                      else now() + interval '10 minutes' end,
        reviewed_at = now()
    where n.id = p_entry and n.user_id = auth.uid();
$$;
revoke execute on function public.review_word(uuid, boolean) from public, anon;
grant execute on function public.review_word(uuid, boolean) to authenticated;

create or replace function public.delete_word(p_entry uuid)
returns void language sql security definer set search_path = '' as $$
    delete from public.notebook_entries where id = p_entry and user_id = auth.uid();
$$;
revoke execute on function public.delete_word(uuid) from public, anon;
grant execute on function public.delete_word(uuid) to authenticated;

---------------------------------------------------------------------------
-- 2. Avis entre partenaires
---------------------------------------------------------------------------
create table if not exists public.partner_reviews (
    reviewer_id uuid not null references public.profiles (id) on delete cascade,
    reviewee_id uuid not null references public.profiles (id) on delete cascade,
    rating int not null check (rating between 1 and 5),
    body text check (char_length(body) <= 500),
    created_at timestamptz not null default now(),
    primary key (reviewer_id, reviewee_id),
    check (reviewer_id <> reviewee_id)
);
create index if not exists partner_reviews_reviewee_idx on public.partner_reviews (reviewee_id, created_at desc);
alter table public.partner_reviews enable row level security;
revoke all on public.partner_reviews from public, anon, authenticated;

-- Un avis se laisse seulement à quelqu'un avec qui on a une discussion acceptée ; on peut le modifier.
create or replace function public.leave_review(p_partner uuid, p_rating int, p_body text default null)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or p_partner is null or p_partner = auth.uid() then
        raise exception 'invalid review';
    end if;
    if not public.are_partners(auth.uid(), p_partner) or public.is_blocked_between(auth.uid(), p_partner) then
        raise exception 'not partners';
    end if;
    insert into public.partner_reviews (reviewer_id, reviewee_id, rating, body)
    values (auth.uid(), p_partner, p_rating, nullif(btrim(coalesce(p_body, '')), ''))
    on conflict (reviewer_id, reviewee_id) do update
        set rating = excluded.rating, body = excluded.body, created_at = now();
end;
$$;
revoke execute on function public.leave_review(uuid, int, text) from public, anon;
grant execute on function public.leave_review(uuid, int, text) to authenticated;

create or replace function public.profile_reviews(p_user uuid)
returns table (reviewer_id uuid, first_name text, avatar_path text, rating int, body text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select r.reviewer_id, a.first_name, a.avatar_path, r.rating, r.body, r.created_at
    from public.partner_reviews r
    join public.profiles a on a.id = r.reviewer_id
    where r.reviewee_id = p_user
      and auth.uid() is not null
      and not public.is_blocked_between(r.reviewer_id, auth.uid())
      and not public.is_banned(r.reviewer_id)
    order by r.created_at desc
    limit 100;
$$;
revoke execute on function public.profile_reviews(uuid) from public, anon;
grant execute on function public.profile_reviews(uuid) to authenticated;

-- Les chiffres d'un profil : publications visibles, avis et moyenne, mots du carnet (pour soi seulement).
create or replace function public.profile_summary(p_user uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'posts', (select count(*) from public.posts p
                  where p.author_id = p_user and (p.show_on_profile or p_user = auth.uid()) and public.can_see_post(p)),
        'reviews', (select count(*) from public.partner_reviews r where r.reviewee_id = p_user),
        'rating', (select round(avg(r.rating)::numeric, 1) from public.partner_reviews r where r.reviewee_id = p_user),
        'reviewed_by_me', exists (select 1 from public.partner_reviews r where r.reviewee_id = p_user and r.reviewer_id = auth.uid()),
        'words', case when p_user = auth.uid() then (select count(*) from public.notebook_entries n where n.user_id = p_user) end,
        'words_due', case when p_user = auth.uid() then (select count(*) from public.notebook_entries n where n.user_id = p_user and n.due_at <= now()) end
    )
    where auth.uid() is not null and not public.is_blocked_between(p_user, auth.uid());
$$;
revoke execute on function public.profile_summary(uuid) from public, anon;
grant execute on function public.profile_summary(uuid) to authenticated;

---------------------------------------------------------------------------
-- 3. Qui peut m'écrire
---------------------------------------------------------------------------
alter table public.profiles
    add column if not exists contact_policy text not null default 'everyone'
        check (contact_policy in ('everyone', 'verified'));
grant update (contact_policy) on public.profiles to authenticated;

-- Une demande vers quelqu'un qui n'accepte que les profils vérifiés exige d'être vérifié.
create or replace function public.check_contact_policy()
returns trigger language plpgsql security definer set search_path = '' as $$
declare requester uuid;
begin
    select c.requested_by into requester from public.conversations c where c.id = new.conversation_id;
    if requester is not null and new.user_id <> requester
       and (select p.contact_policy from public.profiles p where p.id = new.user_id) = 'verified'
       and not coalesce((select p.is_verified from public.profiles p where p.id = requester), false) then
        raise exception 'verified only';
    end if;
    return new;
end;
$$;
revoke execute on function public.check_contact_policy() from public, anon, authenticated;
drop trigger if exists conversation_members_contact_policy on public.conversation_members;
create trigger conversation_members_contact_policy
    before insert on public.conversation_members
    for each row execute function public.check_contact_policy();

-- Les personnes que j'ai bloquées, pour l'écran Comptes bloqués (débloquer = supprimer la ligne de blocks).
create or replace function public.my_blocked_users()
returns table (user_id uuid, first_name text, avatar_path text, blocked_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select b.blocked_id, p.first_name, p.avatar_path, b.created_at
    from public.blocks b join public.profiles p on p.id = b.blocked_id
    where b.blocker_id = auth.uid()
    order by b.created_at desc;
$$;
revoke execute on function public.my_blocked_users() from public, anon;
grant execute on function public.my_blocked_users() to authenticated;

---------------------------------------------------------------------------
-- 4. Cette semaine
---------------------------------------------------------------------------
-- Du lundi au dimanche, dans le fuseau de la personne : les jours où elle a écrit ou appelé,
-- et le temps passé en appel (secondes).
create or replace function public.my_week()
returns jsonb language sql stable security definer set search_path = '' as $$
    with me as (
        select p.id, p.time_zone,
               date_trunc('week', now() at time zone p.time_zone)::date as monday
        from public.profiles p where p.id = auth.uid()
    ),
    days as (
        select (m.monday + d)::date as day from me m, generate_series(0, 6) d
    ),
    active as (
        select distinct (x.created_at at time zone m.time_zone)::date as day
        from public.messages x, me m
        where x.sender_id = m.id and x.created_at >= (m.monday::timestamp at time zone m.time_zone)
        union
        select distinct (c.answered_at at time zone m.time_zone)::date
        from public.calls c, me m
        where (c.caller_id = m.id or c.callee_id = m.id) and c.answered_at is not null
          and c.answered_at >= (m.monday::timestamp at time zone m.time_zone)
    )
    select jsonb_build_object(
        'days', (select jsonb_agg(exists (select 1 from active a where a.day = d.day) order by d.day) from days d),
        'today', (select ((now() at time zone m.time_zone)::date - m.monday) from me m),
        'talk_seconds', coalesce((
            select sum(extract(epoch from (coalesce(c.ended_at, now()) - c.answered_at)))::int
            from public.calls c, me m
            where (c.caller_id = m.id or c.callee_id = m.id) and c.answered_at is not null
              and c.answered_at >= (m.monday::timestamp at time zone m.time_zone)), 0)
    )
    from me;
$$;
revoke execute on function public.my_week() from public, anon;
grant execute on function public.my_week() to authenticated;
