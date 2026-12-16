-- « Voir mon profil » (onglet Moi) montre la fiche que voient les autres (maquette 12).
-- Cette fonction renvoie la ligne de la personne connectée au même format que
-- partner_suggestions, avec les mêmes règles : la ville seulement si show_city, l'âge
-- calculé (jamais la date de naissance), la première langue apprise par niveau.
create or replace function public.my_public_card()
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
        '{}'::text[]
    from public.profiles p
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
    where p.id = auth.uid();
$$;
revoke execute on function public.my_public_card() from public, anon;
grant execute on function public.my_public_card() to authenticated;
