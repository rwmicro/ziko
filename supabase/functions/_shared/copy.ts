// Les textes des notifications. Le ton des maquettes : complice, un peu taquin, jamais culpabilisant.
// Une personne d'abord : « Ayu t'a écrit » passe avant « Ziko te rappelle ».
// On ne connaît pas le genre des partenaires : les phrases restent neutres.
// On n'invente jamais ce que l'autre a dit ou fait.
// La langue est celle de l'app (profiles.ui_language). Ici : le français et l'indonésien ; les autres sont
// dans copy_langs.ts. Tout sauf le français est un premier jet, à faire relire par des natifs.
import { words, type Words } from "./copy_langs.ts";
import { type Lang, langOf } from "./langs.ts";

export { type Lang, langOf };

/** Une ligne de reminder_candidates (voir la migration des notifications). */
export interface Candidate {
  user_id: string;
  kind: "streak_risk" | "anniversary" | "review" | "reengage";
  dedupe_key: string;
  conversation_id: string | null;
  first_name: string | null;
  partner_name: string | null;
  partner_night: boolean;
  partner_waiting: boolean;
  streak: number | null;
  minutes_left: number | null;
  days_inactive: number | null;
  months: number | null;
  online_partners: number;
  /** Cartes du Carnet à revoir (absent : une base d'avant). */
  cards?: number | null;
  /** profiles.ui_language, ajouté par la fonction reminders (absent : français). */
  ui_language?: string | null;
}

export interface Template {
  id: string;
  kind: Candidate["kind"];
  /** Jour d'absence visé (relances). */
  day?: number;
  /** La variante pousse à écrire à l'autre : jamais quand il fait nuit chez lui. */
  nudgesPartner?: boolean;
  when?: (c: Candidate) => boolean;
  title: (c: Candidate) => string;
  body: (c: Candidate) => string;
}

const p = (c: Candidate) => c.partner_name ?? "ton partenaire";
const hasPartner = (c: Candidate) => c.partner_name != null;
const plural = (n: number, one: string, many: string) => `${n} ${n > 1 ? many : one}`;

export function duration(months: number, lang: Lang = "fr"): string {
  const other = words[lang];
  if (other) return other.duration(months);
  const years = Math.floor(months / 12);
  if (lang === "id") return months < 12 ? `${months} bulan` : `${years} tahun`;
  if (months < 12) return months === 1 ? "1 mois" : `${months} mois`;
  return years === 1 ? "1 an" : `${years} ans`;
}

/**
 * La tête de la mascotte qui accompagne une notification (maquette « Une tête par ton »).
 * Les apps la lisent dans `mood` pour choisir la vignette ; les noms suivent MascotMood.kt.
 */
export type Mood = "hello" | "happy" | "worried" | "panic" | "party" | "sad" | "sulk" | "sleep";

/** L'humeur d'une relance : panique dans les trois dernières heures, boude à partir de trois jours d'absence. */
export function moodOf(t: Template, c: Candidate): Mood {
  switch (t.kind) {
    case "streak_risk":
      return (c.minutes_left ?? 999) <= 90 ? "panic" : "worried";
    case "anniversary":
      return "party";
    case "review":
      return "happy";
    default:
      if (t.id === "d3_melted") return "sad";
      return (c.days_inactive ?? 0) >= 3 ? "sulk" : "hello";
  }
}

