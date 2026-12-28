// Vocabulaire personnalisé d'un appel, envoyé au service qui transcrit ma voix : prénoms, villes
// montrées, centres d'intérêt, mon carnet et les expressions de mes missions en cours.
// Rien de privé à l'autre personne n'y entre : ni son carnet, ni son parcours, ni une ville cachée.

const MAX_VOCAB = 200;

export interface VocabularyProfile {
  id: string;
  first_name?: string | null;
  city?: string | null;
  show_city?: boolean | null;
  interests?: unknown;
}

export function callVocabulary(input: {
  me: string;
  profiles: VocabularyProfile[];
  notebook: unknown[];
  expressions: unknown[];
}): string[] {
  const vocab = new Set<string>();
  const add = (w: unknown) => {
    if (typeof w !== "string") return;
    const t = w.trim();
    if (t.length >= 2 && t.length <= 60) vocab.add(t);
  };
  for (const p of input.profiles) {
    add(p.first_name);
    if (p.id === input.me || p.show_city) add(p.city);
    if (Array.isArray(p.interests)) p.interests.forEach(add);
  }
  input.notebook.forEach(add);
  input.expressions.forEach(add);
  return [...vocab].slice(0, MAX_VOCAB);
}
