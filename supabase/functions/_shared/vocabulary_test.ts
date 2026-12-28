import assert from "node:assert/strict";
import { callVocabulary } from "./vocabulary.ts";

const me = { id: "a", first_name: "Martin", city: "Lyon", show_city: false, interests: ["cuisine"] };
const ayu = { id: "b", first_name: "Ayu", city: "Bandung", show_city: false, interests: ["batik", 3] };

Deno.test("vocabulaire : la ville cachée de l'autre ne sort pas, la mienne sert à ma transcription", () => {
  const words = callVocabulary({ me: "a", profiles: [me, ayu], notebook: [], expressions: [] });
  assert.deepEqual(words, ["Martin", "Lyon", "cuisine", "Ayu", "batik"]);
  const shown = callVocabulary({ me: "a", profiles: [{ ...ayu, show_city: true }], notebook: [], expressions: [] });
  assert.ok(shown.includes("Bandung"));
});

Deno.test("vocabulaire : sans doublon, mots trop courts ou trop longs écartés, 200 au plus", () => {
  const many = Array.from({ length: 300 }, (_, i) => `mot${i}`);
  const words = callVocabulary({
    me: "a",
    profiles: [],
    notebook: ["  warung ", "warung", "x", "y".repeat(61), null, ...many],
    expressions: ["pelan-pelan"],
  });
  assert.equal(words[0], "warung");
  assert.equal(words.length, 200);
  assert.equal(new Set(words).size, 200);
});