export const templates: Template[] = [
  // Série en danger (maquettes 21 et 22) : l'autre a écrit aujourd'hui, il ne manque que toi.
  {
    id: "streak_countdown",
    kind: "streak_risk",
    nudgesPartner: true,
    when: (c) => (c.minutes_left ?? 999) <= 180,
    title: (c) => `${c.minutes_left} minutes pour sauver la série`,
    body: (c) => `${p(c)} a écrit aujourd'hui. Il ne manque que toi.`,
  },
  {
    id: "streak_flame",
    kind: "streak_risk",
    nudgesPartner: true,
    title: (c) => `🔥 ${plural(c.streak ?? 0, "jour", "jours")} avec ${p(c)}`,
    body: (c) => `${p(c)} a fait sa part aujourd'hui. Un petit message et la flamme tient.`,
  },
  {
    id: "streak_watching",
    kind: "streak_risk",
    title: () => "Ziko ne dit rien…",
    body: (c) => `Ziko regarde juste votre série de ${plural(c.streak ?? 0, "jour", "jours")} avec ${p(c)}. 👀`,
  },

  // Anniversaire d'amitié (maquette 21).
  {
    id: "anniversary_cake",
    kind: "anniversary",
    title: (c) => `${p(c)}, ${duration(c.months ?? 1)} d'amitié`,
    body: (c) => `Il y a ${duration(c.months ?? 1)}, vous échangiez votre premier « halo ». 🎂`,
  },
  {
    id: "anniversary_progress",
    kind: "anniversary",
    nudgesPartner: true,
    title: (c) => `Déjà ${duration(c.months ?? 1)} avec ${p(c)} !`,
    body: () => "Et si vous vous racontiez ce que chacun a appris depuis le début ?",
  },

  // Le Carnet à revoir, à 19 h, si rien n'a été révisé dans la journée (3 cartes au moins).
  {
    id: "review_waiting",
    kind: "review",
    title: (c) => `${c.cards ?? 0} cartes t'attendent`,
    body: () => "Quelques minutes de révision, et ces mots restent.",
  },
  {
    id: "review_remember",
    kind: "review",
    title: () => "Tu t'en souviens encore ?",
    body: (c) => `${c.cards ?? 0} cartes de ton Carnet sont prêtes à être revues.`,
  },
  {
    id: "review_moment",
    kind: "review",
    title: () => "C'est le bon moment pour réviser",
    body: (c) => `${c.cards ?? 0} cartes à revoir, juste avant de les oublier.`,
  },

  // Relances sur 14 jours (maquette 24), à 19 h, une par jour au plus.
  {
    id: "d1_warm_seat",
    kind: "reengage",
    day: 1,
    title: () => "Ziko t'a gardé une place au chaud",
    body: (c) =>
      c.online_partners > 0 && hasPartner(c)
        ? `${p(c)} est en ligne. Un petit « halo » ?`
        : hasPartner(c)
        ? `Un petit message à ${p(c)} ?`
        : "Tes futurs partenaires t'attendent.",
  },
  {
    id: "d1_waiting",
    kind: "reengage",
    day: 1,
    nudgesPartner: true,
    when: (c) => c.partner_waiting && hasPartner(c),
    title: (c) => `${p(c)} t'a écrit`,
    body: () => "Son message attend ta réponse. Deux minutes suffisent.",
  },
  {
    id: "d1_question",
    kind: "reengage",
    day: 1,
    nudgesPartner: true,
    when: hasPartner,
    title: () => "Question du jour",
    body: (c) => `Quel plat te rappelle ton enfance ? Pose la question à ${p(c)}, et réponds-y dans sa langue.`,
  },
  {
    id: "d2_waiting",
    kind: "reengage",
    day: 2,
    nudgesPartner: true,
    when: (c) => c.partner_waiting && hasPartner(c),
    title: (c) => `${p(c)} attend ta réponse`,
    body: () => "Son dernier message est toujours là. Une phrase suffit pour reprendre.",
  },
  {
    id: "d2_no_pressure",
    kind: "reengage",
    day: 2,
    title: () => "Ça fait deux jours",
    body: (c) => (hasPartner(c) ? `Pas de pression. ${p(c)} et Ziko sont là quand tu veux.` : "Pas de pression. Ziko est là quand tu veux."),
  },
  {
    id: "d3_melted",
    kind: "reengage",
    day: 3,
    title: () => "Votre série a fondu 🫠",
    body: () => "Pas grave. Une conversation et c'est reparti, Ziko a gardé le compte au chaud.",
  },
  {
    id: "d3_sulking",
    kind: "reengage",
    day: 3,
    title: () => "Ziko boude un peu 💧",
    body: (c) => (hasPartner(c) ? `Trois jours sans nouvelles. Un message à ${p(c)} et tout est oublié.` : "Trois jours sans nouvelles. Ce n'est pas grave, reviens quand tu veux."),
  },
  {
    id: "d7_week",
    kind: "reengage",
    day: 7,
    title: () => "Une semaine déjà",
    body: () => "Tes partenaires parlent toujours. Deux minutes suffisent pour reprendre le fil.",
  },
  {
    id: "d7_voice",
    kind: "reengage",
    day: 7,
    nudgesPartner: true,
    when: hasPartner,
    title: () => "Ziko a une idée",
    body: (c) => `Envoie un vocal de 10 secondes à ${p(c)}. C'est la façon la plus simple de reprendre.`,
  },
  {
    id: "d14_goodbye",
    kind: "reengage",
    day: 14,
    title: () => "On arrête les rappels",
    body: () => "Ils ne semblent pas marcher. Ziko ne t'écrira plus, mais il sera là quand tu reviens. 💛",
  },
];

