// Les fêtes françaises et indonésiennes, pour le champ fete_proche des idées de sujets.
// Les fêtes à date mobile sont listées année par année (à compléter après 2028).

interface Holiday {
  name: string;
  country: string;
  /** "MM-DD" chaque année, ou "YYYY-MM-DD" pour une année précise. */
  date: string;
}

const HOLIDAYS: Holiday[] = [
  { name: "Nouvel An", country: "France et Indonésie", date: "01-01" },
  { name: "Fête du Travail", country: "France et Indonésie", date: "05-01" },
  { name: "Fête nationale", country: "France", date: "07-14" },
  { name: "Hari Kemerdekaan", country: "Indonésie", date: "08-17" },
  { name: "Toussaint", country: "France", date: "11-01" },
  { name: "Noël", country: "France", date: "12-25" },
  { name: "Hari Raya Idul Fitri (Lebaran)", country: "Indonésie", date: "2026-03-20" },
  { name: "Hari Raya Idul Fitri (Lebaran)", country: "Indonésie", date: "2027-03-10" },
  { name: "Hari Raya Idul Fitri (Lebaran)", country: "Indonésie", date: "2028-02-27" },
  { name: "Nyepi", country: "Indonésie (Bali)", date: "2026-03-19" },
  { name: "Nyepi", country: "Indonésie (Bali)", date: "2027-03-08" },
  { name: "Nyepi", country: "Indonésie (Bali)", date: "2028-03-26" },
  { name: "Pâques", country: "France", date: "2026-04-05" },
  { name: "Pâques", country: "France", date: "2027-03-28" },
  { name: "Pâques", country: "France", date: "2028-04-16" },
  { name: "Imlek (Nouvel An chinois)", country: "Indonésie", date: "2026-02-17" },
  { name: "Imlek (Nouvel An chinois)", country: "Indonésie", date: "2027-02-06" },
  { name: "Imlek (Nouvel An chinois)", country: "Indonésie", date: "2028-01-26" },
];

const MONTHS = ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."];

/** « Noël (France), 25 déc. » si une fête tombe entre 2 jours avant et 14 jours après aujourd'hui. */
export function nearbyHoliday(now: Date): string | null {
  const today = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
  const day = 86_400_000;
  let best: { h: Holiday; at: number } | null = null;
  for (const h of HOLIDAYS) {
    const candidates = h.date.length === 5
      ? [now.getUTCFullYear(), now.getUTCFullYear() + 1].map((y) => Date.parse(`${y}-${h.date}T00:00:00Z`))
      : [Date.parse(`${h.date}T00:00:00Z`)];
    for (const at of candidates) {
      if (at >= today - 2 * day && at <= today + 14 * day && (!best || at < best.at)) best = { h, at };
    }
  }
  if (!best) return null;
  const d = new Date(best.at);
  return `${best.h.name} (${best.h.country}), ${d.getUTCDate()} ${MONTHS[d.getUTCMonth()]}`;
}
