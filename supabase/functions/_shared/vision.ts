// Filtre de nudité et de violence (Google Cloud Vision, SafeSearch). Le point d'accès européen traite l'image dans
// l'Union européenne ; une demande simple est traitée en mémoire, sans être enregistrée par Google.
import { Buffer } from "node:buffer";

const Endpoint = "https://eu-vision.googleapis.com/v1/images:annotate";
const TimeoutMs = 8_000;

/** null : Google n'a pas donné d'avis (clé refusée, panne, image non lue). */
export type Verdict = "clean" | "refused" | null;

interface Answer {
  responses?: { safeSearchAnnotation?: { adult?: string; violence?: string }; error?: { message?: string } }[];
}

/**
 * La nudité est refusée dès « probable », la violence seulement si elle est « très probable » : une photo de cuisine ou
 * de sport ne doit pas être bloquée. « racy » (maillot de bain, tenue légère) n'est pas un motif de refus.
 */
export function verdict(answer: Answer): Verdict {
  const seen = answer.responses?.[0]?.safeSearchAnnotation;
  if (!known(seen?.adult) || !known(seen?.violence)) return null;
  const refused = seen?.adult === "LIKELY" || seen?.adult === "VERY_LIKELY" || seen?.violence === "VERY_LIKELY";
  return refused ? "refused" : "clean";
}

function known(likelihood: string | undefined): boolean {
  return likelihood !== undefined && likelihood !== "UNKNOWN";
}

export async function scanPhoto(photo: Uint8Array, key: string): Promise<Verdict> {
  try {
    const res = await fetch(Endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Goog-Api-Key": key },
      body: JSON.stringify({
        requests: [{
          image: { content: Buffer.from(photo).toString("base64") },
          features: [{ type: "SAFE_SEARCH_DETECTION" }],
        }],
      }),
      signal: AbortSignal.timeout(TimeoutMs),
    });
    if (!res.ok) {
      await res.body?.cancel();
      console.error(`analyse de photo : erreur ${res.status}`);
      return null;
    }
    return verdict(await res.json());
  } catch (e) {
    console.error(`analyse de photo : ${e instanceof Error ? e.name : "échec"}`);
    return null;
  }
}
