-- Visites du profil (Ziko Plus, maquette 14) : qui a ouvert ma fiche de partenaire cette semaine.
--
-- Tout le monde laisse une trace en ouvrant une fiche ; seuls les membres Plus voient qui.
-- Sans Plus, la base ne renvoie en clair que la visite la plus récente : les autres arrivent
-- sans nom, sans âge, sans ville et sans identifiant, pour que l'app ne puisse pas les « déflouter ».
-- La table n'est lisible par personne : on écrit et on lit par les deux fonctions ci-dessous.

create table if not exists public.profile_visits (
    viewer_id uuid not null references public.profiles (id) on delete cascade,
    viewed_id uuid not null references public.profiles (id) on delete cascade,
    -- Une ligne par paire : revoir une fiche remet seulement l'heure à jour.
    visited_at timestamptz not null default now(),
    primary key (viewer_id, viewed_id),
    check (viewer_id <> viewed_id)
);
create index if not exists profile_visits_viewed_idx on public.profile_visits (viewed_id, visited_at desc);
alter table public.profile_visits enable row level security;
revoke all on public.profile_visits from public, anon, authenticated;

-- Combien de jours l'écran remonte (« cette semaine »), et combien de temps la base garde une visite.
create or replace function public.profile_visits_window()
returns interval language sql immutable set search_path = '' as $$ select interval '7 days' $$;
revoke execute on function public.profile_visits_window() from public, anon, authenticated;

-- J'ouvre la fiche de [viewed] : la visite est notée (ou son heure mise à jour).
-- Rien n'est noté pour soi-même, un profil disparu, ou quand l'un a bloqué l'autre.
-- Ne lève pas d'erreur : l'app l'appelle en passant, sans attendre la réponse.
create or replace function public.record_profile_visit(viewed uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or viewed is null or viewed = auth.uid() then
        return;
    end if;
    if not exists (select 1 from public.profiles where id = auth.uid())
       or not exists (select 1 from public.profiles where id = viewed) then
        return;
    end if;
    if exists (
        select 1 from public.blocks b
        where (b.blocker_id = viewed and b.blocked_id = auth.uid())
           or (b.blocker_id = auth.uid() and b.blocked_id = viewed)
    ) then
        return;
    end if;
    insert into public.profile_visits (viewer_id, viewed_id) values (auth.uid(), viewed)
    on conflict (viewer_id, viewed_id) do update set visited_at = now();
end;
$$;
revoke execute on function public.record_profile_visit(uuid) from public, anon;
grant execute on function public.record_profile_visit(uuid) to authenticated;

-- Les visites de ma fiche sur 7 jours, la plus récente d'abord (50 au plus).
-- Les comptes bloqués (dans un sens ou l'autre) et bannis n'apparaissent pas.
-- hidden = true : visite comptée mais floutée, faute de Plus. La ville suit le choix show_city.
create or replace function public.my_profile_visits()
returns table (
    viewer_id uuid,
    first_name text,
    age int,
    city text,
    visited_at timestamptz,
    hidden boolean
)
language sql stable security definer set search_path = '' as $$
    with visits as (
        select v.viewer_id, p.first_name,
               extract(year from age(p.birth_date))::int as age,
               case when p.show_city then p.city end as city,
               v.visited_at,
               row_number() over (order by v.visited_at desc) as rank
        from public.profile_visits v
        join public.profiles p on p.id = v.viewer_id
        left join auth.users u on u.id = v.viewer_id
        where v.viewed_id = auth.uid()
          and v.visited_at > now() - public.profile_visits_window()
          and coalesce(u.banned_until, '-infinity') <= now()
          and not exists (
              select 1 from public.blocks b
              where (b.blocker_id = v.viewer_id and b.blocked_id = v.viewed_id)
                 or (b.blocker_id = v.viewed_id and b.blocked_id = v.viewer_id)
          )
    ),
    plus as (select public.is_plus(auth.uid()) as member)
    select case when shown then v.viewer_id end,
           case when shown then v.first_name end,
           case when shown then v.age end,
           case when shown then v.city end,
           v.visited_at,
           not shown
    from visits v, plus,
         lateral (select plus.member or v.rank = 1 as shown) s
    order by v.visited_at desc
    limit 50;
$$;
revoke execute on function public.my_profile_visits() from public, anon;
grant execute on function public.my_profile_visits() to authenticated;

-- Ménage de nuit : une visite de plus de 7 jours ne sert plus à rien, elle est effacée.
create or replace function public.purge_profile_visits()
returns void language sql security definer set search_path = '' as $$
    delete from public.profile_visits where visited_at < now() - public.profile_visits_window();
$$;
revoke execute on function public.purge_profile_visits() from public, anon, authenticated;

do $$
begin
    perform cron.schedule('kiko-profile-visits-purge', '47 3 * * *', 'select public.purge_profile_visits()');
exception when others then
    raise notice 'pg_cron indisponible (base locale ?) : %', sqlerrm;
end;
$$;

-- Export RGPD : les fiches que la personne a ouvertes ces 7 derniers jours rejoignent l'archive.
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
        'notification_prefs', (select to_jsonb(n) - 'user_id' from public.notification_prefs n where n.user_id = g.user_id),
        'profiles_visited', (select coalesce(jsonb_agg(jsonb_build_object('at', v.visited_at, 'profile', v.viewed_id) order by v.visited_at), '[]')
                             from public.profile_visits v where v.viewer_id = g.user_id)
    ) into result;
    perform public.admin_log('gdpr', g.user_id, g.member_label, 'Export préparé', jsonb_build_object('request', p_request));
    return result;
end;
$$;
