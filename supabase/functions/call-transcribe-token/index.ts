// Transcription des appels (section 1) : une clé Speechmatics temps réel de courte durée,
// le vocabulaire personnalisé de l'appel, et qui est qui (langues, niveaux) pour les sous-titres.
//
// Appelée par l'app avec le jeton de la personne connectée : { call_id }
// → { url, jwt, me, partner, vocabulaire: string[] }
//
// La clé Speechmatics longue (SPEECHMATICS_API_KEY) ne quitte jamais le serveur. Le téléphone
// ouvre lui-même le flux temps réel vers le point d'accès européen ; l'audio ne passe pas par nous.
// Secret requis : SPEECHMATICS_API_KEY (503 si absent).
// Facultatif : SPEECHMATICS_RT_URL (défaut wss://eu2.rt.speechmatics.com/v2, traitement en UE).
import { adminClient, json } from "../_shared/db.ts";
import { isUuid } from "../_shared/livekit.ts";

const KEY_TTL_SECONDS = 4 * 60 * 60;
const MAX_VOCAB = 200;
const NOTEBOOK_WORDS = 50;

interface Person {
  first_name: string;
  native: string | null;
  learning: string | null;
  level: string | null;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  const apiKey = Deno.env.get("SPEECHMATICS_API_KEY");
  if (!apiKey) return json({ error: "transcription_not_configured" }, 503);

  const db = adminClient();
  const bearer = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!bearer) return json({ error: "unauthorized" }, 401);
  const { data: auth, error: authError } = await db.auth.getUser(bearer);
  if (authError || !auth.user) return json({ error: "unauthorized" }, 401);
  const me = auth.user.id;

  const body = await req.json().catch(() => null) as { call_id?: unknown } | null;
  const callId = body?.call_id;
  if (!isUuid(callId)) return json({ error: "call_id manquant" }, 400);

  // Même règle que livekit-token : seulement un appel en cours dont on fait partie.
  const { data: room, error: roomError } = await db.rpc("call_room_for", { p_call: callId, p_user: me });
  if (roomError) return json({ error: roomError.message }, 500);
  if (typeof room !== "string") return json({ error: "call_unavailable" }, 403);

  const { data: call } = await db.from("calls").select("caller_id, callee_id").eq("id", callId).single();
  const partnerId = call?.caller_id === me ? call?.callee_id : call?.caller_id;
  if (!partnerId) return json({ error: "call_unavailable" }, 403);
  const ids = [me, partnerId];

  const [{ data: profiles }, { data: languages }, { data: notebook }] = await Promise.all([
    db.from("profiles").select("id, first_name, city, interests").in("id", ids),
    db.from("user_languages").select("user_id, language_code, is_native, level").in("user_id", ids),
    db.from("notebook_entries").select("user_id, term, created_at").in("user_id", ids)
      .order("created_at", { ascending: false }).limit(NOTEBOOK_WORDS * 2),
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

  // Vocabulaire : prénoms, villes, centres d'intérêt, 50 derniers mots de chaque carnet,
  // et les expressions des missions du parcours en cours.
  const vocab = new Set<string>();
  const add = (w: unknown) => {
    if (typeof w !== "string") return;
    const t = w.trim();
    if (t.length >= 2 && t.length <= 60) vocab.add(t);
  };
  for (const p of profiles ?? []) {
    add(p.first_name);
    add(p.city);
    for (const i of (p.interests ?? []) as string[]) add(i);
  }
  for (const id of ids) {
    (notebook ?? []).filter((n) => n.user_id === id).slice(0, NOTEBOOK_WORDS).forEach((n) => add(n.term));
  }
  const { data: started } = await db.from("path_progress")
    .select("path_steps(missions(expressions))").in("user_id", ids).eq("status", "started");
  for (const row of (started ?? []) as { path_steps?: { missions?: { expressions?: unknown } } }[]) {
    const expressions = row.path_steps?.missions?.expressions;
    if (Array.isArray(expressions)) {
      for (const e of expressions) add((e as { match?: unknown })?.match);
    }
  }

  // Clé temps réel temporaire (l'app ne voit jamais la clé longue).
  const res = await fetch(`https://mp.speechmatics.com/v1/api_keys?type=rt`, {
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
    me: person(me),
    partner: person(partnerId),
    vocabulaire: [...vocab].slice(0, MAX_VOCAB),
  });
});
