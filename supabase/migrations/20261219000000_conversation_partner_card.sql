-- Toucher l'en-tête d'une discussion ouvre la fiche de l'autre personne.
-- Même format et mêmes règles que partner_suggestions / my_public_card (ville seulement si
-- show_city, âge calculé, jamais la date de naissance), mais seulement pour un membre de la discussion.
create or replace function public.conversation_partner_card(p_conversation uuid)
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
    select
        p.id,
        p.first_name,
        extract(year from age(p.birth_date))::int,
        case when p.show_city then p.city end,
        p.country_code,
        p.time_zone,
        p.is_verified,
        p.last_seen_at,
        native.language_code,
        learning.language_code,
        learning.level,
        p.correction_preference,
        p.interests,
        array(
            select unnest(p.interests)
            intersect
            select unnest(me.interests) from public.profiles me where me.id = auth.uid()
        )
    from public.conversation_members mine
    join public.conversation_members theirs
        on theirs.conversation_id = mine.conversation_id and theirs.user_id <> mine.user_id
    join public.profiles p on p.id = theirs.user_id
    join lateral (
        select l.language_code from public.user_languages l
        where l.user_id = p.id and l.is_native
        order by l.language_code
        limit 1
    ) native on true
    join lateral (
        select l.language_code, l.level from public.user_languages l
        where l.user_id = p.id and not l.is_native
        order by l.level, l.language_code
        limit 1
    ) learning on true
    where mine.conversation_id = p_conversation
      and mine.user_id = auth.uid()
    limit 1;
$$;
revoke execute on function public.conversation_partner_card(uuid) from public, anon;
grant execute on function public.conversation_partner_card(uuid) to authenticated;
