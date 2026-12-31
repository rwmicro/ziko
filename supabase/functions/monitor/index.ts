// Les sondes que la base ne peut pas mesurer seule : elle réveille cette fonction toutes les 5 minutes
// (secret Vault, comme push et reminders). Chaque mesure est rangée par record_probe.
import type { SupabaseClient } from "npm:@supabase/supabase-js@2.120.0";
import { adminClient, authorized, json } from "../_shared/db.ts";
import { apiBase } from "../_shared/livekit.ts";
import { deeplQuota, latency, type Measure, photoQuota } from "../_shared/probes.ts";

const TimeoutMs = 8_000;

Deno.serve(async (req) => {
  const db = adminClient();
  if (!(await authorized(req, db))) return json({ error: "unauthorized" }, 401);

  const base = Deno.env.get("SUPABASE_URL")!;
  const key = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const headers = { apikey: key };
  const livekit = Deno.env.get("LIVEKIT_URL");
  const deepl = Deno.env.get("DEEPL_API_KEY");

  const jobs: Promise<[string, Measure]>[] = [
    named("auth", ping(`${base}/auth/v1/health`, headers)),
    named("storage", ping(`${base}/storage/v1/status`, headers)),
    named("realtime", ping(`${base}/realtime/v1/api/ping`, headers)),
    named("domain", ping("https://ziko.help")),
  ];
  if (livekit) jobs.push(named("livekit", ping(apiBase(livekit))));
  if (deepl) jobs.push(named("q-deepl", quota(deepl)));
  if (Deno.env.get("GOOGLE_VISION_API_KEY")) jobs.push(named("q-photos", photoScans(db)));

  // Cette ligne prouve que les fonctions Edge répondent : la base s'inquiète si elle n'arrive plus.
  const started = Date.now();
  const results = await Promise.all(jobs);
  results.push(["edge", { state: "ok", value: "répond", sub: `${results.length} contrôles en ${Date.now() - started} ms` }]);

  const failed: string[] = [];
  for (const [id, m] of results) {
    const { error } = await db.rpc("record_probe", {
      p_id: id,
      p_state: m.state,
      p_value: m.value,
      p_sub: m.sub,
      p_usage: m.usage ?? null,
      p_ms: m.ms ?? null,
    });
    if (error) failed.push(id);
  }
  return json({ measured: results.length - failed.length, failed }, failed.length ? 500 : 200);
});

async function named(id: string, measure: Promise<Measure>): Promise<[string, Measure]> {
  return [id, await measure];
}

/** Une réponse, même un refus (401, 404), prouve que le service est debout ; une erreur 5xx ou un silence, non. */
async function ping(url: string, headers: Record<string, string> = {}): Promise<Measure> {
  const started = Date.now();
  try {
    const res = await fetch(url, { headers, signal: AbortSignal.timeout(TimeoutMs) });
    await res.body?.cancel();
    return latency(res.status, Date.now() - started);
  } catch {
    return latency(null, Date.now() - started);
  }
}

async function quota(key: string): Promise<Measure> {
  // Les clés gratuites finissent par « :fx » et ont leur propre adresse.
  const host = key.endsWith(":fx") ? "api-free.deepl.com" : "api.deepl.com";
  try {
    const res = await fetch(`https://${host}/v2/usage`, {
      headers: { Authorization: `DeepL-Auth-Key ${key}` },
      signal: AbortSignal.timeout(TimeoutMs),
    });
    if (!res.ok) {
      await res.body?.cancel();
      return deeplQuota(null);
    }
    return deeplQuota(await res.json());
  } catch {
    return deeplQuota(null);
  }
}

async function photoScans(db: SupabaseClient): Promise<Measure> {
  const { data } = await db.rpc("photo_scan_usage").maybeSingle();
  return photoQuota(data as Parameters<typeof photoQuota>[0]);
}
