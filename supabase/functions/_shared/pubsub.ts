// Authentification des notifications Google Play (RTDN) poussées par Pub/Sub.
//
// Mode recommandé : abonnement push « avec authentification ». Pub/Sub envoie alors
// `Authorization: Bearer <jeton OIDC signé par Google>` ; on vérifie la signature (clés publiques
// de Google), l'émetteur, l'audience, l'expiration et le compte de service qui signe.
// Rien de secret ne passe dans l'URL, donc rien ne finit dans les journaux.
//
// Ancien mode (?secret=…) accepté tant que PLAY_RTDN_AUDIENCE n'est pas défini, avec une
// comparaison à temps constant. Dès que PLAY_RTDN_AUDIENCE est défini, seul le jeton OIDC passe.

const GOOGLE_CERTS = "https://www.googleapis.com/oauth2/v3/certs";
const ISSUERS = new Set(["https://accounts.google.com", "accounts.google.com"]);
const CLOCK_SKEW_S = 60;

export interface OidcExpectation {
  audience: string;
  serviceAccount: string;
}

interface Jwk extends JsonWebKey {
  kid?: string;
}

let cachedKeys: { at: number; keys: Jwk[] } | null = null;

async function googleKeys(fetcher: typeof fetch): Promise<Jwk[]> {
  if (cachedKeys && Date.now() - cachedKeys.at < 3600_000) return cachedKeys.keys;
  const res = await fetcher(GOOGLE_CERTS);
  if (!res.ok) throw new Error(`google certs ${res.status}`);
  const { keys } = await res.json() as { keys: Jwk[] };
  cachedKeys = { at: Date.now(), keys };
  return keys;
}

function b64urlBytes(s: string): Uint8Array<ArrayBuffer> {
  const b64 = s.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (s.length % 4)) % 4);
  return Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
}

function b64urlJson<T>(s: string): T {
  return JSON.parse(new TextDecoder().decode(b64urlBytes(s))) as T;
}

/**
 * Vérifie un jeton OIDC Google. Renvoie null si tout est bon, sinon la raison du refus.
 * `fetcher` et `now` ne servent qu'aux tests.
 */
export async function verifyGoogleOidc(
  authorization: string | null,
  expected: OidcExpectation,
  fetcher: typeof fetch = fetch,
  now: number = Date.now(),
): Promise<string | null> {
  const token = authorization?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!token) return "missing bearer token";
  const parts = token.split(".");
  if (parts.length !== 3) return "malformed token";
  let header: { alg?: string; kid?: string };
  let claims: { iss?: string; aud?: string; exp?: number; iat?: number; email?: string; email_verified?: boolean };
  try {
    header = b64urlJson(parts[0]);
    claims = b64urlJson(parts[1]);
  } catch {
    return "malformed token";
  }
  if (header.alg !== "RS256" || !header.kid) return "unexpected algorithm";
  const jwk = (await googleKeys(fetcher)).find((k) => k.kid === header.kid);
  if (!jwk) return "unknown signing key";
  const key = await crypto.subtle.importKey(
    "jwk",
    { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signed = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64urlBytes(parts[2]), signed);
  if (!valid) return "bad signature";
  const nowS = Math.floor(now / 1000);
  if (!claims.iss || !ISSUERS.has(claims.iss)) return "bad issuer";
  if (claims.aud !== expected.audience) return "bad audience";
  if (typeof claims.exp !== "number" || claims.exp + CLOCK_SKEW_S < nowS) return "expired";
  if (typeof claims.iat === "number" && claims.iat - CLOCK_SKEW_S > nowS) return "issued in the future";
  if (claims.email !== expected.serviceAccount || claims.email_verified !== true) return "unexpected signer";
  return null;
}

/** Comparaison à temps constant (même durée quel que soit le premier caractère différent). */
export function safeEqual(a: string, b: string): boolean {
  const x = new TextEncoder().encode(a);
  const y = new TextEncoder().encode(b);
  let diff = x.length ^ y.length;
  for (let i = 0; i < Math.max(x.length, y.length); i++) diff |= (x[i] ?? 0) ^ (y[i] ?? 0);
  return diff === 0;
}

/**
 * Décide si une requête RTDN est authentique, selon les secrets de la fonction :
 * PLAY_RTDN_AUDIENCE + PLAY_RTDN_SERVICE_ACCOUNT (jeton OIDC), sinon PLAY_RTDN_SECRET (ancien mode).
 * Renvoie null si la requête est acceptée, sinon la raison du refus.
 */
export async function authorizeRtdn(
  req: Request,
  env: { get(name: string): string | undefined } = Deno.env,
  fetcher: typeof fetch = fetch,
): Promise<string | null> {
  const audience = env.get("PLAY_RTDN_AUDIENCE");
  if (audience) {
    const serviceAccount = env.get("PLAY_RTDN_SERVICE_ACCOUNT");
    if (!serviceAccount) return "PLAY_RTDN_SERVICE_ACCOUNT missing";
    return await verifyGoogleOidc(req.headers.get("authorization"), { audience, serviceAccount }, fetcher);
  }
  const secret = env.get("PLAY_RTDN_SECRET");
  if (!secret) return "not configured";
  const given = new URL(req.url).searchParams.get("secret") ?? "";
  return safeEqual(given, secret) ? null : "bad secret";
}

/** Pour les tests : oublie les clés en cache. */
export function resetKeyCache() {
  cachedKeys = null;
}
