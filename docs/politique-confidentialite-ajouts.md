# Politique de confidentialité : ajouts à publier

Texte à reprendre sur https://ziko.help/confidentialite/ (version du 8 décembre 2026) **avant** d'ouvrir les
fonctions concernées. Brouillon déduit du code, pas un avis juridique : à relire, et à traduire en indonésien.
Ne garde que les prestataires réellement activés.

## Tableau « Les données que nous collectons »

| Donnée | Pourquoi |
| --- | --- |
| Ta voix et sa transcription pendant un appel, si vous activez les sous-titres tous les deux | Afficher les sous-titres. Ton téléphone transcrit lui-même quand il sait le faire ; sinon le son est transcrit par notre prestataire, en direct. Ni le son ni le texte ne sont gardés par Ziko |
| La voix des personnes sur scène dans un salon vocal | Afficher les sous-titres du salon, en direct |
| Les textes que tu demandes de traduire, de reformuler ou de compléter, avec les derniers messages ou phrases utiles au contexte | Te donner la traduction ou l'aide demandée |
| Prénom, langues, niveau, centres d'intérêt et ville des deux partenaires, disponibilités, nombre de corrections et minutes d'appel | Proposer des sujets et des créneaux d'appel, et rappeler l'équilibre de l'échange |

## Tableau des prestataires

| Prestataire | Rôle | Lieu |
| --- | --- | --- |
| Speechmatics | Transcription des appels, quand le téléphone ne sait pas la faire | Serveur de l'Union européenne |
| Deepgram | Sous-titres des salons vocaux | Serveur de l'Union européenne |
| Anthropic (Claude) | Aide pendant les appels, reformulation, traduction selon le ton, sujets, créneaux | États-Unis (à confirmer au contrat) |
| DeepL (ou Google Cloud Translation) | Traduction, quand le téléphone ne sait pas la faire | À confirmer au contrat |
| Brevo | E-mail aux comptes inactifs | Union européenne |

Modifier aussi la ligne LiveKit Cloud : « Transport du son des appels **et des salons vocaux**, en direct ».

## « Sur quelle base »

Ajouter au consentement : « les sous-titres d'appel : ils ne démarrent que si vous les acceptez tous les deux, et
chacun peut les arrêter à tout moment ».

## À vérifier avant de publier

- Signer l'accord de sous-traitance (DPA) de chaque prestataire, et noter sa durée de conservation et l'usage pour
  l'entraînement de ses modèles : la page promet qu'ils ne peuvent pas utiliser les données pour eux-mêmes.
- Vérifier la région du projet Supabase de production et celle de LiveKit Cloud (la page dit « Union européenne »).
- Reporter les mêmes données dans les étiquettes de l'App Store, la section « Sécurité des données » de Play et
  `PrivacyInfo.xcprivacy`.
- La page promet de prévenir dans l'app avant un changement important.
