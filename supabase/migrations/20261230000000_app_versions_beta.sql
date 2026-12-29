-- L'app lit désormais sa version minimale (app_config) et se bloque en dessous.

-- La valeur de départ (1.0.0) bloquerait les testeurs, qui ont la 0.2.0. Un réglage déjà changé reste.
update public.app_versions
   set min_version = '0.2.0', latest_version = '0.2.0', updated_at = now()
 where min_version = '1.0.0' and latest_version = '1.0.0';

-- Une faute de frappe fermerait l'app à tout le monde : des nombres séparés par des points,
-- et jamais un minimum au-dessus de la dernière version publiée.
alter table public.app_versions drop constraint if exists app_versions_readable;
alter table public.app_versions add constraint app_versions_readable check (
    case when min_version ~ '^\d{1,4}\.\d{1,4}\.\d{1,4}$' and latest_version ~ '^\d{1,4}\.\d{1,4}\.\d{1,4}$'
         then string_to_array(min_version, '.')::int[] <= string_to_array(latest_version, '.')::int[]
         else false end
);
