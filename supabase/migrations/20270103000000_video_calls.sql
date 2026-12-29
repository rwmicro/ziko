-- Appels vidéo. Un appel commence toujours en audio ; chacun allume sa caméra s'il le veut, et l'image
-- de l'autre ne s'affiche qu'après accord (dans l'app). Côté serveur, une seule règle : l'interrupteur
-- « video » du tableau de bord (app_settings, kill_switches). Coupé, le jeton LiveKit de l'appel
-- (fonction livekit-token) n'ouvre que le micro. Il compte pour les appels qui commencent : un appel
-- déjà en cours garde son jeton.

create or replace function public.video_open()
returns boolean language sql stable security definer set search_path = '' as $$
    select coalesce((select (s.value ->> 'video')::boolean from public.app_settings s where s.key = 'kill_switches'), true);
$$;
revoke execute on function public.video_open() from public, anon, authenticated;
grant execute on function public.video_open() to service_role;
