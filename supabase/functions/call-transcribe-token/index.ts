// Transcription des appels (section 1) : qui est qui (langues, niveaux), le vocabulaire de l'appel et,
// si le téléphone ne sait pas transcrire seul, une clé Speechmatics temps réel de courte durée.
//
// Appelée par l'app avec le jeton de la personne connectée : { call_id, local?: boolean }
// → { url, jwt, me, partner, vocabulaire: string[] }
// local = true : la reconnaissance vocale du téléphone suffit (ML Kit, Apple Speech) ; url et jwt
// valent null, aucune clé n'est créée ni comptée.
//
// Il faut un appel en cours et Ziko Plus pour l'un des deux (use_call_transcription, migration
// 20261228000000). Refus : 403 call_unavailable ou plus_required, 429 transcription_quota.
//
// La clé Speechmatics longue (SPEECHMATICS_API_KEY) ne quitte jamais le serveur. Le téléphone
// ouvre lui-même le flux temps réel vers le point d'accès européen ; l'audio ne passe pas par nous.
// Secret requis : SPEECHMATICS_API_KEY (503 si absent, sauf en local).
// Facultatif : SPEECHMATICS_RT_URL (défaut wss://eu2.rt.speechmatics.com/v2, traitement en UE).
import { adminClient, json } from "../_shared/db.ts";
import { isUuid } from "../_shared/livekit.ts";
import { callVocabulary } from "../_shared/vocabulary.ts";

// La clé ne sert qu'à ouvrir le flux : l'app en redemande une à chaque connexion.
const KEY_TTL_SECONDS = 5 * 60;
const NOTEBOOK_WORDS = 50;

interface Person {
  first_name: string;
  native: string | null;
  learning: string | null;
  level: string | null;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  const db = adminClient();
  const bearer = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!bearer) return json({ error: "unauthorized" }, 401);
  const { data: auth, error: authError } = await db.auth.getUser(bearer);
  if (authError || !auth.user) return json({ error: "unauthorized" }, 401);
  const me = auth.user.id;

  const body = await req.json().catch(() => null) as { call_id?: unknown; local?: unknown } | null;
  const callId = body?.call_id;
  if (!isUuid(callId)) return json({ error: "call_id manquant" }, 400);
  const local = body?.local === true;
  const apiKey = Deno.env.get("SPEECHMATICS_API_KEY");
  if (!local && !apiKey) return json({ error: "transcription_not_configured" }, 503);

  // Même règle que livekit-token (un appel en cours dont on fait partie), plus Ziko Plus et la limite.
  const { data: verdict, error: verdictError } = await db.rpc("use_call_transcription", {
    p_call: callId,
    p_user: me,
    p_with_key: !local,
  });
  if (verdictError) return json({ error: verdictError.message }, 500);
  if (verdict !== "ok") return json({ error: verdict }, verdict === "transcription_quota" ? 429 : 403);

  const { data: call } = await db.from("calls").select("caller_id, callee_id").eq("id", callId).single();
  const partnerId = call?.caller_id === me ? call?.callee_id : call?.caller_id;
  if (!partnerId) return json({ error: "call_unavailable" }, 403);
  const ids = [me, partnerId];

  const [{ data: profiles }, { data: languages }, { data: notebook }] = await Promise.all([
    db.from("profiles").select("id, first_name, city, show_city, interests").in("id", ids),
    db.from("user_languages").select("user_id, language_code, is_native, level").in("user_id", ids),
    // Mon carnet seulement : celui de l'autre est privé, et chacun ne fait transcrire que sa voix.
    db.from("notebook_entries").select("term, created_at").eq("user_id", me)
      .order("created_at", { ascending: false }).limit(NOTEBOOK_WORDS),
  ]);

  const person = (id: string): Person => {
    const p = (profiles ?? []).find((r) => r.id === id);
    const langs = (languages ?? []).filter((l) => l.user_id === id);
    const learning = langs.find((l) => !l.is_native);
    return {
      first_name: p?.first_name ?? "",
      native: langs.find((l) => l.is_native)?.language_code ?? null,
      learning: learning?.language_code ?? null,
      level: learning?.level ?? null,
    };
  };

  const { data: started } = await db.from("path_progress")
    .select("path_steps(missions(expressions))").eq("user_id", me).eq("status", "started");
  const expressions = ((started ?? []) as { path_steps?: { missions?: { expressions?: unknown } } }[])
    .flatMap((row) => {
      const list = row.path_steps?.missions?.expressions;
      return Array.isArray(list) ? list.map((e) => (e as { match?: unknown })?.match) : [];
    });
  const people = {
    me: person(me),
    partner: person(partnerId),
    vocabulaire: callVocabulary({
      me,
      profiles: profiles ?? [],
      notebook: (notebook ?? []).map((n) => n.term),
      expressions,
    }),
  };
  if (local) return json({ url: null, jwt: null, ...people });

  // Clé temps réel temporaire (l'app ne voit jamais la clé longue).
  const res = await fetch(`https://mp.speechmatics.com/v1/jwts?type=rt`, {
    method: "POST",
    headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json" },
    body: JSON.stringify({ ttl: KEY_TTL_SECONDS }),
  });
  if (!res.ok) return json({ error: `speechmatics_${res.status}` }, 502);
  const { key_value: jwt } = await res.json() as { key_value?: string };
  if (!jwt) return json({ error: "speechmatics_empty" }, 502);

  return json({
    url: Deno.env.get("SPEECHMATICS_RT_URL") ?? "wss://eu2.rt.speechmatics.com/v2",
    jwt,
    ...people,
  });
});
