// deno test supabase/functions/_shared
import assert from "node:assert/strict";
import { authorizeRtdn, resetKeyCache, safeEqual, verifyGoogleOidc } from "./pubsub.ts";

const AUD = "https://exemple.supabase.co/functions/v1/plus/google";
const SA = "rtdn-push@ziko.iam.gserviceaccount.com";

const pair = await crypto.subtle.generateKey(
  { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
  true,
  ["sign", "verify"],
) as CryptoKeyPair;
const jwk = { ...(await crypto.subtle.exportKey("jwk", pair.publicKey)), kid: "k1" };
const certs = (() => Promise.resolve(new Response(JSON.stringify({ keys: [jwk] })))) as typeof fetch;

const b64url = (b: Uint8Array) => btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const enc = (o: unknown) => b64url(new TextEncoder().encode(JSON.stringify(o)));

async function token(claims: Record<string, unknown>, kid = "k1", key = pair.privateKey) {
  const head = `${enc({ alg: "RS256", kid, typ: "JWT" })}.${enc(claims)}`;
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(head)));
  return `Bearer ${head}.${b64url(sig)}`;
}

const now = Date.UTC(2026, 11, 4, 12);
const good = {
  iss: "https://accounts.google.com",
  aud: AUD,
  email: SA,
  email_verified: true,
  iat: now / 1000 - 10,
  exp: now / 1000 + 3600,
};
const expect = { audience: AUD, serviceAccount: SA };

Deno.test("OIDC : un jeton Google valide passe", async () => {
  resetKeyCache();
  assert.equal(await verifyGoogleOidc(await token(good), expect, certs, now), null);
});

Deno.test("OIDC : audience, signataire, expiration et signature sont vérifiés", async () => {
  resetKeyCache();
  assert.equal(await verifyGoogleOidc(await token({ ...good, aud: "autre" }), expect, certs, now), "bad audience");
  assert.equal(await verifyGoogleOidc(await token({ ...good, email: "x@y.z" }), expect, certs, now), "unexpected signer");
  assert.equal(await verifyGoogleOidc(await token({ ...good, email_verified: false }), expect, certs, now), "unexpected signer");
  assert.equal(await verifyGoogleOidc(await token({ ...good, exp: now / 1000 - 600 }), expect, certs, now), "expired");
  assert.equal(await verifyGoogleOidc(await token({ ...good, iss: "https://evil" }), expect, certs, now), "bad issuer");
  assert.equal(await verifyGoogleOidc(await token(good, "k2"), expect, certs, now), "unknown signing key");
  const other = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign"],
  ) as CryptoKeyPair;
  assert.equal(await verifyGoogleOidc(await token(good, "k1", other.privateKey), expect, certs, now), "bad signature");
  assert.equal(await verifyGoogleOidc(null, expect, certs, now), "missing bearer token");
  assert.equal(await verifyGoogleOidc("Bearer a.b", expect, certs, now), "malformed token");
});

Deno.test("RTDN : sans audience, ancien secret dans l'URL ; avec audience, jeton obligatoire", async () => {
  const env = (vars: Record<string, string>) => ({ get: (k: string) => vars[k] });
  const url = `${AUD}?secret=s3cret`;
  assert.equal(await authorizeRtdn(new Request(url, { method: "POST" }), env({ PLAY_RTDN_SECRET: "s3cret" })), null);
  assert.equal(await authorizeRtdn(new Request(`${AUD}?secret=nope`), env({ PLAY_RTDN_SECRET: "s3cret" })), "bad secret");
  assert.equal(await authorizeRtdn(new Request(AUD), env({})), "not configured");
  // Audience définie : le secret de l'URL ne suffit plus.
  assert.equal(
    await authorizeRtdn(new Request(url), env({ PLAY_RTDN_SECRET: "s3cret", PLAY_RTDN_AUDIENCE: AUD, PLAY_RTDN_SERVICE_ACCOUNT: SA }), certs),
    "missing bearer token",
  );
});

Deno.test("comparaison à temps constant", () => {
  assert.equal(safeEqual("abc", "abc"), true);
  assert.equal(safeEqual("abc", "abd"), false);
  assert.equal(safeEqual("abc", "abcd"), false);
  assert.equal(safeEqual("", ""), true);
});
