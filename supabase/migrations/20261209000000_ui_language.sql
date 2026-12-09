-- Langue de l'app (français ou indonésien), pour envoyer les notifications dans la même langue.
--
-- L'app la met à jour à chaque ouverture, d'après la langue du téléphone. Les fonctions push et
-- reminders la lisent pour choisir les textes de supabase/functions/_shared/copy.ts.
-- Par défaut le français, comme l'app.

alter table public.profiles
    add column if not exists ui_language text not null default 'fr'
    check (ui_language in ('fr', 'id'));

grant update (ui_language) on public.profiles to authenticated;
