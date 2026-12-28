-- Droits exacts sur les premières tables, plafonds des fonctions IA et clés de transcription.
--
-- 1. Les premières tables ont été créées quand Supabase donnait encore tous les droits à
--    « authenticated » par défaut. Les migrations suivantes n'ont fait qu'ajouter des droits : UPDATE,
--    DELETE et TRUNCATE sont restés ouverts (sur conversation_members et messages, par exemple).
--    On retire tout, puis on redonne ce dont l'app a besoin. À l'inverse, un projet récent n'avait
--    aucun droit sur les disponibilités : elles sont accordées ici.
-- 2. Les fonctions IA (Claude) comptaient seulement les caractères de la phrase : dix mille phrases
--    d'une lettre passaient. Elles comptent aussi les demandes.
-- 3. Une clé Speechmatics coûte de l'argent à la minute : il faut un appel en cours, Ziko Plus pour
--    l'un des deux, et un nombre de clés borné par jour.
-- 4. Le seau des selfies accepte des images de 10 Mo au plus, comme les autres.

---------------------------------------------------------------------------
-- 1. Droits exacts
---------------------------------------------------------------------------
revoke all on public.profiles, public.user_languages, public.blocks, public.conversations,
    public.conversation_members, public.messages, public.user_availabilities,
    public.availability_blocks from anon, authenticated;

grant select (id, first_name, avatar_path, cover_path, country_code, show_city, time_zone,
              correction_preference, is_verified, created_at, last_seen_at, interests)
    on public.profiles to authenticated;
grant insert on public.profiles to authenticated;
grant update (first_name, city, show_city, country_code, time_zone, ui_language, interests,
              correction_preference, contact_policy, is_fasting, ramadan_buka_puasa, ramadan_sahur)
    on public.profiles to authenticated;

grant select, insert, update, delete on public.user_languages to authenticated;
grant select, insert, delete on public.blocks to authenticated;

grant select on public.conversations to authenticated;
-- Le marqueur de lecture passe par mark_read et partner_read_up_to.
grant select (conversation_id, user_id, joined_at) on public.conversation_members to authenticated;

grant select on public.messages to authenticated;
grant insert (id, conversation_id, sender_id, kind, body, media_path, reply_to_id, original_text)
    on public.messages to authenticated;

grant select, insert, update, delete on public.user_availabilities to authenticated;
grant select, insert, update, delete on public.availability_blocks to authenticated;

-- Les prochaines tables naissent fermées : chaque migration accorde ce qu'il faut.
alter default privileges in schema public revoke all on tables from anon, authenticated;

---------------------------------------------------------------------------
-- 2. Plafond des fonctions IA : caractères et nombre de demandes
---------------------------------------------------------------------------
alter table public.translation_usage
    add column if not exists ai_requests int not null default 0 check (ai_requests >= 0);

-- Réserve une demande à Claude et ses caractères. Faux si l'une des deux limites du jour serait
-- dépassée (réglable dans app_settings.limits : ai_requests_day, plus_ai_requests_day).
-- Une heure de sous-titres fait environ 600 phrases, d'où la limite haute de Ziko Plus.
create or replace function public.use_ai_quota(p_user uuid, p_chars int)
returns boolean language plpgsql security definer set search_path = '' as $$
declare
    cap int;
    used int;
begin
    if p_user is null then
        return false;
    end if;
    cap := case when public.is_plus(p_user) then public.app_limit('plus_ai_requests_day', 3000)
                else public.app_limit('ai_requests_day', 150) end;
    insert into public.translation_usage as u (user_id, day, chars)
    values (p_user, current_date, 0)
    on conflict (user_id, day) do nothing;
    select u.ai_requests into used from public.translation_usage u
    where u.user_id = p_user and u.day = current_date for update;
    if used >= cap or not public.use_translation_quota(p_user, p_chars) then
        return false;
    end if;
    update public.translation_usage set ai_requests = ai_requests + 1
    where user_id = p_user and day = current_date;
    return true;
end;
$$;
revoke execute on function public.use_ai_quota(uuid, int) from public, anon, authenticated;
grant execute on function public.use_ai_quota(uuid, int) to service_role;

---------------------------------------------------------------------------
-- 3. Transcription d'un appel
---------------------------------------------------------------------------
create table if not exists public.call_transcription_usage (
    user_id uuid not null references public.profiles (id) on delete cascade,
    day date not null default current_date,
    keys int not null default 0 check (keys >= 0),
    primary key (user_id, day)
);
alter table public.call_transcription_usage enable row level security;
revoke all on public.call_transcription_usage from public, anon, authenticated;

-- Une personne peut-elle faire transcrire sa voix pendant cet appel ? Ziko Plus suffit pour l'un des
-- deux : les sous-titres de l'un ont besoin de la voix de l'autre.
-- p_with_key : le téléphone ne sait pas transcrire seul, il lui faut une clé, comptée ici.
-- Renvoie 'ok', 'call_unavailable', 'plus_required' ou 'transcription_quota'.
create or replace function public.use_call_transcription(p_call uuid, p_user uuid, p_with_key boolean)
returns text language plpgsql security definer set search_path = '' as $$
declare
    c record;
    used int;
begin
    if public.call_room_for(p_call, p_user) is null then
        return 'call_unavailable';
    end if;
    select x.caller_id, x.callee_id into c from public.calls x where x.id = p_call;
    if not (public.is_plus(c.caller_id) or public.is_plus(c.callee_id)) then
        return 'plus_required';
    end if;
    if not coalesce(p_with_key, true) then
        return 'ok';
    end if;
    insert into public.call_transcription_usage as u (user_id, day)
    values (p_user, current_date)
    on conflict (user_id, day) do nothing;
    select u.keys into used from public.call_transcription_usage u
    where u.user_id = p_user and u.day = current_date for update;
    if used >= public.app_limit('transcription_keys_day', 40) then
        return 'transcription_quota';
    end if;
    update public.call_transcription_usage set keys = keys + 1
    where user_id = p_user and day = current_date;
    return 'ok';
end;
$$;
revoke execute on function public.use_call_transcription(uuid, uuid, boolean) from public, anon, authenticated;
grant execute on function public.use_call_transcription(uuid, uuid, boolean) to service_role;

---------------------------------------------------------------------------
-- 4. Seau des selfies
---------------------------------------------------------------------------
update storage.buckets
set file_size_limit = 10485760,
    allowed_mime_types = array['image/jpeg', 'image/png', 'image/webp']
where id = 'selfies';
