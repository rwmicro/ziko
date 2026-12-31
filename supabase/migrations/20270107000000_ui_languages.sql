-- Quatre langues de plus pour l'interface : anglais, espagnol, portugais du Brésil, japonais.
-- Les langues apprises et maternelles ne changent pas. Les notifications suivent (functions/_shared/langs.ts).
-- La valeur par défaut reste 'fr' : les versions déjà installées ne disent pas toujours leur langue,
-- et une version à jour écrit la sienne à chaque ouverture de session.

alter table public.profiles drop constraint if exists profiles_ui_language_check;
alter table public.profiles add constraint profiles_ui_language_check
    check (ui_language in ('fr', 'id', 'en', 'es', 'pt', 'ja'));

alter table public.support_tickets drop constraint if exists support_tickets_language_check;
alter table public.support_tickets add constraint support_tickets_language_check
    check (language in ('fr', 'id', 'en', 'es', 'pt', 'ja'));
