# Sous-titres des salons

Un agent LiveKit qui transcrit en direct ce qui se dit sur la scène d'un salon (voir `agent.py`).
Sans lui, les salons marchent ; seuls les sous-titres restent vides.

```
salon-token (roomConfig.agents = salon-captions) ──► LiveKit envoie l'agent dans la salle
agent ──► micro de chaque personne sur scène ──► Deepgram ──► texte « lk.transcription » ──► l'app
```

La traduction du texte se fait ensuite **sur le téléphone** (même traducteur que « Traduire » sous
une publication du Fil) : rien d'autre ne part chez un tiers.

## Mise en route (à faire par toi : ce sont des comptes et des clés)

1. deepgram.com → compte → **API Keys** → nouvelle clé. **Elle est secrète** : ne la colle jamais
   dans une discussion, un ticket ou un commit.
2. Installer la CLI LiveKit (`lk`), puis `lk cloud auth` (connexion au projet LiveKit des appels).
3. Depuis ce dossier :
   ```sh
   lk agent create            # première fois : crée l'agent dans le projet LiveKit Cloud
   lk agent update-secrets --secrets DEEPGRAM_API_KEY=…   # tape la clé toi-même
   lk agent deploy            # les fois suivantes
   ```
   LiveKit Cloud fournit déjà `LIVEKIT_URL`, `LIVEKIT_API_KEY` et `LIVEKIT_API_SECRET` à l'agent.
4. Vérifier : ouvre un salon depuis l'app (compte Plus), parle ; le texte apparaît sous la scène.

En local : `pip install -r requirements.txt`, les quatre variables ci-dessus dans l'environnement,
puis `python agent.py dev`.

## Coût et données

- Deepgram facture à la minute de son transcrit (une piste par personne sur scène qui parle).
  Les salons sans sous-titres (case décochée à l'ouverture) ne coûtent rien.
- Le son n'est ni enregistré ni gardé ; le texte part dans la salle et n'est stocké nulle part.
- LiveKit et Deepgram ne reçoivent que l'identifiant du compte, ni prénom ni e-mail.
