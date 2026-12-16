import { assertEquals } from "jsr:@std/assert@1";
import { sanitizePrompterResult, sanitizeSubtitleTranslation } from "./call_assist.ts";

Deno.test("sanitizeSubtitleTranslation keeps at most 2 words present in phrase", () => {
  const res = sanitizeSubtitleTranslation({
    traduction: "Oh ! À Jogja, tu dois goûter le gudeg.",
    mots: [
      { forme: "gudeg", base: "gudeg", sens: "ragoût de jacquier" },
      { forme: "absent", base: "absent", sens: "mot halluciné" },
      { forme: "coba", base: "coba", sens: "essayer, goûter" },
      { forme: "harus", base: "harus", sens: "devoir" },
    ],
  }, "Wah! Di Jogja kamu harus coba gudeg.");

  assertEquals(res.traduction, "Oh ! À Jogja, tu dois goûter le gudeg.");
  assertEquals(res.mots, [
    { forme: "gudeg", base: "gudeg", sens: "ragoût de jacquier" },
    { forme: "coba", base: "coba", sens: "essayer, goûter" },
  ]);
});

Deno.test("sanitizePrompterResult caps propositions at 2", () => {
  const res = sanitizePrompterResult({
    intention: "Tu veux dire « j'aimerais goûter » ?",
    propositions: [
      { texte: "Aku mau coba!", sens: "J'ai envie de goûter !", etiquette: null },
      { texte: "Pengen nyobain!", sens: "Trop envie de goûter !", etiquette: "plus familier" },
      { texte: "Troisième ignorée", sens: "Inutile", etiquette: null },
    ],
  });

  assertEquals(res.intention, "Tu veux dire « j'aimerais goûter » ?");
  assertEquals(res.propositions.length, 2);
});
