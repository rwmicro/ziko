// Idées de sujets (prompt A) et petit mot (prompt B) : nettoyage des réponses de Claude.

export interface Topic {
  etiquette: string;
  question: string;
}

const NAMES: Record<string, string> = { fr: "français", id: "indonésien", en: "anglais" };

export function languageName(code: string): string {
  return NAMES[code] ?? code;
}

/** Garde les 3 premiers sujets complets, sans ceux déjà proposés. */
export function sanitizeTopics(raw: unknown, already: string[] = []): Topic[] {
  const seen = new Set(already.map((s) => s.trim().toLowerCase()));
  const list = (raw as { sujets?: unknown })?.sujets;
  if (!Array.isArray(list)) return [];
  const out: Topic[] = [];
  for (const item of list) {
    const t = item as { etiquette?: unknown; question?: unknown };
    const etiquette = typeof t?.etiquette === "string" ? t.etiquette.trim().slice(0, 60) : "";
    const question = typeof t?.question === "string" ? t.question.trim().slice(0, 200) : "";
    if (!etiquette || !question || seen.has(etiquette.toLowerCase())) continue;
    seen.add(etiquette.toLowerCase());
    out.push({ etiquette, question });
    if (out.length === 3) break;
  }
  return out;
}

export type NudgeAction = "corriger" | "laisser_moitie" | "proposer_appel";

export interface Nudge {
  envoyer: boolean;
  titre: string | null;
  texte: string | null;
  action: NudgeAction | null;
}

const ACTIONS: NudgeAction[] = ["corriger", "laisser_moitie", "proposer_appel"];

/** Un mot sans titre ou sans texte n'est pas envoyé ; les longueurs sont bornées. */
export function sanitizeNudge(raw: unknown): Nudge {
  const r = raw as Partial<Record<keyof Nudge, unknown>>;
  const titre = typeof r?.titre === "string" ? r.titre.trim().slice(0, 120) : "";
  const texte = typeof r?.texte === "string" ? r.texte.trim().slice(0, 400) : "";
  const action = ACTIONS.includes(r?.action as NudgeAction) ? r.action as NudgeAction : null;
  if (r?.envoyer !== true || !titre || !texte) return { envoyer: false, titre: null, texte: null, action: null };
  return { envoyer: true, titre, texte, action };
}
