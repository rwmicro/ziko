// Traduction par le serveur, quand le téléphone ne sait pas traduire lui-même (langue absente,
// iOS trop ancien, web). Appelée par l'app, avec le jeton de la personne connectée.
//
// { text, to, from? } → { text, from }  (from absent : langue reconnue par le service)
//
// Le service : DeepL si DEEPL_API_KEY est rangée dans les secrets (une clé gratuite finit par
// « :fx »), sinon Google Cloud Translation si GOOGLE_TRANSLATE_API_KEY l'est. Sans clé : 503.
// Les caractères envoyés sont décomptés par personne et par jour (use_translation_quota) ; rien
// n'est gardé du texte.
import { adminClient, json } from "../_shared/db.ts";

const MAX_CHARS = 2000;
const LANG = /^[a-z]{2,3}$/;

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  const deepl = Deno.env.get("DEEPL_API_KEY");
  const google = Deno.env.get("GOOGLE_TRANSLATE_API_KEY");
  if (!deepl && !google) return json({ error: "translation_not_configured" }, 503);
  const db = adminClient();

  const bearer = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!bearer) return json({ error: "unauthorized" }, 401);
  const { data: auth, error: authError } = await db.auth.getUser(bearer);
  if (authError || !auth.user) return json({ error: "unauthorized" }, 401);

  const body = await req.json().catch(() => null) as { text?: unknown; to?: unknown; from?: unknown } | null;
  const text = typeof body?.text === "string" ? body.text.trim() : "";
  const to = body?.to;
  const from = body?.from ?? null;
  if (!text || text.length > MAX_CHARS) return json({ error: "text_length" }, 400);
  if (typeof to !== "string" || !LANG.test(to)) return json({ error: "to_invalid" }, 400);
  if (from !== null && (typeof from !== "string" || !LANG.test(from))) return json({ error: "from_invalid" }, 400);
  if (from === to) return json({ text, from });

  const { data: allowed, error } = await db.rpc("use_translation_quota", { p_user: auth.user.id, p_chars: text.length });
  if (error) return json({ error: error.message }, 500);
  if (allowed !== true) return json({ error: "translation_quota" }, 429);

  try {
    const out = deepl ? await viaDeepl(deepl, text, from, to) : await viaGoogle(google!, text, from, to);
    return json(out);
  } catch (e) {
    return json({ error: e instanceof Error ? e.message : "translation_failed" }, 502);
  }
});

/** DeepL veut des codes en majuscules ; l'anglais et le portugais cibles ont une variante. */
function deeplTarget(lang: string): string {
  if (lang === "en") return "EN-GB";
  if (lang === "pt") return "PT-PT";
  return lang.toUpperCase();
}

async function viaDeepl(key: string, text: string, from: string | null, to: string) {
  const host = key.endsWith(":fx") ? "https://api-free.deepl.com" : "https://api.deepl.com";
  const res = await fetch(`${host}/v2/translate`, {
    method: "POST",
    headers: { "Authorization": `DeepL-Auth-Key ${key}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      text: [text],
      target_lang: deeplTarget(to),
      ...(from ? { source_lang: from.toUpperCase() } : {}),
    }),
  });
  if (!res.ok) throw new Error(`deepl_${res.status}`);
  const data = await res.json() as { translations?: { text: string; detected_source_language?: string }[] };
  const t = data.translations?.[0];
  if (!t) throw new Error("deepl_empty");
  return { text: t.text, from: (t.detected_source_language ?? from ?? "").toLowerCase() };
}

async function viaGoogle(key: string, text: string, from: string | null, to: string) {
  const res = await fetch(`https://translation.googleapis.com/language/translate/v2?key=${encodeURIComponent(key)}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ q: text, target: to, format: "text", ...(from ? { source: from } : {}) }),
  });
  if (!res.ok) throw new Error(`google_${res.status}`);
  const data = await res.json() as {
    data?: { translations?: { translatedText: string; detectedSourceLanguage?: string }[] };
  };
  const t = data.data?.translations?.[0];
  if (!t) throw new Error("google_empty");
  return { text: t.translatedText, from: (t.detectedSourceLanguage ?? from ?? "").toLowerCase() };
}
