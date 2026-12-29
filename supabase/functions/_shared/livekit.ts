// Jetons d'accès LiveKit (JWT signé en HS256 avec la clé d'API du projet LiveKit).
// Secrets de la fonction : LIVEKIT_URL (wss://…), LIVEKIT_API_KEY, LIVEKIT_API_SECRET.
//
// Un jeton ne donne droit qu'à une salle et qu'au micro, plus la caméra pour un appel si l'interrupteur
// « video » est ouvert (jamais dans un salon). Pas de partage d'écran.
// Il expire au bout de 10 minutes (il ne sert qu'à entrer : on reste tant que la salle est ouverte).
// Appel : deux personnes, le micro et des messages de données (sous-titres, minuteur). Salon :
// jusqu'à 200 personnes, le micro pour celles sur scène seulement, des messages de données
// (applaudissements) et l'agent des sous-titres.

import { base64url } from "./fcm.ts";

export function livekitConfigured(): boolean {
  return Boolean(Deno.env.get("LIVEKIT_URL") && Deno.env.get("LIVEKIT_API_KEY") && Deno.env.get("LIVEKIT_API_SECRET"));
}

export interface TokenRequest {
  apiKey: string;
  apiSecret: string;
  /** L'identifiant Supabase de la personne : ni nom, ni e-mail ne partent chez LiveKit. */
  identity: string;
  room: string;
  now?: Date;
  ttlSeconds?: number;
  /** Par défaut true (appel). Une personne en écoute dans un salon : false. */
  canPublish?: boolean;
  /** Messages de données (sous-titres d'un appel, applaudissements d'un salon). Par défaut false. */
  canPublishData?: boolean;
  /** La caméra en plus du micro : seulement pour un appel, si la vidéo est ouverte. Par défaut false. */
  camera?: boolean;
  /** Réglages de la salle à sa création. Par défaut : celle d'un appel. */
  roomConfig?: RoomConfig;
}

export interface RoomConfig {
  maxParticipants: number;
  emptyTimeout: number;
  departureTimeout: number;
  /** Agents LiveKit envoyés dans la salle à sa création (sous-titres d'un salon). */
  agents?: { agentName: string; metadata?: string }[];
}

/** Une salle d'appel : deux personnes au plus, fermée vite une fois vide. */
export const callRoom: RoomConfig = { maxParticipants: 2, emptyTimeout: 60, departureTimeout: 20 };

/** Les droits d'un participant, tels que LiveKit les lit dans le jeton (champ « video »). */
export function claims(req: TokenRequest): Record<string, unknown> {
  const now = Math.floor((req.now ?? new Date()).getTime() / 1000);
  return {
    iss: req.apiKey,
    sub: req.identity,
    nbf: now - 10,
    exp: now + (req.ttlSeconds ?? 600),
    jti: crypto.randomUUID(),
    video: {
      room: req.room,
      roomJoin: true,
      canPublish: req.canPublish ?? true,
      canSubscribe: true,
      canPublishData: req.canPublishData ?? false,
      canPublishSources: req.camera ? ["microphone", "camera"] : ["microphone"],
      canUpdateOwnMetadata: false,
    },
    // La salle se crée à la première entrée, avec ces réglages.
    roomConfig: { name: req.room, ...(req.roomConfig ?? callRoom) },
  };
}

/** Un jeton d'administration d'une salle, pour l'API serveur de LiveKit (droits, retrait). */
export function adminClaims(apiKey: string, room: string, now = new Date()): Record<string, unknown> {
  const t = Math.floor(now.getTime() / 1000);
  return { iss: apiKey, nbf: t - 10, exp: t + 60, jti: crypto.randomUUID(), video: { room, roomAdmin: true } };
}

async function sign(payload: Record<string, unknown>, apiSecret: string): Promise<string> {
  const unsigned = `${base64url(JSON.stringify({ alg: "HS256", typ: "JWT" }))}.${base64url(JSON.stringify(payload))}`;
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(apiSecret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(unsigned)));
  return `${unsigned}.${base64url(signature)}`;
}

/** L'adresse HTTP de l'API serveur, à partir de LIVEKIT_URL (wss://… → https://…). */
export function apiBase(url: string): string {
  return url.replace(/^ws(s?):\/\//, "http$1://").replace(/\/+$/, "");
}

/** Appelle l'API serveur de LiveKit (RoomService, en JSON). Lève une erreur si LiveKit refuse. */
export async function roomService(
  method: "UpdateParticipant" | "RemoveParticipant" | "DeleteRoom",
  room: string,
  body: Record<string, unknown>,
): Promise<void> {
  const apiKey = Deno.env.get("LIVEKIT_API_KEY")!;
  const token = await sign(adminClaims(apiKey, room), Deno.env.get("LIVEKIT_API_SECRET")!);
  const res = await fetch(`${apiBase(Deno.env.get("LIVEKIT_URL")!)}/twirp/livekit.RoomService/${method}`, {
    method: "POST",
    headers: { "Authorization": `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ room, ...body }),
  });
  // 404 : la personne (ou la salle) n'y est déjà plus, c'est ce qu'on voulait.
  if (!res.ok && res.status !== 404) throw new Error(`LiveKit ${method} ${res.status}: ${await res.text()}`);
  await res.body?.cancel();
}

export function livekitToken(req: TokenRequest): Promise<string> {
  return sign(claims(req), req.apiSecret);
}

/** Le jeton d'un appel : les sous-titres et le minuteur passent d'un téléphone à l'autre par la salle. */
export function callToken(req: Omit<TokenRequest, "canPublish" | "canPublishData" | "roomConfig">): Promise<string> {
  return livekitToken({ ...req, canPublishData: true });
}

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: unknown): value is string {
  return typeof value === "string" && uuid.test(value);
}
