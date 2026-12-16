// Salons (voir supabase/migrations/20261212000000_salons.sql). Appelée par l'app, avec le jeton
// de la personne connectée.
//
// { salon_id }                 → un jeton pour entrer dans la salle LiveKit du salon : micro pour
//                                 l'animateur et les personnes sur scène, écoute seule pour les autres.
// { salon_id, sync: user_id }  → applique chez LiveKit le rôle enregistré en base pour user_id :
//                                 micro donné ou repris, personne retirée, salle fermée. Seuls
//                                 l'animateur, ou la personne elle-même, peuvent le demander.
import { adminClient, json } from "../_shared/db.ts";
import { isUuid, livekitConfigured, livekitToken, roomService } from "../_shared/livekit.ts";

/** Nom de l'agent des sous-titres (livekit/salon-captions), envoyé dans la salle à sa création. */
const CAPTIONS_AGENT = "salon-captions";

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  if (!livekitConfigured()) return json({ error: "LiveKit n'est pas configuré" }, 503);
  const db = adminClient();

  const bearer = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!bearer) return json({ error: "unauthorized" }, 401);
  const { data: auth, error: authError } = await db.auth.getUser(bearer);
  if (authError || !auth.user) return json({ error: "unauthorized" }, 401);

  const body = await req.json().catch(() => null) as { salon_id?: unknown; sync?: unknown } | null;
  const salonId = body?.salon_id;
  if (!isUuid(salonId)) return json({ error: "salon_id manquant" }, 400);

  if (body?.sync !== undefined) {
    if (!isUuid(body.sync)) return json({ error: "sync invalide" }, 400);
    return await sync(db, salonId, auth.user.id, body.sync);
  }

  const { data: rows, error } = await db.rpc("salon_room_for", { p_salon: salonId, p_user: auth.user.id });
  if (error) return json({ error: error.message }, 500);
  const room = Array.isArray(rows) ? rows[0] : null;
  // Salon fini, pas encore rejoint (join_salon), retiré, ou bloqué : même réponse, sans détail.
  if (!room) return json({ error: "salon_unavailable" }, 403);

  const token = await livekitToken({
    apiKey: Deno.env.get("LIVEKIT_API_KEY")!,
    apiSecret: Deno.env.get("LIVEKIT_API_SECRET")!,
    identity: auth.user.id,
    room: room.room,
    canPublish: room.can_publish === true,
    canPublishData: true,
    roomConfig: {
      maxParticipants: 210,
      emptyTimeout: 120,
      departureTimeout: 30,
      agents: room.captions
        ? [{ agentName: CAPTIONS_AGENT, metadata: JSON.stringify({ language: room.language }) }]
        : undefined,
    },
  });
  return json({ url: Deno.env.get("LIVEKIT_URL"), token, room: room.room, can_publish: room.can_publish === true });
});

// deno-lint-ignore no-explicit-any
async function sync(db: any, salonId: string, actor: string, target: string): Promise<Response> {
  const { data: rows, error } = await db.rpc("salon_member_state", { p_salon: salonId, p_actor: actor, p_user: target });
  if (error) return json({ error: error.message }, 500);
  const state = Array.isArray(rows) ? rows[0] : null;
  if (!state) return json({ error: "salon_not_host" }, 403);
  try {
    if (state.ended) {
      await roomService("DeleteRoom", state.room, {});
    } else if (state.removed) {
      await roomService("RemoveParticipant", state.room, { identity: target });
    } else {
      await roomService("UpdateParticipant", state.room, {
        identity: target,
        permission: {
          canSubscribe: true,
          canPublish: state.can_publish === true,
          canPublishData: true,
          canPublishSources: ["MICROPHONE"],
        },
      });
    }
  } catch (e) {
    return json({ error: e instanceof Error ? e.message : "LiveKit" }, 502);
  }
  return json({ ok: true });
}
