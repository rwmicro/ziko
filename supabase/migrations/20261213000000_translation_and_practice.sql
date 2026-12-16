-- Traduction par le serveur, révision des corrections et notes nées d'un salon.
--
-- 1. Quota de traduction : quand le téléphone ne sait pas traduire lui-même (langue absente,
--    iOS trop ancien, web), l'app passe par la fonction Edge « translate », qui décompte ici
--    les caractères envoyés au service de traduction, par personne et par jour.
-- 2. Le carnet accepte les mots notés depuis une discussion (source « chat »).
-- 3. Mes corrections : ce que les autres m'ont corrigé, dans les discussions et sous mes
--    publications, pour les réviser.
-- 4. Un salon fini devient une note : l'animateur la propose, deux natifs la valident, elle est
--    publiée.

---------------------------------------------------------------------------
-- 1. Quota de traduction
---------------------------------------------------------------------------
create table if not exists public.translation_usage (
    user_id uuid not null references public.profiles (id) on delete cascade,
    day date not null default current_date,
    chars int not null default 0 check (chars >= 0),
    primary key (user_id, day)
);
alter table public.translation_usage enable row level security;
revoke all on public.translation_usage from public, anon, authenticated;

-- Réserve p_chars caractères pour aujourd'hui. Faux si la limite du jour serait dépassée
-- (réglable dans app_settings.limits : translate_chars_day, plus_translate_chars_day).
-- Appelée seulement par la fonction Edge, avec la clé de service.
create or replace function public.use_translation_quota(p_user uuid, p_chars int)
returns boolean language plpgsql security definer set search_path = '' as $$
declare
    cap int;
    used int;
begin
    if p_user is null or p_chars is null or p_chars < 1 then
        return false;
    end if;
    cap := case when public.is_plus(p_user) then public.app_limit('plus_translate_chars_day', 100000)
                else public.app_limit('translate_chars_day', 20000) end;
    insert into public.translation_usage as u (user_id, day, chars)
    values (p_user, current_date, 0)
    on conflict (user_id, day) do nothing;
    select u.chars into used from public.translation_usage u
    where u.user_id = p_user and u.day = current_date for update;
    if used + p_chars > cap then
        return false;
    end if;
    update public.translation_usage set chars = chars + p_chars where user_id = p_user and day = current_date;
    return true;
end;
$$;
revoke execute on function public.use_translation_quota(uuid, int) from public, anon, authenticated;
grant execute on function public.use_translation_quota(uuid, int) to service_role;

---------------------------------------------------------------------------
-- 2. Mots notés depuis une discussion
---------------------------------------------------------------------------
alter table public.notebook_entries drop constraint if exists notebook_entries_source_check;
alter table public.notebook_entries add constraint notebook_entries_source_check
    check (source in ('correction', 'call', 'note', 'post', 'manual', 'salon', 'chat'));

---------------------------------------------------------------------------
-- 3. Mes corrections, à réviser
---------------------------------------------------------------------------
-- Le JSON d'un message, ou null s'il est mal formé (un vieux message ne doit rien casser).
create or replace function public.try_jsonb(p_text text)
returns jsonb language plpgsql immutable set search_path = '' as $$
begin
    return p_text::jsonb;
exception when others then
    return null;
end;
$$;
revoke execute on function public.try_jsonb(text) from public, anon, authenticated;

