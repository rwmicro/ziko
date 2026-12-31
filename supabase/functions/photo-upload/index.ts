// Range une photo (profil, publication, message) après l'avoir contrôlée et nettoyée. C'est le seul chemin : la base
// refuse une photo qui n'est pas passée par ici (supabase/migrations/20270108000000_photo_uploads.sql).
//
// POST ?bucket=post-media&path=<dossier>/<nom>.jpg, le corps est le JPEG, avec le jeton de la personne connectée.
import { createClient } from "npm:@supabase/supabase-js@2.120.0";
import { adminClient } from "../_shared/db.ts";
import { cleanJpeg, MAX_PHOTO_BYTES, PhotoError } from "../_shared/jpeg.ts";

// L'aperçu web appelle la fonction depuis le navigateur.
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info, x-region",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function reply(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { headers: cors });
  if (req.method !== "POST") return reply({ error: "method not allowed" }, 405);
  const authorization = req.headers.get("Authorization");
  if (!authorization) return reply({ error: "unauthorized" }, 401);

  const query = new URL(req.url).searchParams;
  const bucket = query.get("bucket") ?? "";
  const path = query.get("path") ?? "";
  if (Number(req.headers.get("Content-Length") ?? 0) > MAX_PHOTO_BYTES) return reply({ error: "photo_invalid" }, 413);

  // Avec le jeton de la personne : c'est la base qui dit si elle peut écrire dans ce dossier, et combien de fois.
  const person = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: authorization } },
  });
  const slot = await person.rpc("reserve_photo", { p_bucket: bucket, p_path: path });
  if (slot.error) return reply({ error: slot.error.message }, refusal(slot.status));
  if (slot.data === true) return reply({ ok: true }); // un envoi rejoué : déjà rangée

  let photo: Uint8Array<ArrayBuffer>;
  try {
    photo = cleanJpeg(new Uint8Array(await req.arrayBuffer())).bytes;
  } catch (e) {
    if (!(e instanceof PhotoError)) throw e;
    return reply({ error: "photo_invalid", detail: e.message }, 422);
  }

  const db = adminClient();
  const stored = await db.storage.from(bucket).upload(path, photo, { contentType: "image/jpeg", upsert: true });
  if (stored.error) return reply({ error: stored.error.message }, 502);
  const marked = await db.from("photo_uploads").update({ checked_at: new Date().toISOString() })
    .eq("bucket_id", bucket).eq("path", path);
  if (marked.error) return reply({ error: marked.error.message }, 502);
  return reply({ ok: true });
});

/** Trop d'envois (429), jeton refusé (401) et panne gardent leur code ; une règle non respectée devient 403. */
function refusal(status: number): number {
  return status === 429 || status === 401 || status >= 500 ? status : 403;
}
