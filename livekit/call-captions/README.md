# Agent de sous-titres pour les appels 1-à-1 (`call-captions`)

Transcrit en direct les appels audio entre deux partenaires (`fr` + `id` en mode `multi`), avec :
- **Vocabulaire personnalisé** (`keyterms`) : prénoms, villes, centres d'intérêt, 50 derniers mots des carnets et mots du parcours en cours.
- **Résultats intermédiaires & finaux** sur le sujet `lk.transcription` (seuls les finaux sont traduits par `call-subtitle-translate`).
- **Ponctuation automatique** activée.
- **Traitement en UE & rétention zéro** (`DEEPGRAM_EU_BASE_URL`).

## Variables d'environnement
- `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`
- `DEEPGRAM_API_KEY`
- `DEEPGRAM_EU_BASE_URL` (par défaut `https://api.eu.deepgram.com/v1/listen`)
