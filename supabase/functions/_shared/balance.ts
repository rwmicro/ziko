// L'échange à parts égales : la règle est du code, l'IA n'écrit que le petit mot.

export interface DuoStats {
  conversation_id: string;
  user_a: string;
  user_b: string;
  a_given: number;
  b_given: number;
  /** Minutes d'appel par langue : { fr: 12, id: 38 }. */
  minutes: Record<string, number>;
}

/** Corrections : l'écart entre données et reçues est d'au plus 30 %. */
export function correctionsBalanced(aGiven: number, bGiven: number): boolean {
  const most = Math.max(aGiven, bGiven);
  return most === 0 || Math.abs(aGiven - bGiven) <= 0.3 * most;
}

/** Temps : chacune des deux langues a eu au moins 40 % du temps d'appel. */
export function timeBalanced(minutes: Record<string, number>, languages: [string, string]): boolean {
  const total = (minutes[languages[0]] ?? 0) + (minutes[languages[1]] ?? 0);
  if (total === 0) return true;
  return languages.every((l) => (minutes[l] ?? 0) >= 0.4 * total);
}

/** Trop peu pour conclure : moins de 5 corrections et moins de 20 min d'appel. */
export function tooLittle(s: DuoStats): boolean {
  const minutes = Object.values(s.minutes).reduce((a, b) => a + b, 0);
  return s.a_given + s.b_given < 5 && minutes < 20;
}

export interface Imbalance {
  /** Celui qui reçoit plus qu'il ne donne : c'est lui qui reçoit le mot. */
  recipient: string;
  partner: string;
  given: number;
  received: number;
}

/**
 * null si le duo est équilibré (ou s'il y a trop peu pour juger).
 * learning : la langue qu'apprend chacun (celle où il reçoit du temps).
 */
export function imbalance(s: DuoStats, learning: Map<string, string | null>): Imbalance | null {
  if (tooLittle(s)) return null;
  const la = learning.get(s.user_a) ?? null;
  const lb = learning.get(s.user_b) ?? null;
  const pair = (who: "a" | "b"): Imbalance =>
    who === "a"
      ? { recipient: s.user_a, partner: s.user_b, given: s.a_given, received: s.b_given }
      : { recipient: s.user_b, partner: s.user_a, given: s.b_given, received: s.a_given };

  if (!correctionsBalanced(s.a_given, s.b_given)) {
    return pair(s.a_given < s.b_given ? "a" : "b");
  }
  if (la && lb && la !== lb && !timeBalanced(s.minutes, [la, lb])) {
    return pair((s.minutes[la] ?? 0) > (s.minutes[lb] ?? 0) ? "a" : "b");
  }
  return null;
}

/** Le lundi de la semaine écoulée et le lundi de cette semaine (UTC). */
export function lastWeek(now: Date): { since: Date; until: Date } {
  const until = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  const day = (until.getUTCDay() + 6) % 7; // lundi = 0
  until.setUTCDate(until.getUTCDate() - day);
  const since = new Date(until);
  since.setUTCDate(since.getUTCDate() - 7);
  return { since, until };
}
