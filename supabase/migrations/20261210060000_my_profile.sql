-- « Modifier le profil » et l'en-tête de l'onglet Moi relisent ma ville, cachée aux autres
-- depuis le durcissement (la colonne city n'est plus lisible directement). Cette fonction
-- ne renvoie que la ligne de la personne connectée.
create or replace function public.my_profile()
returns jsonb language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'first_name', p.first_name,
        'city', p.city,
        'show_city', p.show_city,
        'time_zone', p.time_zone,
        'interests', coalesce(to_jsonb(p.interests), '[]'::jsonb)
    )
    from public.profiles p
    where p.id = auth.uid();
$$;
revoke execute on function public.my_profile() from public, anon;
grant execute on function public.my_profile() to authenticated;