// La même variante en indonésien, par identifiant (le choix et les conditions restent ceux du tableau).
const pId = (c: Candidate) => c.partner_name ?? "partnermu";
type Text = Pick<Template, "title" | "body">;
export const indonesian: Record<string, Text> = {
  streak_countdown: {
    title: (c) => `${c.minutes_left} menit lagi untuk menyelamatkan streak`,
    body: (c) => `${pId(c)} sudah menulis hari ini. Tinggal kamu.`,
  },
  streak_flame: {
    title: (c) => `🔥 ${c.streak ?? 0} hari dengan ${pId(c)}`,
    body: (c) => `${pId(c)} sudah melakukan bagiannya hari ini. Satu pesan kecil dan apinya tetap menyala.`,
  },
  streak_watching: {
    title: () => "Ziko diam saja…",
    body: (c) => `Ziko cuma memperhatikan streak ${c.streak ?? 0} hari kalian dengan ${pId(c)}. 👀`,
  },
  anniversary_cake: {
    title: (c) => `${pId(c)}, ${duration(c.months ?? 1, "id")} berteman`,
    body: (c) => `${duration(c.months ?? 1, "id")} yang lalu, kalian saling mengirim “halo” pertama. 🎂`,
  },
  anniversary_progress: {
    title: (c) => `Sudah ${duration(c.months ?? 1, "id")} dengan ${pId(c)}!`,
    body: () => "Bagaimana kalau kalian saling bercerita apa yang sudah dipelajari sejak awal?",
  },
  review_waiting: {
    title: (c) => `${c.cards ?? 0} kartu menunggumu`,
    body: () => "Beberapa menit mengulang, dan kata-kata ini akan melekat.",
  },
  review_remember: {
    title: () => "Masih ingat?",
    body: (c) => `${c.cards ?? 0} kartu di Catatanmu siap diulang.`,
  },
  review_moment: {
    title: () => "Saat yang tepat untuk mengulang",
    body: (c) => `${c.cards ?? 0} kartu untuk diulang, tepat sebelum kamu lupa.`,
  },
  d1_warm_seat: {
    title: () => "Ziko menyimpan tempat hangat untukmu",
    body: (c) =>
      c.online_partners > 0 && hasPartner(c)
        ? `${pId(c)} sedang online. Kirim “halo”?`
        : hasPartner(c)
        ? `Kirim pesan singkat ke ${pId(c)}?`
        : "Calon partnermu sudah menunggu.",
  },
  d1_waiting: {
    title: (c) => `${pId(c)} mengirimimu pesan`,
    body: () => "Pesannya menunggu balasanmu. Dua menit sudah cukup.",
  },
  d1_question: {
    title: () => "Pertanyaan hari ini",
    body: (c) => `Makanan apa yang mengingatkanmu pada masa kecil? Tanyakan ke ${pId(c)}, lalu jawab dalam bahasanya.`,
  },
  d2_waiting: {
    title: (c) => `${pId(c)} menunggu balasanmu`,
    body: () => "Pesan terakhirnya masih di sana. Satu kalimat cukup untuk memulai lagi.",
  },
  d2_no_pressure: {
    title: () => "Sudah dua hari",
    body: (c) => (hasPartner(c) ? `Santai saja. ${pId(c)} dan Ziko ada di sini kapan pun kamu mau.` : "Santai saja. Ziko ada di sini kapan pun kamu mau."),
  },
  d3_melted: {
    title: () => "Streak kalian meleleh 🫠",
    body: () => "Tidak apa-apa. Satu obrolan dan semuanya mulai lagi, Ziko menyimpan hitungannya.",
  },
  d3_sulking: {
    title: () => "Ziko sedikit cemberut 💧",
    body: (c) => (hasPartner(c) ? `Tiga hari tanpa kabar. Satu pesan ke ${pId(c)} dan semuanya terlupakan.` : "Tiga hari tanpa kabar. Tidak apa-apa, kembalilah kapan pun kamu mau."),
  },
  d7_week: {
    title: () => "Sudah seminggu",
    body: () => "Partner-partnermu masih mengobrol. Dua menit cukup untuk melanjutkan.",
  },
  d7_voice: {
    title: () => "Ziko punya ide",
    body: (c) => `Kirim pesan suara 10 detik ke ${pId(c)}. Itu cara paling mudah untuk mulai lagi.`,
  },
  d14_goodbye: {
    title: () => "Kami berhenti mengirim pengingat",
    body: () => "Sepertinya pengingat tidak membantu. Ziko tidak akan menulis lagi, tapi Ziko tetap ada saat kamu kembali. 💛",
  },
};

