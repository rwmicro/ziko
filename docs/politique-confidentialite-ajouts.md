# Politique de confidentialité : ajouts à publier

Texte à reprendre sur https://ziko.help/confidentialite/ (version du 8 décembre 2026) **avant** d'ouvrir les
fonctions concernées. Brouillon déduit du code, pas un avis juridique : à relire, et à traduire en indonésien.
Ne garde que les prestataires réellement activés.

## Tableau « Les données que nous collectons »

| Donnée | Pourquoi |
| --- | --- |
| Ta voix et sa transcription pendant un appel, si vous activez les sous-titres tous les deux | Afficher les sous-titres. Ton téléphone transcrit lui-même quand il sait le faire ; sinon le son est transcrit par notre prestataire, en direct. Ni le son ni le texte ne sont gardés par Ziko |
| Ton image pendant un appel, si tu allumes ta caméra | La montrer à l'autre, qui choisit de l'afficher ou non. Elle n'est jamais enregistrée |
| La voix des personnes sur scène dans un salon vocal | Afficher les sous-titres du salon, en direct |
| Les textes que tu demandes de traduire, de reformuler ou de compléter, avec les derniers messages ou phrases utiles au contexte | Te donner la traduction ou l'aide demandée |
| Prénom, langues, niveau, centres d'intérêt et ville des deux partenaires, disponibilités, nombre de corrections et minutes d'appel | Proposer des sujets et des créneaux d'appel, et rappeler l'équilibre de l'échange |
| Tes photos de profil, de couverture et de publication, au moment où tu les envoies | Refuser automatiquement la nudité et la violence. Une photo refusée n'est pas gardée. Les photos envoyées dans une discussion ne sont pas analysées |
| Rapport de plantage, si tu acceptes de l'envoyer : endroit du code, version de l'app et du téléphone. Sans nom, sans identifiant et sans message d'erreur | Corriger Ziko. Effacé après 90 jours |
| Ta réponse à « Comment s'est passé l'appel ? » | Suivre la qualité des appels. L'autre ne la voit pas. Effacée après 90 jours |
| L'ancienne version d'un message que tu modifies ou supprimes, et la photo ou le vocal si un signalement est ouvert | Traiter un signalement. Le texte est effacé après 90 jours |
| Les messages, publications et notes que tu gardes, et tes réactions | Les retrouver. Les autres voient tes réactions, jamais ce que tu gardes |
| Ce que tu écris à l'équipe (question, problème dans l'app, recours) et sa réponse | Te répondre. La version de l'app et le système partent avec un problème signalé |
| Une copie de la publication ou du commentaire que quelqu'un signale | Traiter le signalement, même si son auteur l'efface ensuite |
| La régularité de tes réponses aux premières demandes | Classer les partenaires proposés. Ce niveau n'est montré à personne |

La transcription d'un message vocal se fait entièrement sur le téléphone de la personne qui le lit : le son n'est
envoyé à personne. Le dire dans la page, puisque ce son est celui de quelqu'un d'autre.

## Tableau des prestataires

| Prestataire | Rôle | Lieu |
| --- | --- | --- |
| Speechmatics | Transcription des appels, quand le téléphone ne sait pas la faire | Serveur de l'Union européenne |
| Deepgram | Sous-titres des salons vocaux | Serveur de l'Union européenne |
| Anthropic (Claude) | Aide pendant les appels, reformulation, traduction selon le ton, sujets, créneaux | États-Unis (à confirmer au contrat) |
| DeepL (ou Google Cloud Translation) | Traduction, quand le téléphone ne sait pas la faire | À confirmer au contrat |
| Google Cloud Vision | Filtre de nudité et de violence sur les photos de profil, de couverture et de publication | Point d'accès de l'Union européenne ; photo traitée en mémoire, sans être enregistrée |
| Brevo | E-mail aux comptes inactifs | Union européenne |

Modifier aussi la ligne LiveKit Cloud : « Transport du son **et de l'image** des appels, **et du son des salons vocaux**, en direct ».

## « Sur quelle base »

Ajouter au consentement : « les sous-titres d'appel : ils ne démarrent que si vous les acceptez tous les deux, et
chacun peut les arrêter à tout moment ».

Rapports de plantage : consentement aussi, demandé après le premier plantage, modifiable dans Moi > Sécurité.

## « Tes droits »

« Télécharger mes données » (Moi > Compte) donne tout de suite un fichier JSON, sans passer par un e-mail.

## À vérifier avant de publier

- Signer l'accord de sous-traitance (DPA) de chaque prestataire, et noter sa durée de conservation et l'usage pour
  l'entraînement de ses modèles : la page promet qu'ils ne peuvent pas utiliser les données pour eux-mêmes.
- Vérifier la région du projet Supabase de production et celle de LiveKit Cloud (la page dit « Union européenne »).
- Reporter les mêmes données dans les étiquettes de l'App Store, la section « Sécurité des données » de Play et
  `PrivacyInfo.xcprivacy`.
- La page promet de prévenir dans l'app avant un changement important.
