-- Nouveaux fonds de discussion : désert, savane, aurore et deux motifs doodle
-- (clair et sombre), dans la veine du fond de chat WhatsApp.
--
-- La contrainte de la colonne conversations.background est élargie ; les anciennes
-- conversations gardent leur fond. Aucune autre règle ne change : l'app reste seule
-- à décider quels fonds elle propose, le serveur vérifie seulement qu'ils existent.
---------------------------------------------------------------------------
-- 1. Fonds autorisés
---------------------------------------------------------------------------
alter table public.conversations drop constraint if exists conversations_background_check;
alter table public.conversations add constraint conversations_background_check
    check (background in (
        'sky', 'beach', 'forest', 'lagoon', 'sakura',
        'desert', 'savanna', 'aurora', 'doodle_sand', 'doodle_night',
        'none'
    ));
