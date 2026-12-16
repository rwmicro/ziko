-- Message traduit avant l'envoi : ce que l'auteur avait écrit, dans sa langue.
-- L'autre voit seulement la mention « Traduit » ; l'auteur retrouve son texte d'origine sur tous ses appareils.
alter table public.messages
    add column if not exists original_text text check (char_length(original_text) <= 4000);

-- L'insertion reste limitée à une liste de colonnes (le serveur date les messages).
grant insert (original_text) on public.messages to authenticated;
