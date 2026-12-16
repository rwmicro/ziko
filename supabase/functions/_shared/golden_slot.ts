// Pure validation and formatting helpers for Prompt A (parse-availability)
// and Prompt B (golden-slot). Tested by golden_slot_test.ts.

export const VALID_DAYS = new Set(["lun", "mar", "mer", "jeu", "ven", "sam", "dim"]);
const TIME_RE = /^([01]\d|2[0-3]):([0-5]\d)$/;

export interface AvailabilityRange {
  jour: string;
  debut: string;
  fin: string;
}

export interface ParsedAvailabilityResult {
  plages: AvailabilityRange[];
  a_preciser: string | null;
}

export function timeToMinutes(hhmm: string): number | null {
  const m = TIME_RE.exec(hhmm.trim());
  if (!m) return null;
  return Number(m[1]) * 60 + Number(m[2]);
}

/** Validates Prompt A output: valid day, HH:MM format, and debut < fin. */
export function sanitizeAvailabilityResult(raw: unknown): ParsedAvailabilityResult {
  const obj = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const rawPlages = Array.isArray(obj.plages) ? obj.plages : [];
  const plages: AvailabilityRange[] = [];

  for (const item of rawPlages) {
    if (!item || typeof item !== "object") continue;
    const p = item as Record<string, unknown>;
    const jour = typeof p.jour === "string" ? p.jour.trim() : "";
    const debut = typeof p.debut === "string" ? p.debut.trim() : "";
    const fin = typeof p.fin === "string" ? p.fin.trim() : "";
    if (!VALID_DAYS.has(jour)) continue;
    const startMin = timeToMinutes(debut);
    const endMin = timeToMinutes(fin);
    if (startMin === null || endMin === null || startMin >= endMin) continue;
    plages.push({ jour, debut, fin });
  }

  const aPreciser = typeof obj.a_preciser === "string" && obj.a_preciser.trim().length > 0
    ? obj.a_preciser.trim()
    : null;

  return { plages, a_preciser: aPreciser };
}

export interface CommonCallSlot {
  slot_id: string;
  starts_at: string;
  ends_at: string;
  duration_minutes: number;
  my_local_date: string;
  my_start: string;
  my_end: string;
  partner_local_date: string;
  partner_start: string;
  partner_end: string;
}

export interface GoldenSlotChoice {
  id: string;
  duree_min: 15 | 30 | 45;
  raison: string;
}

export interface GoldenSlotSelection {
  choix: GoldenSlotChoice[];
  conseil: string | null;
}

const ALLOWED_DURATIONS = new Set([15, 30, 45]);

/**
 * Validates Prompt B output: keeps at most 3 choices, verifies each id exists
 * in the computed common slots and duree_min fits within duration_minutes.
 */
export function sanitizeGoldenSlotSelection(
  raw: unknown,
  slots: CommonCallSlot[],
): GoldenSlotSelection {
  const obj = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const slotMap = new Map(slots.map((s) => [s.slot_id, s]));
  const rawChoix = Array.isArray(obj.choix) ? obj.choix : [];
  const seen = new Set<string>();
  const choix: GoldenSlotChoice[] = [];

  for (const item of rawChoix) {
    if (choix.length >= 3) break;
    if (!item || typeof item !== "object") continue;
    const c = item as Record<string, unknown>;
    const id = typeof c.id === "string" ? c.id.trim() : "";
    const duree = typeof c.duree_min === "number" ? c.duree_min : Number(c.duree_min);
    const raison = typeof c.raison === "string" ? c.raison.trim() : "";
    if (!id || seen.has(id)) continue;
    const slot = slotMap.get(id);
    if (!slot) continue;
    if (!ALLOWED_DURATIONS.has(duree) || duree > slot.duration_minutes) continue;
    if (!raison) continue;
    seen.add(id);
    choix.push({ id, duree_min: duree as 15 | 30 | 45, raison });
  }

  const conseil = typeof obj.conseil === "string" && obj.conseil.trim().length > 0
    ? obj.conseil.trim()
    : null;

  return { choix, conseil };
}

const FR_DAYS = ["dim", "lun", "mar", "mer", "jeu", "ven", "sam"];
const FR_MONTHS = [
  "janv", "févr", "mars", "avr", "mai", "juin",
  "juil", "août", "sept", "oct", "nov", "déc",
];

/** Formats YYYY-MM-DD as "mar 15 déc" for Prompt B input. */
export function formatShortFrenchDate(isoDate: string): string {
  const parts = isoDate.split("-").map(Number);
  if (parts.length !== 3 || parts.some((n) => Number.isNaN(n))) return isoDate;
  const [y, m, d] = parts;
  const dt = new Date(Date.UTC(y, m - 1, d));
  const dow = FR_DAYS[dt.getUTCDay()];
  const month = FR_MONTHS[dt.getUTCMonth()];
  return `${dow} ${d} ${month}`;
}
