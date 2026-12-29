// Sous-titres en direct — Section 2 : traduction phrase par phrase et repérage
// de 0 à 2 mots à garder au carnet.
//
// Appelée côté app à chaque phrase finale :
// { langues_appel?, locuteur, lecteur_natif, apprenant_de_cette_langue, niveau_apprenant?, contexte?, phrase }
// → { traduction: string | null, mots: [{ forme, base, sens }] }
//
// Secret requis : ANTHROPIC_API_KEY (503 si absent).
// Modèle : ANTHROPIC_SUBTITLE_MODEL, sinon claude-haiku-5-5. ANTHROPIC_MODEL ne compte pas ici : la
// vitesse passe avant (voir _shared/subtitle_prompt.ts).
import { askClaudeJson } from "../_shared/claude.ts";
import { adminClient, json } from "../_shared/db.ts";
import { sanitizeSubtitleTranslation } from "../_shared/call_assist.ts";
import { OUTPUT_SCHEMA, SUBTITLE_MAX_TOKENS, SUBTITLE_MODEL, SYSTEM_PROMPT } from "../_shared/subtitle_prompt.ts";

const MAX_PHRASE = 500;
const MAX_CONTEXT_ITEMS = 6;
const MAX_CONTEXT_TEXT = 250;
const LANGS = new Set(["fr", "id"]);

interface ContextLine {
  auteur?: unknown;
  texte?: unknown;
}

interface RequestBody {
  langues_appel?: unknown;
  locuteur?: unknown;
  lecteur_natif?: unknown;
  apprenant_de_cette_langue?: unknown;
  niveau_apprenant?: unknown;
  contexte?: unknown;
  phrase?: unknown;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  const apiKey = Deno.env.get("ANTHROPIC_API_KEY");
  if (!apiKey) return json({ error: "subtitles_not_configured" }, 503);

  const db = adminClient();
  const bearer = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!bearer) return json({ error: "unauthorized" }, 401);
  const { data: auth, error: authError } = await db.auth.getUser(bearer);
  if (authError || !auth.user) return json({ error: "unauthorized" }, 401);
  // Les sous-titres traduits font partie de Ziko Plus.
  const { data: plus } = await db.rpc("is_plus", { uid: auth.user.id });
  if (plus !== true) return json({ error: "plus_required" }, 403);

  const body = await req.json().catch(() => null) as RequestBody | null;
  if (!body) return json({ error: "invalid_json" }, 400);

  const phrase = typeof body.phrase === "string" ? body.phrase.trim() : "";
  if (!phrase || phrase.length > MAX_PHRASE) {
    return json({ error: "phrase_length" }, 400);
  }

  const lecteurNatif = typeof body.lecteur_natif === "string" ? body.lecteur_natif.trim() : "fr";
  if (!LANGS.has(lecteurNatif)) return json({ error: "lecteur_natif_invalid" }, 400);

  const languesAppel = typeof body.langues_appel === "string" && body.langues_appel.trim()
    ? body.langues_appel.trim().slice(0, 20)
    : "fr, id";
  const locuteur = typeof body.locuteur === "string" && body.locuteur.trim()
    ? body.locuteur.trim().slice(0, 80)
    : "Partenaire";
  const apprenant = typeof body.apprenant_de_cette_langue === "string" && body.apprenant_de_cette_langue.trim()
    ? body.apprenant_de_cette_langue.trim().slice(0, 120)
    : "Apprenant";
  const niveau = typeof body.niveau_apprenant === "string" && body.niveau_apprenant.trim()
    ? body.niveau_apprenant.trim().slice(0, 16)
    : "A2";

  const rawContext = Array.isArray(body.contexte) ? body.contexte.slice(-MAX_CONTEXT_ITEMS) : [];
  const contextLines = rawContext
    .map((item) => {
      const m = item as ContextLine;
      const auteur = typeof m?.auteur === "string" ? m.auteur.trim().slice(0, 60) : "Partenaire";
      const texte = typeof m?.texte === "string" ? m.texte.trim().slice(0, MAX_CONTEXT_TEXT) : "";
      return texte ? `- ${auteur}: ${texte}` : null;
    })
    .filter((line): line is string => line !== null);

  const { data: allowed, error: quotaError } = await db.rpc("use_ai_quota", {
    p_user: auth.user.id,
    p_chars: phrase.length,
  });
  if (quotaError) return json({ error: quotaError.message }, 500);
  if (allowed !== true) return json({ error: "subtitles_quota" }, 429);

  const userPrompt = [
    "<entree>",
    `langues_appel: ${languesAppel}`,
    `locuteur: ${locuteur}`,
    `lecteur_natif: ${lecteurNatif}`,
    `apprenant_de_cette_langue: ${apprenant}`,
    `niveau_apprenant: ${niveau}`,
    "contexte:",
    ...(contextLines.length > 0 ? contextLines : ["- (aucun)"]),
    `phrase: ${phrase}`,
    "</entree>",
  ].join("\n");

  try {
    const model = Deno.env.get("ANTHROPIC_SUBTITLE_MODEL") ?? SUBTITLE_MODEL;
    const raw = await askClaudeJson({
      apiKey,
      model,
      system: SYSTEM_PROMPT,
      user: userPrompt,
      schema: OUTPUT_SCHEMA,
      maxTokens: SUBTITLE_MAX_TOKENS,
    });
    const parsed = sanitizeSubtitleTranslation(raw, phrase);
    return json(parsed);
  } catch (e) {
    return json({ error: e instanceof Error ? e.message : "subtitles_failed" }, 502);
  }
});
