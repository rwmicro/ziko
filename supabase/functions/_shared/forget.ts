// Supprimer un compte pour de bon : fichiers (discussions, profil, publications), discussions, puis le compte lui-même
// (profil, langues, appareils, préférences et notifications partent avec, par cascade).
import type { SupabaseClient } from "npm:@supabase/supabase-js@2.120.0";

export const MEDIA_BUCKET = "chat-media";
/** Rangés par personne : photos et voix du profil, publications, selfie de vérification. */
const PERSONAL_BUCKETS = ["post-media", "selfies"];
const PAGE = 100;

/** Chemins « <dossier>/<fichier> » d'une page de liste du stockage. */
export function mediaPaths(folder: string, files: { name: string }[]): string[] {
  return files.filter((f) => f.name && !f.name.includes("/")).map((f) => `${folder}/${f.name}`);
}

/** Efface tous les fichiers d'un dossier, page par page : chaque tour retire ce qu'il vient de lister. */
async function emptyFolder(db: SupabaseClient, bucket: string, folder: string): Promise<void> {
  for (;;) {
    const list = await db.storage.from(bucket).list(folder, { limit: PAGE });
    if (list.error) throw new Error(list.error.message);
    const paths = mediaPaths(folder, list.data ?? []);
    if (paths.length === 0) return;
    const removed = await db.storage.from(bucket).remove(paths);
    if (removed.error) throw new Error(removed.error.message);
    if (paths.length < PAGE) return;
  }
}

export async function forget(db: SupabaseClient, userId: string): Promise<void> {
  const convs = await db.rpc("account_conversations", { p_user: userId });
  if (convs.error) throw new Error(convs.error.message);
  for (const conversation of (convs.data ?? []) as string[]) await emptyFolder(db, MEDIA_BUCKET, conversation);
  for (const bucket of PERSONAL_BUCKETS) await emptyFolder(db, bucket, userId);

  const data = await db.rpc("forget_account_data", { p_user: userId });
  if (data.error) throw new Error(data.error.message);

  const user = await db.auth.admin.deleteUser(userId);
  if (user.error && user.error.status !== 404) throw new Error(user.error.message);
}