/** Le titre et le texte d'une variante dans la langue de la personne (français si la traduction manque). */
export function textOf(t: Template, c: Candidate): Rendered {
  const lang = langOf(c.ui_language);
  const translated = lang === "id" ? indonesian : words[lang]?.templates;
  const text: Text = translated?.[t.id] ?? t;
  return { title: text.title(c), body: text.body(c) };
}

/** Les variantes possibles pour une personne, dans l'ordre du tableau. */
export function eligible(c: Candidate): Template[] {
  return templates.filter((t) =>
    t.kind === c.kind &&
    (t.day == null || t.day === c.days_inactive) &&
    (!t.nudgesPartner || !c.partner_night) &&
    (t.when == null || t.when(c))
  );
}

// ---------------------------------------------------------------------------
// Messages, corrections, appels : le texte vient de ce qui s'est passé.
// ---------------------------------------------------------------------------

/** « Asia/Jakarta » → « Jakarta ». */
export function cityOf(tz: string | null | undefined): string {
  if (!tz || tz === "UTC") return "UTC";
  return tz.split("/").pop()!.replaceAll("_", " ");
}

const locale = (lang: Lang) => words[lang]?.locale ?? (lang === "id" ? "id-ID" : "fr-FR");

export function formatTime(iso: string, tz: string): string {
  // Même format 24 h dans toutes les langues (l'indonésien écrirait « 20.00 », moins lisible à côté de l'heure chez l'autre).
  return new Intl.DateTimeFormat("fr-FR", { timeZone: safeTz(tz), hour: "2-digit", minute: "2-digit" }).format(new Date(iso));
}

/** « aujourd'hui », « demain » ou « samedi », à l'heure de la personne. */
export function formatDay(iso: string, tz: string, now: Date, lang: Lang = "fr"): string {
  const day = (d: Date) => new Intl.DateTimeFormat("en-CA", { timeZone: safeTz(tz) }).format(d);
  const target = day(new Date(iso));
  if (target === day(now)) return words[lang]?.today ?? (lang === "id" ? "hari ini" : "aujourd'hui");
  if (target === day(new Date(now.getTime() + 86_400_000))) return words[lang]?.tomorrow ?? (lang === "id" ? "besok" : "demain");
  return new Intl.DateTimeFormat(locale(lang), { timeZone: safeTz(tz), weekday: "long", day: "numeric", month: "long" }).format(new Date(iso));
}

function safeTz(tz: string): string {
  try {
    new Intl.DateTimeFormat("fr-FR", { timeZone: tz });
    return tz;
  } catch {
    return "UTC";
  }
}

export function milestoneBody(n: number, partner: string, lang: Lang = "fr"): string {
  const other = words[lang];
  if (other) return other.milestoneBody(n, partner);
  if (lang === "id") {
    switch (n) {
      case 7: return `Seminggu berdua, streak terbaik kalian. Kirim ucapan selamat ke ${partner}.`;
      case 30: return `Sebulan tanpa pernah berhenti. Kirim ucapan selamat ke ${partner}, keberhasilan ini juga miliknya.`;
      case 100: return "Seratus hari! Sedikit sekali duo yang bertahan selama ini. Selamat untuk kalian berdua.";
      default: return `Setahun mengobrol dengan ${partner}. Selamat untuk kalian berdua.`;
    }
  }
  switch (n) {
    case 7: return `Une semaine à deux, votre meilleure série. Envoie un bravo à ${partner}.`;
    case 30: return `Un mois sans jamais vous lâcher. Envoie un bravo à ${partner}, ce succès est aussi le sien.`;
    case 100: return `Cent jours ! Peu de duos tiennent aussi longtemps. Bravo à vous deux.`;
    default: return `Un an de conversations avec ${partner}. Bravo à vous deux.`;
  }
}

export interface Rendered {
  title: string;
  body: string;
}

