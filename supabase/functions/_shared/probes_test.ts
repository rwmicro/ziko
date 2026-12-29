// deno test supabase/functions/_shared
import assert from "node:assert/strict";
import { deeplQuota, latency } from "./probes.ts";

Deno.test("un refus prouve que le service est debout, un silence ou une erreur 5xx non", () => {
  assert.equal(latency(200, 40).state, "ok");
  assert.equal(latency(401, 40).state, "ok");
  assert.equal(latency(200, 2_500).state, "warn");
  assert.equal(latency(503, 40).state, "down");
  assert.deepEqual(latency(null, 8_000), { state: "down", value: "—", sub: "pas de réponse" });
});

Deno.test("le quota DeepL prévient à 80 % et tombe à 100 %", () => {
  assert.equal(deeplQuota({ character_count: 182_000, character_limit: 500_000 }).usage, 36);
  assert.equal(deeplQuota({ character_count: 400_000, character_limit: 500_000 }).state, "warn");
  assert.equal(deeplQuota({ character_count: 500_000, character_limit: 500_000 }).state, "down");
  assert.equal(deeplQuota(null).state, "down");
  assert.equal(deeplQuota({}).state, "down");
});
