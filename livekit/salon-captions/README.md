# Sous-titres des salons

Un agent LiveKit qui transcrit en direct ce qui se dit sur la scène d'un salon (voir `agent.py`).
Sans lui, les salons marchent ; seuls les sous-titres restent vides.

```
salon-token (roomConfig.agents = salon-captions) ──► LiveKit envoie l'agent dans la salle
agent ──► micro de chaque personne sur scène ──► Deepgram ou TinyASR ──► texte « lk.transcription » ──► l'app
```

La traduction du texte se fait ensuite **sur le téléphone** (même traducteur que « Traduire » sous
une publication du Fil) : rien d'autre ne part chez un tiers.

## Deux moteurs

| | Deepgram | TinyASR |
| --- | --- | --- |
| Où | service en ligne (Europe) | dans l'agent, sans service extérieur |
| Langues ici | 14, plus « multi » | français, allemand, indonésien, malais |
| Coût | à la minute | le processeur de l'agent |

Par défaut Deepgram transcrit, et TinyASR prend le relais s'il tombe en panne ou si la clé manque.
`CAPTIONS_ENGINE=tinyasr` inverse l'ordre : le son reste alors dans LiveKit et l'agent, et Deepgram ne sert
que de secours ou pour les autres langues. Le choix est dans `engines.py`.

TinyASR est compilé dans l'image par le `Dockerfile`, à une version fixée, avec les empreintes des
modèles vérifiées. À savoir :

- **Licence GPL v3**, code et modèles : l'utiliser sur un serveur ne pose pas de condition, mais le mettre
  dans l'app Android ou iPhone obligerait à publier le code de l'app. Il reste donc ici ; les téléphones ont
  ML Kit et la reconnaissance d'Apple.
- **Processeur** : environ 17 % d'un cœur par personne qui parle (mesuré sur un PC, avec une voix de
  synthèse). Si la machine prend plus de 10 s de retard, l'agent passe à l'autre moteur.
- Une erreur interne de TinyASR arrête le processus du salon concerné, pas les autres.
- Sa qualité n'a été essayée que sur des phrases de synthèse : à comparer à Deepgram sur de vrais salons
  avant de le mettre en premier.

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
   `lk` construit l'image avec le `Dockerfile` de ce dossier. Pour mettre TinyASR en premier, ajoute
   `CAPTIONS_ENGINE=tinyasr` aux secrets.
4. Vérifier : ouvre un salon depuis l'app (compte Plus), parle ; le texte apparaît sous la scène.

En local : `pip install -r requirements.txt`, les quatre variables ci-dessus dans l'environnement,
puis `python agent.py dev`. Sans `TINYASR_DIR` (dossier de `libtinyasr.so`, `silero_vad.onnx` et des
modèles `.tzf`), seul Deepgram est utilisé.

Tests : `pip install -r requirements.txt pytest`, puis `python -m pytest` dans ce dossier.

## Coût et données

- Deepgram facture à la minute de son transcrit (une piste par personne sur scène qui parle).
  Les salons sans sous-titres (case décochée à l'ouverture) ne coûtent rien.
- Le son n'est ni enregistré ni gardé ; le texte part dans la salle et n'est stocké nulle part.
- Avec TinyASR, le son ne sort pas de LiveKit et de l'agent.
- LiveKit et Deepgram ne reçoivent que l'identifiant du compte, ni prénom ni e-mail.
