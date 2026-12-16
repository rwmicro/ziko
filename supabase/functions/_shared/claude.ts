// Un appel Claude qui renvoie du JSON conforme à un schéma (output_config.format).
// Opus 5.5 réfléchit toujours un peu : max_tokens laisse de la place, et une réponse coupée
// ou refusée (stop_reason autre que end_turn) est une erreur, pas du JSON à moitié écrit.

export class ClaudeError extends Error {}

export async function askClaudeJson(opts: {
  apiKey: string;
  model: string;
  system: string;
  user: string;
  schema: Record<string, unknown>;
  maxTokens?: number;
}): Promise<unknown> {
  const res = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: {
      "x-api-key": opts.apiKey,
      "anthropic-version": "2023-06-01",
      "content-type": "application/json",
    },
    body: JSON.stringify({
      model: opts.model,
      max_tokens: opts.maxTokens ?? 1024,
      system: opts.system,
      messages: [{ role: "user", content: opts.user }],
      output_config: { effort: "low", format: { type: "json_schema", schema: opts.schema } },
    }),
  });
  if (!res.ok) throw new ClaudeError(`anthropic_${res.status}`);
  const data = await res.json() as { stop_reason?: string; content?: { type?: string; text?: string }[] };
  if (data.stop_reason !== "end_turn") throw new ClaudeError(`anthropic_${data.stop_reason ?? "unknown"}`);
  const text = data.content?.find((b) => b.type === "text")?.text;
  if (!text) throw new ClaudeError("anthropic_empty");
  return JSON.parse(text);
}
