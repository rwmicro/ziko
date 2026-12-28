// « Se connecter avec Apple » : révoque l'autorisation donnée à Ziko quand la personne supprime son compte
// (règle 5.1.1(v) de l'App Store). L'app rouvre la fenêtre d'Apple et envoie le code reçu : aucun jeton
// Apple n'est gardé dans la base. Secrets : APPLE_SIGNIN_KEY (.p8), APPLE_SIGNIN_KEY_ID, APNS_TEAM_ID.
import { bundleId } from "./apns.ts";
import { base64url, pemToDer } from "./fcm.ts";

const APPLE = "https://appleid.apple.com";

export type AppleSignInKey = { pem: string; keyId: string; teamId: string; clientId: string };

/** La clé rangée dans les secrets, ou null s'il en manque une partie. */
export function appleSignInKey(): AppleSignInKey | null {
  const pem = Deno.env.get("APPLE_SIGNIN_KEY");
  const keyId = Deno.env.get("APPLE_SIGNIN_KEY_ID");
  const teamId = Deno.env.get("APNS_TEAM_ID");
  return pem && keyId && teamId ? { pem, keyId, teamId, clientId: bundleId() } : null;
}

async function clientSecret(apple: AppleSignInKey): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(apple.pem),
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );
  const header = base64url(JSON.stringify({ alg: "ES256", kid: apple.keyId }));
  const claims = base64url(JSON.stringify({
    iss: apple.teamId,
    iat: now,
    exp: now + 5 * 60,
    aud: APPLE,
    sub: apple.clientId,
  }));
  const unsigned = `${header}.${claims}`;
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    key,
    new TextEncoder().encode(unsigned),
  );
  return `${unsigned}.${base64url(new Uint8Array(signature))}`;
}

/** Échange le code contre un jeton, puis le révoque. Lève une erreur si Apple refuse. */
export async function revokeApple(code: string, apple: AppleSignInKey, post: typeof fetch = fetch): Promise<void> {
  const client = { client_id: apple.clientId, client_secret: await clientSecret(apple) };
  const send = (path: string, fields: Record<string, string>) =>
    post(`${APPLE}${path}`, {
      method: "POST",
      body: new URLSearchParams({ ...client, ...fields }),
      signal: AbortSignal.timeout(10_000),
    });

  const exchanged = await send("/auth/token", { code, grant_type: "authorization_code" });
  if (!exchanged.ok) throw new Error(`Apple /auth/token HTTP ${exchanged.status}`);
  const { refresh_token } = await exchanged.json() as { refresh_token?: string };
  if (!refresh_token) throw new Error("Apple /auth/token : pas de refresh_token");

  const revoked = await send("/auth/revoke", { token: refresh_token, token_type_hint: "refresh_token" });
  if (!revoked.ok) throw new Error(`Apple /auth/revoke HTTP ${revoked.status}`);
}
