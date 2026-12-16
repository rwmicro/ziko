// deno test supabase/functions/_shared
import assert from "node:assert/strict";
import { correctionsBalanced, imbalance, lastWeek, timeBalanced } from "./balance.ts";
import { sanitizeNudge, sanitizeTopics } from "./topics.ts";
import { nearbyHoliday } from "./holidays.ts";

const learning = new Map<string, string | null>([["martin", "id"], ["ayu", "fr"]]);
const duo = (a_given: number, b_given: number, minutes: Record<string, number>) => ({
  conversation_id: "c",
  user_a: "martin",
  user_b: "ayu",
  a_given,
  b_given,
  minutes,
});

Deno.test("corrections : 30 % d'écart au plus", () => {
  assert.equal(correctionsBalanced(10, 7), true);
  assert.equal(correctionsBalanced(10, 6), false);
  assert.equal(correctionsBalanced(0, 0), true);
});

Deno.test("temps : chaque langue a au moins 40 %", () => {
  assert.equal(timeBalanced({ fr: 20, id: 30 }, ["fr", "id"]), true);
  assert.equal(timeBalanced({ fr: 12, id: 38 }, ["fr", "id"]), false);
  assert.equal(timeBalanced({}, ["fr", "id"]), true);
});

Deno.test("le mot va à celui qui reçoit plus qu'il ne donne", () => {
  const gap = imbalance(duo(4, 14, { id: 38, fr: 12 }), learning);
  assert.deepEqual(gap, { recipient: "martin", partner: "ayu", given: 4, received: 14 });
});

Deno.test("corrections égales mais temps penché : celui dont la langue a eu le plus de temps", () => {
  const gap = imbalance(duo(5, 5, { id: 38, fr: 12 }), learning);
  assert.equal(gap?.recipient, "martin");
});

Deno.test("trop peu pour conclure, ou équilibré : pas de mot", () => {
  assert.equal(imbalance(duo(0, 3, { id: 10 }), learning), null);
  assert.equal(imbalance(duo(8, 9, { id: 25, fr: 22 }), learning), null);
});

Deno.test("la semaine écoulée va du lundi au lundi", () => {
  const { since, until } = lastWeek(new Date("2026-12-14T08:00:00Z")); // lundi
  assert.equal(since.toISOString().slice(0, 10), "2026-12-07");
  assert.equal(until.toISOString().slice(0, 10), "2026-12-14");
});

Deno.test("sujets : 3 au plus, sans doublon ni déjà proposé", () => {
  const out = sanitizeTopics({
    sujets: [
      { etiquette: "Ton plat préféré", question: "?" },
      { etiquette: "Noël à Lyon", question: "Di Jakarta ada Natal juga?" },
      { etiquette: "noël à lyon", question: "x" },
      { etiquette: "Un film", question: "Film apa?" },
      { etiquette: "", question: "vide" },
      { etiquette: "Rando", question: "Ada gunung?" },
    ],
  }, ["Ton plat préféré"]);
  assert.deepEqual(out.map((t) => t.etiquette), ["Noël à Lyon", "Un film", "Rando"]);
});

Deno.test("petit mot : incomplet = pas envoyé, action inconnue = null", () => {
  assert.equal(sanitizeNudge({ envoyer: true, titre: "", texte: "x", action: null }).envoyer, false);
  const n = sanitizeNudge({ envoyer: true, titre: "Ayu t'a aidé", texte: "Bravo.", action: "autre" });
  assert.equal(n.envoyer, true);
  assert.equal(n.action, null);
});

Deno.test("fête proche", () => {
  assert.equal(nearbyHoliday(new Date("2026-12-16T10:00:00Z")), "Noël (France), 25 déc.");
  assert.equal(nearbyHoliday(new Date("2026-06-10T10:00:00Z")), null);
});