/** La décision, sans détail : une notification se lit sur l'écran verrouillé. */
function sanctionTitle(kind: unknown, lang: Lang = "fr"): string {
  const fr: Record<string, string> = {
    warning: "Un avertissement de l'équipe Ziko",
    hide: "Un de tes contenus a été masqué",
    suspension: "Ton compte est suspendu",
    ban: "Ton compte est fermé",
  };
  const id: Record<string, string> = {
    warning: "Peringatan dari tim Ziko",
    hide: "Salah satu kontenmu disembunyikan",
    suspension: "Akunmu ditangguhkan",
    ban: "Akunmu ditutup",
  };
  const texts = lang === "id" ? id : fr;
  return texts[String(kind)] ?? (lang === "id" ? "Keputusan tentang akunmu" : "Une décision sur ton compte");
}

// deno-lint-ignore no-explicit-any
type Payload = Record<string, any>;

/** Le titre et le texte d'une notification de la file, à l'heure du destinataire. */
export function render(kind: string, payload: Payload, tz: string, now: Date, lang: Lang = "fr"): Rendered | null {
  if (typeof payload.title === "string" && typeof payload.body === "string") {
    return { title: payload.title, body: payload.body };
  }
  if (lang === "id") return renderId(kind, payload, tz, now);
  const other = words[lang];
  if (other) return renderWith(other, kind, payload, tz, now, lang);
  const who = payload.sender_name ?? payload.partner_name ?? "Quelqu'un";
  const when = (iso: string | undefined) =>
    iso ? `${capitalize(formatDay(iso, tz, now))} à ${formatTime(iso, tz)}` : "Ouvre la discussion pour voir l'heure.";
  switch (kind) {
    case "message":
      return { title: who, body: payload.preview ?? "" };
    case "request":
      return { title: `${who} veut discuter avec toi`, body: payload.preview ?? "" };
    case "correction":
      return {
        title: `${who} a corrigé ton message`,
        body: [payload.corrected, payload.note].filter((s) => s).join("\n"),
      };
    case "call":
      return { title: `${who} te propose un appel`, body: when(payload.at) };
    case "call_accepted":
      return { title: `${who} a accepté ton appel`, body: when(payload.at) };
    case "call_soon": {
      const minutes = Math.max(1, Math.round((Date.parse(payload.at) - now.getTime()) / 60_000));
      return {
        title: `Appel avec ${who} dans ${minutes} min`,
        body: `${formatTime(payload.at, tz)} chez toi · ${formatTime(payload.at, payload.partner_time_zone ?? "UTC")} à ${cityOf(payload.partner_time_zone)}`,
      };
    }
    case "milestone":
      return { title: `${payload.streak} jours avec ${who} !`, body: milestoneBody(Number(payload.streak), who) };
    case "salon_live":
      return { title: `${payload.host_name ?? who} ouvre un salon`, body: `« ${payload.title ?? ""} » · en direct, viens écouter` };
    case "salon_soon":
      return {
        title: `Salon dans 10 min : ${payload.title ?? ""}`,
        body: `Avec ${payload.host_name ?? who}, à ${payload.at ? formatTime(payload.at, tz) : "l'heure prévue"} chez toi`,
      };
    case "reaction":
      return { title: `${who} a réagi ${payload.emoji ?? ""} à ton message`, body: payload.preview ?? "" };
    case "sanction":
      return { title: sanctionTitle(payload.sanction), body: "Ouvre l'app pour lire pourquoi, et contester si tu n'es pas d'accord." };
    case "sanction_lifted":
      return { title: "Une décision a été annulée", body: "La sanction sur ton compte est levée. Merci de ta patience." };
    case "support_reply":
      return { title: "L'équipe Ziko t'a répondu", body: "Ouvre l'app pour lire la réponse." };
    default:
      return null;
  }
}

