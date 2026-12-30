// Les langues de l'interface (AppLanguage.kt côté app, contrainte profiles.ui_language côté base).
// À ne pas confondre avec les langues apprises et maternelles, qui restent le français et l'indonésien.

export type Lang = "fr" | "id" | "en" | "es" | "pt" | "ja";

export const UI_LANGS: ReadonlySet<string> = new Set<Lang>(["fr", "id", "en", "es", "pt", "ja"]);

/** La langue de l'app d'une personne. Inconnue ou absente (lecture échouée) : français, comme la valeur par défaut en base. */
export function langOf(value: unknown): Lang {
  return typeof value === "string" && UI_LANGS.has(value) ? value as Lang : "fr";
}

const PROMPT_NAMES: Record<Lang, string> = {
  fr: "français",
  id: "indonésien",
  en: "anglais",
  es: "espagnol",
  pt: "portugais du Brésil",
  ja: "japonais",
};

/** Ce que lit le modèle dans `langue_interface` : « pt (portugais du Brésil) ». */
export function promptLang(lang: string): string {
  return `${lang} (${PROMPT_NAMES[langOf(lang)]})`;
}
