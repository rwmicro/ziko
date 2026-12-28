// deno test supabase/functions/_shared
import assert from "node:assert/strict";
import { type AppleSignInKey, revokeApple } from "./apple_signin.ts";

async function testKey(): Promise<AppleSignInKey> {
  const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]);
  const der = new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey));
  const pem = `-----BEGIN PRIVATE KEY-----\n${btoa(String.fromCharCode(...der))}\n-----END PRIVATE KEY-----`;
  return { pem, keyId: "KEY123", teamId: "TEAM123", clientId: "app.ziko" };
}

Deno.test("Apple : le code est échangé, puis le jeton révoqué", async () => {
  const calls: { url: string; body: URLSearchParams }[] = [];
  const post = ((url: string, init: RequestInit) => {
    calls.push({ url, body: init.body as URLSearchParams });
    return Promise.resolve(new Response(JSON.stringify({ refresh_token: "r1" }), { status: 200 }));
  }) as unknown as typeof fetch;
  await revokeApple("code1", await testKey(), post);

  assert.deepEqual(calls.map((c) => c.url), [
    "https://appleid.apple.com/auth/token",
    "https://appleid.apple.com/auth/revoke",
  ]);
  assert.equal(calls[0].body.get("code"), "code1");
  assert.equal(calls[1].body.get("token"), "r1");
  const part = calls[0].body.get("client_secret")!.split(".")[1].replaceAll("-", "+").replaceAll("_", "/");
  const claims = JSON.parse(atob(part));
  assert.equal(claims.iss, "TEAM123");
  assert.equal(claims.sub, "app.ziko");
  assert.equal(claims.aud, "https://appleid.apple.com");
});

Deno.test("Apple : un code refusé lève une erreur, rien n'est révoqué", async () => {
  let count = 0;
  const post = (() => {
    count++;
    return Promise.resolve(new Response("{}", { status: 400 }));
  }) as unknown as typeof fetch;
  await assert.rejects(revokeApple("périmé", await testKey(), post), /auth\/token HTTP 400/);
  assert.equal(count, 1);
});
