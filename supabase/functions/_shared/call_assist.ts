// Helpers de validation pour la traduction des sous-titres (section 2)
// et le souffleur (section 3). Testés par call_assist_test.ts.

export interface SubtitleWord {
  forme: string;
  base: string;
  sens: string;
}

export interface SubtitleTranslationResult {
  traduction: string | null;
  mots: SubtitleWord[];
}

export interface PrompterProposition {
  texte: string;
  sens: string;
  etiquette: string | null;
}

export interface PrompterResult {
  intention: string | null;
  propositions: PrompterProposition[];
}

/**
 * Valide la sortie de traduction de sous-titres :
 * - garde au plus 2 mots
 * - ne garde que les mots dont `forme` apparaît réellement dans `phrase`.
 */
export function sanitizeSubtitleTranslation(
  raw: unknown,
  phrase: string,
): SubtitleTranslationResult {
  const obj = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const traduction = typeof obj.traduction === "string" && obj.traduction.trim().length > 0
    ? obj.traduction.trim()
    : null;

  const phraseLower = phrase.toLowerCase();
  const rawMots = Array.isArray(obj.mots) ? obj.mots : [];
  const mots: SubtitleWord[] = [];

  for (const item of rawMots) {
    if (mots.length >= 2) break;
    if (!item || typeof item !== "object") continue;
    const m = item as Record<string, unknown>;
    const forme = typeof m.forme === "string" ? m.forme.trim() : "";
    const base = typeof m.base === "string" ? m.base.trim() : "";
    const sens = typeof m.sens === "string" ? m.sens.trim() : "";
    if (!forme || !base || !sens) continue;
    if (!phraseLower.includes(forme.toLowerCase())) continue;
    mots.push({ forme, base, sens });
  }

  return { traduction, mots };
}

/**
 * Valide la sortie du souffleur :
 * - garde au plus 2 propositions valides (texte + sens non vides).
 */
export function sanitizePrompterResult(raw: unknown): PrompterResult {
  const obj = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const intention = typeof obj.intention === "string" && obj.intention.trim().length > 0
    ? obj.intention.trim()
    : null;

  const rawProps = Array.isArray(obj.propositions) ? obj.propositions : [];
  const propositions: PrompterProposition[] = [];

  for (const item of rawProps) {
    if (propositions.length >= 2) break;
    if (!item || typeof item !== "object") continue;
    const p = item as Record<string, unknown>;
    const texte = typeof p.texte === "string" ? p.texte.trim() : "";
    const sens = typeof p.sens === "string" ? p.sens.trim() : "";
    const etiquette = typeof p.etiquette === "string" && p.etiquette.trim().length > 0
      ? p.etiquette.trim()
      : null;
    if (!texte || !sens) continue;
    propositions.push({ texte, sens, etiquette });
  }

  return { intention, propositions };
}
