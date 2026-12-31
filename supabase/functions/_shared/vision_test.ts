import assert from "node:assert/strict";
import { photoQuota } from "./probes.ts";
import { scanPhoto, verdict } from "./vision.ts";

const seen = (adult: string, violence = "VERY_UNLIKELY", racy = "VERY_UNLIKELY") => ({
  responses: [{ safeSearchAnnotation: { adult, violence, racy } }],
});

Deno.test("la nudité probable et la violence très probable sont refusées, le reste passe", () => {
  assert.equal(verdict(seen("VERY_LIKELY")), "refused");
  assert.equal(verdict(seen("LIKELY")), "refused");
  assert.equal(verdict(seen("POSSIBLE")), "clean");
  assert.equal(verdict(seen("UNLIKELY", "VERY_LIKELY")), "refused");
  assert.equal(verdict(seen("UNLIKELY", "LIKELY")), "clean");
  assert.equal(verdict(seen("UNLIKELY", "UNLIKELY", "VERY_LIKELY")), "clean"); // maillot de bain
});

Deno.test("sans avis clair de Google, il n'y a pas de verdict", () => {
  assert.equal(verdict({}), null);
  assert.equal(verdict({ responses: [] }), null);
  assert.equal(verdict({ responses: [{ error: { message: "Bad image data." } }] }), null);
  assert.equal(verdict(seen("UNKNOWN")), null);
});

Deno.test("la photo part vers le point d'accès européen, la clé dans l'en-tête et jamais dans l'adresse", async () => {
  const real = globalThis.fetch;
  const calls: { url: string; init: RequestInit }[] = [];
  const answers = [Response.json(seen("VERY_LIKELY")), new Response("non", { status: 403 })];
  globalThis.fetch = (url, init) => {
    calls.push({ url: String(url), init: init! });
    const answer = answers.shift();
    return answer ? Promise.resolve(answer) : Promise.reject(new TypeError("réseau"));
  };
  try {
    assert.equal(await scanPhoto(Uint8Array.of(1, 2, 3), "cle"), "refused");
    assert.equal(await scanPhoto(Uint8Array.of(1), "cle"), null); // clé refusée
    assert.equal(await scanPhoto(Uint8Array.of(1), "cle"), null); // service muet
  } finally {
    globalThis.fetch = real;
  }
  assert.equal(calls[0].url, "https://eu-vision.googleapis.com/v1/images:annotate");
  assert.equal(new Headers(calls[0].init.headers).get("X-Goog-Api-Key"), "cle");
  assert.deepEqual(JSON.parse(calls[0].init.body as string), {
    requests: [{ image: { content: "AQID" }, features: [{ type: "SAFE_SEARCH_DETECTION" }] }],
  });
});

Deno.test("la sonde prévient à 80 %, au plafond et quand la dernière analyse a échoué", () => {
  assert.equal(photoQuota({ used: 100, cap: 1000, refused: 2, failing: false }).state, "ok");
  assert.equal(photoQuota({ used: 800, cap: 1000, refused: 2, failing: false }).state, "warn");
  assert.equal(photoQuota({ used: 1000, cap: 1000, refused: 2, failing: false }).state, "down");
  assert.equal(photoQuota({ used: 100, cap: 1000, refused: 0, failing: true }).state, "down");
  assert.equal(photoQuota({ used: 0, cap: 0, refused: 0, failing: false }).state, "down");
  assert.equal(photoQuota(null).state, "down");
});
