-- Retrouver quelqu'un qu'on connaît : chaque profil a un numéro à quatre chiffres, et
-- « Prénom#1234 » désigne une seule personne (comme Discord). Le numéro est tiré au hasard par
-- le serveur, à l'inscription et quand le prénom change si le couple est déjà pris ; l'app ne
-- peut jamais le choisir.

alter table public.profiles add column tag smallint check (tag between 1 and 9999);

-- Un numéro libre pour ce prénom (sans tenir compte de la casse), [p_self] mis à part.
create or replace function public.free_profile_tag(p_name text, p_self uuid)
returns smallint
language plpgsql volatile set search_path = '' as $$
declare
    t smallint;
begin
    for i in 1..60 loop
        t := (1 + floor(random() * 9999))::smallint;
        if not exists (
            select 1 from public.profiles p
            where lower(p.first_name) = lower(p_name) and p.tag = t and p.id <> p_self
        ) then
            return t;
        end if;
    end loop;
    -- Prénom très courant : on prend le premier numéro libre.
    select s::smallint into t
    from generate_series(1, 9999) s
    where not exists (
        select 1 from public.profiles p
        where lower(p.first_name) = lower(p_name) and p.tag = s and p.id <> p_self
    )
    limit 1;
    if t is null then
        raise exception 'no free tag for this first name';
    end if;
    return t;
end $$;
revoke execute on function public.free_profile_tag(text, uuid) from public, anon, authenticated;

-- Les profils existants reçoivent leur numéro un par un (pour que chaque tirage voie les précédents).
do $$
declare
    r record;
begin
    for r in select id, first_name from public.profiles where tag is null order by created_at loop
        update public.profiles set tag = public.free_profile_tag(r.first_name, r.id) where id = r.id;
    end loop;
end $$;

alter table public.profiles alter column tag set not null;
create unique index profiles_name_tag_unique on public.profiles (lower(first_name), tag);

-- En définisseur : l'app ne lit pas les autres profils ni ne tire le numéro elle-même.
create or replace function public.assign_profile_tag()
returns trigger
language plpgsql security definer set search_path = '' as $$
begin
    if tg_op = 'INSERT' then
        -- Jamais le numéro envoyé par l'app.
        new.tag := public.free_profile_tag(new.first_name, new.id);
    elsif lower(new.first_name) <> lower(old.first_name) or new.tag is distinct from old.tag then
        new.tag := old.tag;
        if exists (
            select 1 from public.profiles p
            where lower(p.first_name) = lower(new.first_name) and p.tag = new.tag and p.id <> new.id
        ) then
            new.tag := public.free_profile_tag(new.first_name, new.id);
        end if;
    end if;
    return new;
end $$;

revoke execute on function public.assign_profile_tag() from public, anon, authenticated;

create trigger profiles_assign_tag
    before insert or update of first_name, tag on public.profiles
    for each row execute function public.assign_profile_tag();

-- Mon identifiant, à montrer et à partager.
create or replace function public.my_tag()
returns smallint
language sql stable security definer set search_path = '' as $$
    select p.tag from public.profiles p where p.id = auth.uid();
$$;
revoke execute on function public.my_tag() from public, anon;
grant execute on function public.my_tag() to authenticated;

-- La fiche de « Prénom#1234 » : même format que conversation_partner_card, plus le numéro.
-- Rien si c'est moi, si l'un a bloqué l'autre, ou si le profil n'a pas encore ses langues.
create or replace function public.find_partner_by_tag(p_name text, p_tag int)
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
    common_interests text[],
    tag smallint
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
        ),
        p.tag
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
    where auth.uid() is not null
      and lower(p.first_name) = lower(btrim(p_name))
      and p.tag = p_tag
      and p.id <> auth.uid()
      and not exists (
          select 1 from public.blocks b
          where (b.blocker_id = auth.uid() and b.blocked_id = p.id)
             or (b.blocker_id = p.id and b.blocked_id = auth.uid())
      )
    limit 1;
$$;
revoke execute on function public.find_partner_by_tag(text, int) from public, anon;
grant execute on function public.find_partner_by_tag(text, int) to authenticated;
