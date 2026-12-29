-- Tableau de bord admin protégé par Cloudflare Access :
--   - plus de mot de passe ni de double authentification dans le dashboard ;
--   - le middleware lit l'e-mail authentifié par Cloudflare Access, vérifie qu'il est dans
--     l'équipe, puis ouvre une session Supabase avec un lien magique à usage unique ;
--   - admin_role() accepte ces sessions (JWT « amr » = otp/magiclink) en plus des anciennes
--     sessions aal2, sans ouvrir l'accès aux sessions mot de passe seules.
-- À exécuter dans le dépôt de l'app, après 20270104000000_bookmarks.sql. Relançable sans erreur.

-- 1. Les sessions ouvertes automatiquement depuis Cloudflare Access (lien magique) suffisent.
create or replace function public.admin_role()
returns public.admin_role language sql stable security definer set search_path = '' as $$
    select m.role from public.admin_members m
    where m.user_id = auth.uid()
      and (
        coalesce(auth.jwt() ->> 'aal', '') = 'aal2'
        or exists (
          select 1
          from jsonb_array_elements(coalesce(auth.jwt() -> 'amr', '[]'::jsonb)) as e
          where e ->> 'method' in ('otp', 'magiclink')
        )
      );
$$;

-- 2. Retrouve un membre de l'équipe par son e-mail Cloudflare Access (réservé à service_role).
create or replace function public.admin_lookup_cloudflare(p_email text)
returns table (user_id uuid, display_name text, role public.admin_role, email text)
language sql stable security definer set search_path = '' as $$
    select m.user_id, m.display_name, m.role, u.email::text
    from public.admin_members m
    join auth.users u on u.id = m.user_id
    where lower(u.email) = lower(btrim(p_email))
    limit 1;
$$;
revoke all on function public.admin_lookup_cloudflare(text) from public, anon, authenticated;
grant execute on function public.admin_lookup_cloudflare(text) to service_role;

-- 3. Retrouve le compte Auth d'un e-mail pour l'ajout d'un membre (réservé à service_role).
create or replace function public.admin_auth_user_by_email(p_email text)
returns uuid language sql stable security definer set search_path = '' as $$
    select u.id from auth.users u
    where lower(u.email) = lower(btrim(p_email))
    limit 1;
$$;
revoke all on function public.admin_auth_user_by_email(text) from public, anon, authenticated;
grant execute on function public.admin_auth_user_by_email(text) to service_role;

-- 4. Les membres déjà invités mais pas encore confirmés doivent pouvoir ouvrir leur session
--    automatique via le lien magique généré côté serveur.
update auth.users u
set email_confirmed_at = coalesce(u.email_confirmed_at, now())
where u.id in (select m.user_id from public.admin_members m)
  and u.email_confirmed_at is null;