function renderId(kind: string, payload: Payload, tz: string, now: Date): Rendered | null {
  const who = payload.sender_name ?? payload.partner_name ?? "Seseorang";
  const when = (iso: string | undefined) =>
    iso ? `${capitalize(formatDay(iso, tz, now, "id"))} pukul ${formatTime(iso, tz)}` : "Buka obrolan untuk melihat jamnya.";
  switch (kind) {
    case "message":
      return { title: who, body: payload.preview ?? "" };
    case "request":
      return { title: `${who} ingin mengobrol denganmu`, body: payload.preview ?? "" };
    case "correction":
      return {
        title: `${who} mengoreksi pesanmu`,
        body: [payload.corrected, payload.note].filter((s) => s).join("\n"),
      };
    case "call":
      return { title: `${who} mengajakmu telepon`, body: when(payload.at) };
    case "call_accepted":
      return { title: `${who} menerima ajakan teleponmu`, body: when(payload.at) };
    case "call_soon": {
      const minutes = Math.max(1, Math.round((Date.parse(payload.at) - now.getTime()) / 60_000));
      return {
        title: `Telepon dengan ${who} dalam ${minutes} menit`,
        body: `${formatTime(payload.at, tz)} di tempatmu · ${formatTime(payload.at, payload.partner_time_zone ?? "UTC")} di ${cityOf(payload.partner_time_zone)}`,
      };
    }
    case "milestone":
      return { title: `${payload.streak} hari dengan ${who}!`, body: milestoneBody(Number(payload.streak), who, "id") };
    case "salon_live":
      return { title: `${payload.host_name ?? who} membuka ruang`, body: `« ${payload.title ?? ""} » · siaran langsung, ayo dengarkan` };
    case "salon_soon":
      return {
        title: `Ruang dalam 10 menit: ${payload.title ?? ""}`,
        body: `Bersama ${payload.host_name ?? who}, pukul ${payload.at ? formatTime(payload.at, tz) : "yang dijadwalkan"} di tempatmu`,
      };
    case "reaction":
      return { title: `${who} bereaksi ${payload.emoji ?? ""} pada pesanmu`, body: payload.preview ?? "" };
    case "sanction":
      return { title: sanctionTitle(payload.sanction, "id"), body: "Buka aplikasi untuk membaca alasannya, dan ajukan keberatan jika tidak setuju." };
    case "sanction_lifted":
      return { title: "Sebuah keputusan dibatalkan", body: "Sanksi pada akunmu sudah dicabut. Terima kasih atas kesabaranmu." };
    case "support_reply":
      return { title: "Tim Ziko membalas pesanmu", body: "Buka aplikasi untuk membaca balasannya." };
    default:
      return null;
  }
}

/** Les langues de copy_langs.ts passent toutes par ici. */
function renderWith(w: Words, kind: string, payload: Payload, tz: string, now: Date, lang: Lang): Rendered | null {
  const who = payload.sender_name ?? payload.partner_name ?? w.someone;
  const host = payload.host_name ?? who;
  const when = (iso: string | undefined) => iso ? w.dayAt(capitalize(formatDay(iso, tz, now, lang)), formatTime(iso, tz)) : w.noTime;
  switch (kind) {
    case "message":
      return { title: who, body: payload.preview ?? "" };
    case "request":
      return { title: w.request(who), body: payload.preview ?? "" };
    case "correction":
      return { title: w.correction(who), body: [payload.corrected, payload.note].filter((s) => s).join("\n") };
    case "call":
      return { title: w.call(who), body: when(payload.at) };
    case "call_accepted":
      return { title: w.callAccepted(who), body: when(payload.at) };
    case "call_soon": {
      const minutes = Math.max(1, Math.round((Date.parse(payload.at) - now.getTime()) / 60_000));
      const theirs = formatTime(payload.at, payload.partner_time_zone ?? "UTC");
      return { title: w.callSoon(who, minutes), body: w.callSoonBody(formatTime(payload.at, tz), theirs, cityOf(payload.partner_time_zone)) };
    }
    case "milestone":
      return { title: w.milestone(Number(payload.streak), who), body: w.milestoneBody(Number(payload.streak), who) };
    case "salon_live":
      return { title: w.salonLive(host), body: w.salonLiveBody(payload.title ?? "") };
    case "salon_soon":
      return { title: w.salonSoon(payload.title ?? ""), body: w.salonSoonBody(host, payload.at ? formatTime(payload.at, tz) : null) };
    case "reaction":
      return { title: w.reaction(who, payload.emoji ?? ""), body: payload.preview ?? "" };
    case "sanction":
      return { title: w.sanctions[String(payload.sanction)] ?? w.sanctionOther, body: w.sanctionBody };
    case "sanction_lifted":
      return { title: w.sanctionLifted, body: w.sanctionLiftedBody };
    case "support_reply":
      return { title: w.supportReply, body: w.supportReplyBody };
    default:
      return null;
  }
}

function capitalize(s: string): string {
  return s.charAt(0).toUpperCase() + s.slice(1);
}
