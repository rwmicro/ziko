// Écrit les noms des langues et des pays dans les langues de l'interface, à partir d'Unicode CLDR (fourni par Node).
//   node tools/i18n/names.mjs
// Le français et l'indonésien restent dans LanguageCatalog.kt et CountryNames.kt, qui donnent aussi les codes.
import { readFileSync, writeFileSync } from "node:fs";

const root = new URL("../../composeApp/src/commonMain/kotlin/app/kiko/", import.meta.url);
const read = (path) => readFileSync(new URL(path, root), "utf8");
const LANGUAGES = {
  en: ["English", "en-GB"],
  es: ["Spanish", "es"],
  pt: ["Portuguese", "pt-BR"],
  ja: ["Japanese", "ja"],
};

const catalog = [...read("LanguageCatalog.kt").matchAll(/Language\("([a-z]+)", "([^"]*)", "[^"]*", "([^"]*)"/g)];
const countries = [...read("partners/CountryNames.kt").matchAll(/"([A-Z]{2})" to \(/g)].map((m) => m[1]);
const quoted = (s) => JSON.stringify(s).replaceAll("$", "\\$");

/** Ce que CLDR ne nomme pas partout, ou nomme trop longuement pour une liste : anglais, espagnol, portugais, japonais. */
const BY_HAND = {
  apc: ["Levantine Arabic", "árabe levantino", "árabe levantino", "レバント・アラビア語"],
  afb: ["Gulf Arabic", "árabe del Golfo", "árabe do Golfo", "湾岸アラビア語"],
  acm: ["Iraqi Arabic", "árabe iraquí", "árabe iraquiano", "イラク・アラビア語"],
  ayl: ["Libyan Arabic", "árabe libio", "árabe líbio", "リビア・アラビア語"],
  arz: ["Egyptian Arabic", "árabe egipcio", "árabe egípcio", "エジプト・アラビア語"],
  ary: ["Moroccan Arabic", "árabe marroquí", "árabe marroquino", "モロッコ・アラビア語"],
  arq: ["Algerian Arabic", "árabe argelino", "árabe argelino", "アルジェリア・アラビア語"],
  aeb: ["Tunisian Arabic", "árabe tunecino", "árabe tunisiano", "チュニジア・アラビア語"],
  gcf: ["Guadeloupean Creole", "criollo de Guadalupe", "crioulo de Guadalupe", "グアドループ・クレオール語"],
  rcf: ["Réunion Creole", "criollo de Reunión", "crioulo de Reunião", "レユニオン・クレオール語"],
  gcr: ["Guianese Creole", "criollo de la Guayana Francesa", "crioulo da Guiana Francesa", "ギアナ・クレオール語"],
  jam: ["Jamaican Creole", "criollo jamaicano", "crioulo jamaicano", "ジャマイカ・クレオール語"],
  bjn: ["Banjar", "banjar", "banjar", "バンジャル語"],
  bew: ["Betawi", "betawi", "betawi", "ベタウィ語"],
  bbc: ["Toba Batak", "batak toba", "batak toba", "トバ・バタク語"],
  pcd: ["Picard", "picardo", "picardo", "ピカルディ語"],
  bar: ["Bavarian", "bávaro", "bávaro", "バイエルン語"],
  HK: ["Hong Kong", "Hong Kong", "Hong Kong", "香港"],
  MO: ["Macao", "Macao", "Macau", "マカオ"],
};

/** Un `mapOf` par langue. Un nom que rien ne donne est laissé de côté : l'app prend alors le nom natif. */
function maps(prefix, codes, type) {
  const missing = new Set();
  const text = Object.values(LANGUAGES).map(([name, locale], column) => {
    const names = new Intl.DisplayNames(locale, { type, fallback: "none" });
    const lines = codes.flatMap((code) => {
      const found = BY_HAND[code]?.[column] ?? names.of(code);
      if (!found) missing.add(code);
      return found ? [`        "${code}" to ${quoted(found)},`] : [];
    });
    return `internal val ${prefix}${name}: Map<String, String> =\n    mapOf(\n${lines.join("\n")}\n    )\n`;
  });
  if (missing.size) console.log(`${prefix} : pas de nom CLDR pour ${[...missing].join(", ")}`);
  return text.join("\n");
}

const note = "// Fichier généré par tools/i18n/names.mjs (noms Unicode CLDR). Ne pas modifier à la main.\n";
writeFileSync(new URL("LanguageNames.kt", root), `package app.kiko\n\n${note}\n${maps("LanguageNames", catalog.map((m) => m[1]), "language")}`);
writeFileSync(new URL("partners/CountryNamesMore.kt", root), `package app.kiko.partners\n\n${note}\n${maps("CountryNames", countries, "region")}`);