-- Les plus récentes d'abord : celles des discussions (un message « correction » envoyé par
-- l'autre) et celles reçues sous mes publications. La langue est celle que j'apprends dans la
-- discussion (la langue maternelle de l'autre), ou celle de la publication.
create or replace function public.my_corrections(p_limit int default 60)
returns table (id text, original text, corrected text, note text, author text, language text,
               created_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select * from (
        select 'm:' || m.id::text, j ->> 'original', j ->> 'corrected', nullif(j ->> 'note', ''), p.first_name,
               coalesce((select l.language_code from public.user_languages l
                         where l.user_id = m.sender_id and l.is_native limit 1),
                        (select l.language_code from public.user_languages l
                         where l.user_id = auth.uid() and not l.is_native limit 1), 'fr'),
               m.created_at
        from public.messages m
        cross join lateral (select public.try_jsonb(m.body) as j) b
        join public.conversation_members cm on cm.conversation_id = m.conversation_id and cm.user_id = auth.uid()
        join public.profiles p on p.id = m.sender_id
        where m.kind = 'correction' and m.sender_id <> auth.uid()
          and coalesce(j ->> 'original', '') <> '' and coalesce(j ->> 'corrected', '') <> ''
        union all
        select 'p:' || c.id::text, c.original, c.corrected, c.note, a.first_name, po.language, c.created_at
        from public.post_corrections c
        join public.posts po on po.id = c.post_id and po.author_id = auth.uid()
        join public.profiles a on a.id = c.author_id
        where c.author_id <> auth.uid()
    ) x
    where auth.uid() is not null
    order by 7 desc
    limit least(greatest(coalesce(p_limit, 60), 1), 200);
$$;
revoke execute on function public.my_corrections(int) from public, anon;
grant execute on function public.my_corrections(int) to authenticated;

---------------------------------------------------------------------------
-- 4. Une note née d'un salon
---------------------------------------------------------------------------
-- L'animateur d'un salon fini propose une note (non publiée) ; elle part en relecture comme une
-- proposition d'amélioration. Une seule note par salon.
create or replace function public.propose_salon_note(
    p_salon uuid,
    p_title text,
    p_blocks jsonb,
    p_written_in text
)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    s public.salons;
    v_note uuid;
    v_slug text;
begin
    select * into s from public.salons where id = p_salon;
    if s.id is null or s.host_id <> auth.uid() then
        raise exception 'salon_not_host';
    end if;
    if s.ended_at is null then
        raise exception 'salon_not_ended';
    end if;
    if char_length(btrim(coalesce(p_title, ''))) not between 3 and 120 then
        raise exception 'title_length';
    end if;
    if p_blocks is null or jsonb_typeof(p_blocks) <> 'array' or jsonb_array_length(p_blocks) = 0
       or octet_length(p_blocks::text) > 20000 then
        raise exception 'blocks_invalid';
    end if;
    if p_written_in is null or p_written_in !~ '^[a-z]{2,3}$' then
        raise exception 'language_invalid';
    end if;
    v_slug := 'salon-' || replace(s.id::text, '-', '');
    if exists (select 1 from public.notes n where n.slug = v_slug) then
        raise exception 'note_exists';
    end if;
    insert into public.notes (slug, language, written_in, topic, level, title, blocks, read_minutes,
                              author_id, author_label, published)
    values (v_slug, s.language, p_written_in,
            case s.kind when 'lesson' then 'grammar' when 'culture' then 'culture' else 'expressions' end,
            coalesce(s.level, 'A2')::public.cefr_level, btrim(p_title), p_blocks,
            greatest(1, least(30, octet_length(p_blocks::text) / 1200 + 1)),
            auth.uid(), (select p.first_name from public.profiles p where p.id = auth.uid()), false)
    returning id into v_note;
    insert into public.note_proposals (note_id, author_id, blocks, changes, explanation)
    values (v_note, auth.uid(), p_blocks, array['culture'], left('Salon : ' || s.title, 1000));
    return v_note;
end;
$$;
revoke execute on function public.propose_salon_note(uuid, text, jsonb, text) from public, anon;
grant execute on function public.propose_salon_note(uuid, text, jsonb, text) to authenticated;

-- Voter : comme avant, et une note pas encore publiée (née d'un salon) l'est à son acceptation.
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
        update public.notes set blocks = p.blocks, updated_at = now(), reviewers = reviewers + yes, published = true
        where id = p.note_id;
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
