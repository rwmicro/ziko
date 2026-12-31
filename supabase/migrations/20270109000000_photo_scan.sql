-- Filtre de nudité et de violence sur les photos visibles par les membres (profil, couverture, publications).
-- La fonction « photo-upload » demande l'analyse à Google ; ici, le plafond du mois et le compte de ce qui s'est passé.
-- Peut être rejouée sans rien dupliquer.

-- clean : analysée ; refused : refusée ; skipped : plafond atteint, service muet ou filtre non configuré.
-- Vide pour les photos des discussions : elles ne sont jamais envoyées à Google.
alter table public.photo_uploads add column if not exists scan text check (scan in ('clean', 'refused', 'skipped'));

create table if not exists public.photo_scans (
    month date primary key,
    used int not null default 0,
    refused int not null default 0,
    last_ok_at timestamptz,
    last_error_at timestamptz
);
alter table public.photo_scans enable row level security;
revoke all on public.photo_scans from public, anon, authenticated;

-- Encore une analyse ce mois-ci ? Compte et répond d'un seul geste : deux envois simultanés ne dépassent pas
-- le plafond.
-- 1 000 par défaut : la part gratuite de Google.
create or replace function public.use_photo_scan()
returns boolean language plpgsql security definer set search_path = '' as $$
begin
    insert into public.photo_scans (month) values (date_trunc('month', now())::date) on conflict do nothing;
    update public.photo_scans s set used = s.used + 1
     where s.month = date_trunc('month', now())::date and s.used < public.app_limit('photo_scans_month', 1000);
    return found;
end;
$$;

create or replace function public.record_photo_scan(p_bucket text, p_path text, p_result text, p_failed boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    update public.photo_uploads u set scan = p_result where u.bucket_id = p_bucket and u.path = p_path;
    update public.photo_scans s
       set refused = s.refused + (p_result = 'refused')::int,
           last_error_at = case when p_failed then now() else s.last_error_at end,
           last_ok_at = case when p_result in ('clean', 'refused') then now() else s.last_ok_at end
     where s.month = date_trunc('month', now())::date;
end;
$$;

-- Pour la sonde du tableau de bord.
create or replace function public.photo_scan_usage()
returns table (used int, cap int, refused int, failing boolean)
language sql stable security definer set search_path = '' as $$
    select coalesce(s.used, 0), public.app_limit('photo_scans_month', 1000), coalesce(s.refused, 0),
           coalesce(s.last_error_at > coalesce(s.last_ok_at, '-infinity'), false)
    from (select 1) one
    left join public.photo_scans s on s.month = date_trunc('month', now())::date;
$$;

revoke execute on function public.use_photo_scan() from public, anon, authenticated;
revoke execute on function public.record_photo_scan(text, text, text, boolean) from public, anon, authenticated;
revoke execute on function public.photo_scan_usage() from public, anon, authenticated;
grant execute on function public.use_photo_scan() to service_role;
grant execute on function public.record_photo_scan(text, text, text, boolean) to service_role;
grant execute on function public.photo_scan_usage() to service_role;

insert into public.service_probes (id, layer, name) values
    ('q-photos', 'Quotas des forfaits', 'Analyse des photos (Google)')
on conflict (id) do nothing;
