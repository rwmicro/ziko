-- Notes, parcours et missions (maquettes 26 à 29).
--
-- - Une note explique un point de langue ou de culture. Elle est écrite par un·e natif·ve, dans la
--   langue de ses lecteurs, et relue par d'autres natifs. Chacun peut proposer une amélioration,
--   publiée quand deux natifs l'approuvent (comme un wiki).
-- - Un parcours (une langue, un niveau) alterne des notes à lire, des missions à faire dans une vraie
--   conversation, et finit par un appel test où un natif valide le passage au niveau suivant.
-- - Une mission liste des expressions à placer : elles se cochent toutes seules quand on les écrit
--   dans la discussion choisie, et le ou la partenaire valide la mission à la fin.

---------------------------------------------------------------------------
-- 1. Notes
---------------------------------------------------------------------------
create table if not exists public.notes (
    id uuid primary key default gen_random_uuid(),
    slug text not null unique check (slug ~ '^[a-z0-9-]{3,80}$'),
    -- La langue dont parle la note, et celle dans laquelle elle est écrite.
    language text not null check (language ~ '^[a-z]{2,3}$'),
    written_in text not null check (written_in ~ '^[a-z]{2,3}$'),
    topic text not null check (topic in ('grammar', 'culture', 'expressions', 'vocabulary', 'pronunciation')),
    level public.cefr_level not null,
    title text not null check (char_length(title) between 3 and 120),
    -- Blocs : {"type":"p","text":…}, {"type":"examples","rows":[{"text":…,"detail":…}]}, {"type":"tip","text":…}.
    -- Le texte accepte **gras**.
    blocks jsonb not null check (jsonb_typeof(blocks) = 'array'),
    read_minutes int not null default 3 check (read_minutes between 1 and 30),
    -- Null : note de l'équipe Ziko.
    author_id uuid references public.profiles (id) on delete set null,
    author_label text check (char_length(author_label) <= 60),
    reviewers int not null default 0,
    published boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index if not exists notes_language_idx on public.notes (language, written_in, level) where published;
alter table public.notes enable row level security;
revoke all on public.notes from public, anon, authenticated;

create table if not exists public.note_likes (
    note_id uuid not null references public.notes (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    primary key (note_id, user_id)
);
alter table public.note_likes enable row level security;
revoke all on public.note_likes from public, anon, authenticated;

create table if not exists public.note_reads (
    note_id uuid not null references public.notes (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    read_at timestamptz not null default now(),
    primary key (note_id, user_id)
);
alter table public.note_reads enable row level security;
revoke all on public.note_reads from public, anon, authenticated;

create table if not exists public.note_proposals (
    id uuid primary key default gen_random_uuid(),
    note_id uuid not null references public.notes (id) on delete cascade,
    author_id uuid not null references public.profiles (id) on delete cascade,
    blocks jsonb not null check (jsonb_typeof(blocks) = 'array'),
    changes text[] not null default '{}'
        check (changes <@ array['accuracy', 'example', 'spelling', 'culture']::text[]),
    explanation text check (char_length(explanation) <= 1000),
    status text not null default 'pending' check (status in ('pending', 'accepted', 'rejected')),
    created_at timestamptz not null default now(),
    decided_at timestamptz
);
create index if not exists note_proposals_pending_idx on public.note_proposals (note_id) where status = 'pending';
alter table public.note_proposals enable row level security;
revoke all on public.note_proposals from public, anon, authenticated;

create table if not exists public.note_proposal_votes (
    proposal_id uuid not null references public.note_proposals (id) on delete cascade,
    voter_id uuid not null references public.profiles (id) on delete cascade,
    approve boolean not null,
    created_at timestamptz not null default now(),
    primary key (proposal_id, voter_id)
);
alter table public.note_proposal_votes enable row level security;
revoke all on public.note_proposal_votes from public, anon, authenticated;

-- Natif·ve de cette langue.
create or replace function public.is_native_in(uid uuid, lang text)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (select 1 from public.user_languages l where l.user_id = uid and l.language_code = lang and l.is_native);
$$;
revoke execute on function public.is_native_in(uuid, text) from public, anon, authenticated;

-- Les notes pour moi : celles des langues que j'apprends, les plus récentes d'abord.
create or replace function public.notes_for_me(p_limit int default 30)
returns table (id uuid, slug text, language text, topic text, level text, title text, summary text,
               read_minutes int, author text, reviewers int, contributors int, likes int, read boolean, updated_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select n.id, n.slug, n.language, n.topic, n.level::text, n.title,
           (select b ->> 'text' from jsonb_array_elements(n.blocks) b where b ->> 'type' = 'p' limit 1),
           n.read_minutes, coalesce(a.first_name, n.author_label), n.reviewers,
           (select count(distinct p.author_id)::int from public.note_proposals p where p.note_id = n.id and p.status = 'accepted'),
           (select count(*)::int from public.note_likes k where k.note_id = n.id),
           exists (select 1 from public.note_reads r where r.note_id = n.id and r.user_id = auth.uid()),
           n.updated_at
    from public.notes n
    left join public.profiles a on a.id = n.author_id
    where auth.uid() is not null and n.published
      and n.language in (select l.language_code from public.user_languages l where l.user_id = auth.uid() and not l.is_native)
      and n.written_in in (select l.language_code from public.user_languages l where l.user_id = auth.uid() and l.is_native)
    order by n.level, n.updated_at desc
    limit least(greatest(coalesce(p_limit, 30), 1), 100);
$$;
revoke execute on function public.notes_for_me(int) from public, anon;
grant execute on function public.notes_for_me(int) to authenticated;

create or replace function public.mark_note_read(p_note uuid)
returns void language sql security definer set search_path = '' as $$
    insert into public.note_reads (note_id, user_id)
    select p_note, auth.uid() where auth.uid() is not null and exists (select 1 from public.notes where id = p_note)
    on conflict do nothing;
$$;
revoke execute on function public.mark_note_read(uuid) from public, anon;
grant execute on function public.mark_note_read(uuid) to authenticated;

create or replace function public.like_note(p_note uuid, p_liked boolean default true)
returns int language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or not exists (select 1 from public.notes where id = p_note and published) then
        raise exception 'note not found';
    end if;
    if p_liked then
        insert into public.note_likes (note_id, user_id) values (p_note, auth.uid()) on conflict do nothing;
    else
        delete from public.note_likes where note_id = p_note and user_id = auth.uid();
    end if;
    return (select count(*)::int from public.note_likes where note_id = p_note);
end;
$$;
revoke execute on function public.like_note(uuid, boolean) from public, anon;
grant execute on function public.like_note(uuid, boolean) to authenticated;

-- Proposer une amélioration (maquette 27) : réservé aux natifs de la langue de la note.
create or replace function public.propose_note_change(p_note uuid, p_blocks jsonb, p_changes text[], p_explanation text default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare n public.notes; new_id uuid;
begin
    select * into n from public.notes where id = p_note and published;
    if n.id is null then raise exception 'note not found'; end if;
    if not public.is_native_in(auth.uid(), n.language) then raise exception 'natives only'; end if;
    if p_blocks is null or jsonb_typeof(p_blocks) <> 'array' or p_blocks = n.blocks then
        raise exception 'nothing changed';
    end if;
    if (select count(*) from public.note_proposals p where p.author_id = auth.uid() and p.created_at > now() - interval '1 day') >= 10 then
        raise exception 'too many proposals';
    end if;
    insert into public.note_proposals (note_id, author_id, blocks, changes, explanation)
    values (p_note, auth.uid(), p_blocks, coalesce(p_changes, '{}'), nullif(btrim(coalesce(p_explanation, '')), ''))
    returning id into new_id;
    return new_id;
end;
$$;
revoke execute on function public.propose_note_change(uuid, jsonb, text[], text) from public, anon;
grant execute on function public.propose_note_change(uuid, jsonb, text[], text) to authenticated;

-- Les propositions que je peux relire : notes de ma langue natale, pas les miennes, pas encore votées.
create or replace function public.proposals_to_review()
returns table (id uuid, note_id uuid, note_title text, author text, changes text[], explanation text,
               blocks jsonb, current_blocks jsonb, approvals int, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select p.id, n.id, n.title, a.first_name, p.changes, p.explanation, p.blocks, n.blocks,
           (select count(*)::int from public.note_proposal_votes v where v.proposal_id = p.id and v.approve),
           p.created_at
    from public.note_proposals p
    join public.notes n on n.id = p.note_id
    join public.profiles a on a.id = p.author_id
    where p.status = 'pending' and p.author_id <> auth.uid()
      and public.is_native_in(auth.uid(), n.language)
      and not exists (select 1 from public.note_proposal_votes v where v.proposal_id = p.id and v.voter_id = auth.uid())
    order by p.created_at
    limit 30;
$$;
revoke execute on function public.proposals_to_review() from public, anon;
grant execute on function public.proposals_to_review() to authenticated;

-- Voter. Deux natifs pour : la note change. Deux contre : la proposition est refusée.
create or replace function public.vote_proposal(p_proposal uuid, p_approve boolean)
returns text language plpgsql security definer set search_path = '' as $$
declare p public.note_proposals; lang text; yes int; no int;
begin
    select * into p from public.note_proposals where id = p_proposal for update;
    if p.id is null or p.status <> 'pending' then raise exception 'proposal closed'; end if;
    select n.language into lang from public.notes n where n.id = p.note_id;
    if p.author_id = auth.uid() or not public.is_native_in(auth.uid(), lang) then raise exception 'natives only'; end if;
    insert into public.note_proposal_votes (proposal_id, voter_id, approve) values (p_proposal, auth.uid(), p_approve)
    on conflict (proposal_id, voter_id) do update set approve = excluded.approve, created_at = now();
    select count(*) filter (where approve), count(*) filter (where not approve) into yes, no
    from public.note_proposal_votes where proposal_id = p_proposal;
    if yes >= 2 then
        update public.notes set blocks = p.blocks, updated_at = now(), reviewers = reviewers + yes where id = p.note_id;
        update public.note_proposals set status = 'accepted', decided_at = now() where id = p_proposal;
        -- Les autres propositions sur l'ancienne version sont refusées : il faudra repartir de la nouvelle.
        update public.note_proposals set status = 'rejected', decided_at = now()
        where note_id = p.note_id and status = 'pending' and id <> p_proposal;
        return 'accepted';
    elsif no >= 2 then
        update public.note_proposals set status = 'rejected', decided_at = now() where id = p_proposal;
        return 'rejected';
    end if;
    return 'pending';
end;
$$;
revoke execute on function public.vote_proposal(uuid, boolean) from public, anon;
grant execute on function public.vote_proposal(uuid, boolean) to authenticated;

---------------------------------------------------------------------------
-- 2. Missions et parcours
---------------------------------------------------------------------------
create table if not exists public.missions (
    id uuid primary key default gen_random_uuid(),
    slug text not null unique check (slug ~ '^[a-z0-9-]{3,80}$'),
    language text not null check (language ~ '^[a-z]{2,3}$'),
    written_in text not null check (written_in ~ '^[a-z]{2,3}$'),
    level public.cefr_level not null,
    title text not null check (char_length(title) between 3 and 120),
    description text not null check (char_length(description) <= 300),
    -- [{"text":"El sábado fui a…","match":"el sábado","meaning":"samedi je suis allé à…"}] ; match : ce qu'on cherche dans le message.
    expressions jsonb not null check (jsonb_typeof(expressions) = 'array'),
    minutes int not null default 10
);
alter table public.missions enable row level security;
revoke all on public.missions from public, anon, authenticated;

create table if not exists public.path_steps (
    id uuid primary key default gen_random_uuid(),
    language text not null check (language ~ '^[a-z]{2,3}$'),
    written_in text not null check (written_in ~ '^[a-z]{2,3}$'),
    level public.cefr_level not null,
    position int not null check (position between 1 and 50),
    kind text not null check (kind in ('note', 'mission', 'call_test')),
    note_id uuid references public.notes (id) on delete cascade,
    mission_id uuid references public.missions (id) on delete cascade,
    unique (language, written_in, level, position),
    check ((kind = 'note') = (note_id is not null)),
    check ((kind = 'mission') = (mission_id is not null))
);
alter table public.path_steps enable row level security;
revoke all on public.path_steps from public, anon, authenticated;

create table if not exists public.path_progress (
    user_id uuid not null references public.profiles (id) on delete cascade,
    step_id uuid not null references public.path_steps (id) on delete cascade,
    status text not null check (status in ('started', 'done')),
    -- Mission ou appel test : la personne qui a validé.
    validated_by uuid references public.profiles (id) on delete set null,
    updated_at timestamptz not null default now(),
    primary key (user_id, step_id)
);
alter table public.path_progress enable row level security;
revoke all on public.path_progress from public, anon, authenticated;

create table if not exists public.mission_attempts (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    mission_id uuid not null references public.missions (id) on delete cascade,
    partner_id uuid not null references public.profiles (id) on delete cascade,
    conversation_id uuid not null references public.conversations (id) on delete cascade,
    -- Indices (dans missions.expressions) déjà placés.
    found int[] not null default '{}',
    status text not null default 'active' check (status in ('active', 'validated', 'abandoned')),
    started_at timestamptz not null default now(),
    validated_at timestamptz
);
create unique index if not exists mission_attempts_active_idx on public.mission_attempts (user_id, mission_id) where status = 'active';
create index if not exists mission_attempts_conversation_idx on public.mission_attempts (conversation_id) where status = 'active';
alter table public.mission_attempts enable row level security;
revoke all on public.mission_attempts from public, anon, authenticated;

-- Le niveau qui suit.
create or replace function public.next_level(l public.cefr_level)
returns public.cefr_level language sql immutable set search_path = '' as $$
    select case l when 'A1' then 'A2' when 'A2' then 'B1' when 'B1' then 'B2' when 'B2' then 'C1' else 'C2' end::public.cefr_level;
$$;

-- Mon parcours dans une langue apprise, au niveau demandé (par défaut, mon niveau actuel).
create or replace function public.my_path(p_language text default null, p_level text default null)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
    lang text; native text; cur public.cefr_level; lvl public.cefr_level; steps jsonb; done int; total int;
begin
    if auth.uid() is null then return null; end if;
    select l.language_code, l.level into lang, cur from public.user_languages l
    where l.user_id = auth.uid() and not l.is_native and (p_language is null or l.language_code = p_language)
    order by l.language_code limit 1;
    if lang is null then return null; end if;
    select l.language_code into native from public.user_languages l
    where l.user_id = auth.uid() and l.is_native order by l.language_code limit 1;
    lvl := coalesce(p_level::public.cefr_level, cur, 'A1');
    select coalesce(jsonb_agg(jsonb_build_object(
               'id', s.id, 'position', s.position, 'kind', s.kind,
               'note_id', s.note_id, 'mission_id', s.mission_id,
               'title', coalesce(n.title, m.title),
               'minutes', coalesce(n.read_minutes, m.minutes, 10),
               'status', coalesce(pp.status, 'todo'),
               'validated_by', vb.first_name,
               'updated_at', pp.updated_at
           ) order by s.position), '[]'::jsonb),
           count(*) filter (where pp.status = 'done'), count(*)
    into steps, done, total
    from public.path_steps s
    left join public.notes n on n.id = s.note_id
    left join public.missions m on m.id = s.mission_id
    left join public.path_progress pp on pp.step_id = s.id and pp.user_id = auth.uid()
    left join public.profiles vb on vb.id = pp.validated_by
    where s.language = lang and s.written_in = coalesce(native, s.written_in) and s.level = lvl;
    return jsonb_build_object(
        'language', lang, 'level', lvl, 'current_level', cur, 'next_level', public.next_level(lvl),
        'done', done, 'total', total, 'steps', steps,
        'levels', (select jsonb_agg(x order by x) from unnest(enum_range(null::public.cefr_level)) x where x <> 'C2')
    );
end;
$$;
revoke execute on function public.my_path(text, text) from public, anon;
grant execute on function public.my_path(text, text) to authenticated;

-- Une note lue fait avancer son étape.
create or replace function public.mark_note_step(p_note uuid)
returns void language sql security definer set search_path = '' as $$
    insert into public.path_progress (user_id, step_id, status)
    select auth.uid(), s.id, 'done' from public.path_steps s where s.note_id = p_note and auth.uid() is not null
    on conflict (user_id, step_id) do update set status = 'done', updated_at = now();
$$;
revoke execute on function public.mark_note_step(uuid) from public, anon;
grant execute on function public.mark_note_step(uuid) to authenticated;

-- Commencer une mission avec un·e partenaire (une discussion acceptée entre nous deux).
create or replace function public.start_mission(p_mission uuid, p_partner uuid)
returns uuid language plpgsql security definer set search_path = '' as $$
declare conv uuid; attempt uuid;
begin
    if auth.uid() is null or not exists (select 1 from public.missions where id = p_mission) then
        raise exception 'mission not found';
    end if;
    select ma.conversation_id into conv
    from public.conversation_members ma
    join public.conversation_members mb on mb.conversation_id = ma.conversation_id
    join public.conversations c on c.id = ma.conversation_id
    where ma.user_id = auth.uid() and mb.user_id = p_partner and c.status = 'accepted'
    limit 1;
    if conv is null or public.is_blocked_between(auth.uid(), p_partner) then
        raise exception 'not partners';
    end if;
    update public.mission_attempts set status = 'abandoned'
    where user_id = auth.uid() and mission_id = p_mission and status = 'active';
    insert into public.mission_attempts (user_id, mission_id, partner_id, conversation_id)
    values (auth.uid(), p_mission, p_partner, conv) returning id into attempt;
    insert into public.path_progress (user_id, step_id, status)
    select auth.uid(), s.id, 'started' from public.path_steps s where s.mission_id = p_mission
    on conflict (user_id, step_id) do nothing;
    return attempt;
end;
$$;
revoke execute on function public.start_mission(uuid, uuid) from public, anon;
grant execute on function public.start_mission(uuid, uuid) to authenticated;

-- Une mission : la mienne (en cours), ou celle qu'un·e partenaire fait avec moi.
create or replace function public.mission_detail(p_mission uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'id', m.id, 'title', m.title, 'description', m.description, 'level', m.level,
        'language', m.language, 'expressions', m.expressions, 'minutes', m.minutes,
        'step', (select jsonb_build_object('level', s.level, 'position', s.position)
                 from public.path_steps s where s.mission_id = m.id limit 1),
        'attempt', (select jsonb_build_object('id', a.id, 'partner_id', a.partner_id, 'partner', p.first_name,
                                              'conversation_id', a.conversation_id, 'found', to_jsonb(a.found),
                                              'status', a.status)
                    from public.mission_attempts a join public.profiles p on p.id = a.partner_id
                    where a.mission_id = m.id and a.user_id = auth.uid() and a.status in ('active', 'validated')
                    order by a.started_at desc limit 1)
    )
    from public.missions m where m.id = p_mission and auth.uid() is not null;
$$;
revoke execute on function public.mission_detail(uuid) from public, anon;
grant execute on function public.mission_detail(uuid) to authenticated;

-- Les missions que des partenaires font avec moi dans une discussion : je les valide à la fin.
create or replace function public.partner_missions(p_conversation uuid)
returns table (attempt_id uuid, learner text, title text, expressions jsonb, found int[], status text)
language sql stable security definer set search_path = '' as $$
    select a.id, p.first_name, m.title, m.expressions, a.found, a.status
    from public.mission_attempts a
    join public.missions m on m.id = a.mission_id
    join public.profiles p on p.id = a.user_id
    where a.conversation_id = p_conversation and a.partner_id = auth.uid() and a.status = 'active';
$$;
revoke execute on function public.partner_missions(uuid) from public, anon;
grant execute on function public.partner_missions(uuid) to authenticated;

create or replace function public.validate_mission(p_attempt uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare a public.mission_attempts;
begin
    select * into a from public.mission_attempts where id = p_attempt for update;
    if a.id is null or a.partner_id <> auth.uid() or a.status <> 'active' then
        raise exception 'invalid mission';
    end if;
    update public.mission_attempts set status = 'validated', validated_at = now() where id = p_attempt;
    insert into public.path_progress (user_id, step_id, status, validated_by)
    select a.user_id, s.id, 'done', auth.uid() from public.path_steps s where s.mission_id = a.mission_id
    on conflict (user_id, step_id) do update set status = 'done', validated_by = excluded.validated_by, updated_at = now();
end;
$$;
revoke execute on function public.validate_mission(uuid) from public, anon;
grant execute on function public.validate_mission(uuid) to authenticated;

-- L'appel test : un·e natif·ve partenaire valide le passage de [p_learner] au niveau suivant.
create or replace function public.validate_level(p_learner uuid, p_language text)
returns text language plpgsql security definer set search_path = '' as $$
declare cur public.cefr_level; nxt public.cefr_level;
begin
    if auth.uid() is null or p_learner = auth.uid()
       or not public.is_native_in(auth.uid(), p_language)
       or not public.are_partners(auth.uid(), p_learner) then
        raise exception 'natives only';
    end if;
    select l.level into cur from public.user_languages l
    where l.user_id = p_learner and l.language_code = p_language and not l.is_native;
    if cur is null then raise exception 'invalid level'; end if;
    nxt := public.next_level(cur);
    insert into public.path_progress (user_id, step_id, status, validated_by)
    select p_learner, s.id, 'done', auth.uid() from public.path_steps s
    where s.language = p_language and s.level = cur and s.kind = 'call_test'
    on conflict (user_id, step_id) do update set status = 'done', validated_by = excluded.validated_by, updated_at = now();
    update public.user_languages set level = nxt
    where user_id = p_learner and language_code = p_language and not is_native;
    return nxt::text;
end;
$$;
revoke execute on function public.validate_level(uuid, text) from public, anon;
grant execute on function public.validate_level(uuid, text) to authenticated;

-- Les expressions se cochent toutes seules quand on les écrit dans la discussion de la mission.
create or replace function public.tick_mission_expressions()
returns trigger language plpgsql security definer set search_path = '' as $$
declare a record; idx int; expr jsonb; found_now int[];
begin
    if new.kind <> 'text' or new.body is null or new.sender_id is null then return new; end if;
    for a in
        select ma.id, ma.found, m.expressions
        from public.mission_attempts ma join public.missions m on m.id = ma.mission_id
        where ma.conversation_id = new.conversation_id and ma.user_id = new.sender_id and ma.status = 'active'
    loop
        found_now := a.found;
        idx := 0;
        for expr in select * from jsonb_array_elements(a.expressions) loop
            if not (idx = any(found_now))
               and position(lower(coalesce(expr ->> 'match', expr ->> 'text')) in lower(new.body)) > 0 then
                found_now := found_now || idx;
            end if;
            idx := idx + 1;
        end loop;
        if found_now <> a.found then
            update public.mission_attempts set found = found_now where id = a.id;
        end if;
    end loop;
    return new;
end;
$$;
revoke execute on function public.tick_mission_expressions() from public, anon, authenticated;
drop trigger if exists messages_tick_missions on public.messages;
create trigger messages_tick_missions
    after insert on public.messages
    for each row execute function public.tick_mission_expressions();

-- Une note en entier, avec l'étape de parcours qui y mène.
create or replace function public.note_detail(p_note uuid)
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'id', n.id, 'slug', n.slug, 'language', n.language, 'written_in', n.written_in, 'topic', n.topic,
        'level', n.level, 'title', n.title, 'blocks', n.blocks, 'read_minutes', n.read_minutes,
        'author', coalesce(a.first_name, n.author_label),
        'author_city', case when a.show_city then a.city end,
        'author_avatar', a.avatar_path,
        'reviewers', n.reviewers,
        'contributors', (select count(distinct p.author_id) from public.note_proposals p where p.note_id = n.id and p.status = 'accepted'),
        'versions', 1 + (select count(*) from public.note_proposals p where p.note_id = n.id and p.status = 'accepted'),
        'last_editor', (select pa.first_name from public.note_proposals p join public.profiles pa on pa.id = p.author_id
                        where p.note_id = n.id and p.status = 'accepted' order by p.decided_at desc limit 1),
        'likes', (select count(*) from public.note_likes k where k.note_id = n.id),
        'liked', exists (select 1 from public.note_likes k where k.note_id = n.id and k.user_id = auth.uid()),
        'can_improve', public.is_native_in(auth.uid(), n.language),
        'step', (select jsonb_build_object('id', s.id, 'level', s.level, 'position', s.position)
                 from public.path_steps s where s.note_id = n.id limit 1),
        'updated_at', n.updated_at
    )
    from public.notes n left join public.profiles a on a.id = n.author_id
    where n.id = p_note and n.published and auth.uid() is not null;
$$;

revoke execute on function public.note_detail(uuid) from public, anon;
grant execute on function public.note_detail(uuid) to authenticated;
revoke execute on function public.next_level(public.cefr_level) from public, anon;
