// Ce que disent les mesures de la fonction monitor (sans réseau, pour les tests).

export interface Measure {
  state: "ok" | "warn" | "down";
  value: string;
  sub: string;
  usage?: number;
  ms?: number;
}

/** Au-delà, le service répond mais la personne le sent. */
export const SlowMs = 2_000;

/** [status] est null quand rien n'a répondu. */
export function latency(status: number | null, ms: number): Measure {
  if (status === null) return { state: "down", value: "—", sub: "pas de réponse" };
  if (status >= 500) return { state: "down", value: `erreur ${status}`, sub: "le service répond par une erreur", ms };
  return { state: ms > SlowMs ? "warn" : "ok", value: `${ms} ms`, sub: ms > SlowMs ? "lent" : "répond", ms };
}

/** Réponse de DeepL (/v2/usage) ; null : clé refusée ou service muet. */
export function deeplQuota(usage: { character_count?: number; character_limit?: number } | null): Measure {
  const used = usage?.character_count;
  const limit = usage?.character_limit;
  if (used === undefined || !limit) return { state: "down", value: "—", sub: "clé refusée ou service muet" };
  const percent = Math.round((100 * used) / limit);
  const n = (x: number) => x.toLocaleString("fr-FR").replace(/\s/g, " ");
  return {
    state: percent >= 100 ? "down" : percent >= 80 ? "warn" : "ok",
    value: `${n(used)} / ${n(limit)}`,
    sub: `${percent} %`,
    usage: percent,
  };
}

/** Analyses de photos du mois (photo_scan_usage) ; au plafond, les photos passent sans analyse. */
export function photoQuota(m: { used: number; cap: number; refused: number; failing: boolean } | null): Measure {
  if (!m) return { state: "down", value: "—", sub: "mesure impossible" };
  const percent = m.cap > 0 ? Math.round((100 * m.used) / m.cap) : 100;
  const value = `${m.used} / ${m.cap}`;
  if (percent >= 100) return { state: "down", value, sub: "plafond atteint : photos non analysées", usage: percent };
  if (m.failing) return { state: "down", value, sub: "la dernière analyse a échoué", usage: percent };
  return { state: percent >= 80 ? "warn" : "ok", value, sub: `${percent} % · ${m.refused} refusée(s)`, usage: percent };
}
