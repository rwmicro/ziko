// Rapport du lundi et alertes métier, envoyés à l'équipe par e-mail (fonction « team-mail »).
// Texte brut, sans pixel ni lien suivi, comme les autres e-mails.
import type { Mail } from "./mail.ts";

export interface WeeklyData {
  week_start: string;
  week_end: string;
  active: number;
  active_prev: number;
  signups: number;
  signups_prev: number;
  calls: number;
  calls_prev: number;
  departures: number;
  departures_prev: number;
  queues: { selfies: number; reports: number; appeals: number; gdpr: number };
  ratio: number | null;
  isolated: number | null;
  cost: number | null;
  budget: number | null;
  alerts: { alert: string; value: string; at: string }[];
}

export const ALERT_NAMES: Record<string, string> = {
  "al-1": "Inscriptions indonésiennes",
  "al-2": "Ratio FR / ID",
  "al-3": "Pic de signalements",
  "al-4": "Selfies en attente",
  "al-5": "Membres isolés",
  "al-6": "Coût du mois",
};

const number = new Intl.NumberFormat("fr-FR");
const day = new Intl.DateTimeFormat("fr-FR", { day: "numeric", month: "long", timeZone: "UTC" });

/** « +18 % », « −4 % », « = » ; rien quand la semaine d'avant est vide. */
export function delta(now: number, before: number): string {
  if (!before) return now ? "nouveau" : "=";
  const pct = Math.round(((now - before) / before) * 100);
  if (pct === 0) return "=";
  return `${pct > 0 ? "+" : "−"}${Math.abs(pct)} %`;
}

export function weekLabel(start: string, end: string): string {
  const from = day.format(new Date(start));
  const to = day.format(new Date(end));
  const sameMonth = from.split(" ")[1] === to.split(" ")[1];
  return `semaine du ${sameMonth ? from.split(" ")[0] : from} au ${to}`;
}

export function weeklyReport(name: string, d: WeeklyData, dashboardUrl?: string): Mail {
  const q = d.queues;
  const lines = [
    `Bonjour ${name.split(" ")[0] || ""}, voici ta semaine en 30 secondes.`.replace(" ,", ","),
    "",
    `Membres actifs : ${number.format(d.active)} (${delta(d.active, d.active_prev)})`,
    `Nouveaux : ${number.format(d.signups)} (${delta(d.signups, d.signups_prev)})`,
    `Appels : ${number.format(d.calls)} (${delta(d.calls, d.calls_prev)})`,
    `Départs : ${number.format(d.departures)} (${delta(d.departures, d.departures_prev)})`,
    "",
    `À traiter : ${q.selfies} selfie(s), ${q.reports} signalement(s), ${q.appeals} recours, ${q.gdpr} demande(s) RGPD.`,
  ];
  const watch: string[] = [];
  if (d.ratio !== null) watch.push(`le ratio FR/ID est à ${String(d.ratio).replace(".", ",")}`);
  if (d.isolated !== null) watch.push(`${d.isolated} membre(s) sans partenaire depuis 7 jours`);
  if (watch.length) lines.push(`À surveiller : ${watch.join(", ")}.`);
  if (d.cost !== null && d.budget) lines.push(`Coût du mois : ${d.cost} $ sur ${d.budget} $ de budget.`);
  if (d.alerts.length) {
    lines.push("", "Alertes de la semaine :");
    for (const a of d.alerts) lines.push(`- ${ALERT_NAMES[a.alert] ?? a.alert} : ${a.value}`);
  }
  if (dashboardUrl) lines.push("", `Ouvrir le dashboard : ${dashboardUrl}`);
  return { subject: `Ziko, ${weekLabel(d.week_start, d.week_end)}`, text: lines.join("\n") };
}

export function alertMail(alerts: { alert_id: string; value: string }[], dashboardUrl?: string): Mail {
  const names = alerts.map((a) => ALERT_NAMES[a.alert_id] ?? a.alert_id);
  const lines = alerts.map((a) => `- ${ALERT_NAMES[a.alert_id] ?? a.alert_id} : ${a.value}`);
  if (dashboardUrl) lines.push("", `Détails : ${dashboardUrl}/rapports`);
  return { subject: `Alerte Ziko : ${names.join(", ")}`, text: lines.join("\n") };
}

/** Lundi, à partir de 8 h, heure de Paris : le moment d'envoyer le rapport. */
export function isReportTime(now: Date): boolean {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Europe/Paris",
    weekday: "short",
    hour: "2-digit",
    hourCycle: "h23",
  }).formatToParts(now);
  const weekday = parts.find((p) => p.type === "weekday")?.value;
  const hour = Number(parts.find((p) => p.type === "hour")?.value);
  return weekday === "Mon" && hour >= 8;
}
