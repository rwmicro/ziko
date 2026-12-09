// Ziko Plus : la seule porte d'entrée de l'abonnement dans la base.
//
// - POST /plus (jeton de la personne) : l'app vient d'acheter ou de restaurer. Elle envoie
//   l'identifiant de l'achat ; le serveur le relit chez Apple ou Google, vérifie qu'il est
//   bien attaché à ce compte, puis l'enregistre. Un cadeau va à partnerId.
// - POST /plus/apple : notifications App Store Server V2 (renouvellement, résiliation, remboursement…).
// - POST /plus/google : notifications Google Play (RTDN via Pub/Sub, en push authentifié par un
//   jeton OIDC de Google ; voir _shared/pubsub.ts).
//
// Une notification n'est qu'un signal : l'état est toujours relu chez le magasin.
import { createClient, type SupabaseClient } from "npm:@supabase/supabase-js@2.120.0";
import { adminClient, json } from "../_shared/db.ts";
import {
  appleConfigured,
  appleOneTime,
  appleSubscription,
  appleTransaction,
  giftMonthsOf,
  jwsPayload,
  planOf,
  playAcknowledge,
  playConfigured,
  playConsume,
  playOneTime,
  playSubscription,
  type SubscriptionState,
} from "../_shared/stores.ts";
import { isUuid } from "../_shared/livekit.ts";
import { authorizeRtdn } from "../_shared/pubsub.ts";

type Platform = "ios" | "android";

interface AppRequest {
  platform?: Platform;
  productId?: string;
  transactionId?: string;
  purchaseToken?: string;
  partnerId?: string;
}

class Refused extends Error {}

async function recordSubscription(db: SupabaseClient, user: string, platform: Platform, s: SubscriptionState) {
  const { error } = await db.rpc("plus_record_subscription", {
    p_user: user,
    p_platform: platform,
    p_store_id: s.storeId,
    p_product: s.productId,
    p_plan: s.plan,
    p_status: s.status,
    p_expires: s.expiresAt,
    p_trial_ends: s.trialEndsAt,
    p_renews: s.renews,
    p_renewal_price: s.renewalPrice,
    p_paused_until: s.pausedUntil,
  });
  if (error) {
    if (/another account/.test(error.message)) throw new Refused("receipt belongs to another account");
    throw new Error(error.message);
  }
  await db.from("store_receipts").upsert(
    { platform, transaction_id: s.storeId, user_id: user, product_id: s.productId, kind: "subscription" },
    { onConflict: "platform,transaction_id", ignoreDuplicates: true },
  );
}

/** Le compte que le magasin associe à l'achat doit être celui qui appelle. */
function sameAccount(accountId: string | null, user: string) {
  if (accountId && accountId !== user.toLowerCase()) throw new Refused("purchase made by another account");
}

/** Qui possède cet abonnement, quand la notification ne porte pas le compte. */
async function ownerOf(db: SupabaseClient, platform: Platform, s: SubscriptionState): Promise<string | null> {
  if (s.accountId && isUuid(s.accountId)) return s.accountId;
  const { data } = await db.from("subscriptions").select("user_id").eq("platform", platform).eq("store_id", s.storeId)
    .maybeSingle();
  return (data?.user_id as string | undefined) ?? null;
}

async function verifySubscription(db: SupabaseClient, user: string, req: AppRequest): Promise<Response> {
  if (req.platform === "ios") {
    const tx = await appleTransaction(req.transactionId!);
    sameAccount(tx.appAccountToken?.toLowerCase() ?? null, user);
    const state = await appleSubscription(tx.originalTransactionId);
    if (!state) throw new Refused("unknown product");
    await recordSubscription(db, user, "ios", state);
    return json({ status: state.status });
  }
  const { state, raw } = await playSubscription(req.purchaseToken!);
  if (!state) throw new Refused("unknown product");
  sameAccount(state.accountId, user);
  await recordSubscription(db, user, "android", state);
  if (raw.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING") await playAcknowledge(state.productId, state.storeId);
  return json({ status: state.status });
}

async function verifyGift(db: SupabaseClient, asUser: SupabaseClient, user: string, req: AppRequest): Promise<Response> {
  const partner = req.partnerId ?? "";
  if (!isUuid(partner)) throw new Refused("invalid partner");
  const allowed = await asUser.rpc("can_gift_plus", { partner });
  if (allowed.error || allowed.data !== true) throw new Refused("invalid partner");

  const purchase = req.platform === "ios"
    ? appleOneTime(await appleTransaction(req.transactionId!))
    : await playOneTime(req.productId!, req.purchaseToken!);
  if (!purchase || !purchase.valid) throw new Refused("invalid purchase");
  sameAccount(purchase.accountId, user);

  const platform = req.platform!;
  const { data, error } = await db.rpc("plus_record_gift", {
    p_platform: platform,
    p_transaction_id: purchase.transactionId,
    p_from: user,
    p_to: partner,
    p_months: purchase.months,
  });
  if (error) throw new Error(error.message);
  await db.from("store_receipts").upsert(
    {
      platform,
      transaction_id: purchase.transactionId,
      user_id: user,
      product_id: purchase.productId,
      kind: "gift",
      recipient_id: partner,
    },
    { onConflict: "platform,transaction_id", ignoreDuplicates: true },
  );
  if (platform === "android") await playConsume(purchase.productId, req.purchaseToken!);
  return json({ gift: data });
}

async function fromApp(req: Request, db: SupabaseClient): Promise<Response> {
  const auth = req.headers.get("Authorization") ?? "";
  const token = auth.replace(/^Bearer\s+/i, "");
  if (!token) return json({ error: "unauthorized" }, 401);
  const { data, error } = await db.auth.getUser(token);
  if (error || !data.user) return json({ error: "unauthorized" }, 401);
  const user = data.user.id;

  const body = await req.json().catch(() => ({})) as AppRequest;
  const productId = body.productId ?? "";
  if (body.platform === "ios") {
    if (!appleConfigured()) return json({ error: "store not configured" }, 503);
    if (!body.transactionId || !/^\d{1,30}$/.test(body.transactionId)) return json({ error: "invalid purchase" }, 400);
  } else if (body.platform === "android") {
    if (!playConfigured()) return json({ error: "store not configured" }, 503);
    if (!body.purchaseToken || body.purchaseToken.length > 4096 || !productId) {
      return json({ error: "invalid purchase" }, 400);
    }
  } else {
    return json({ error: "invalid platform" }, 400);
  }

  const asUser = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: `Bearer ${token}` } },
  });
  try {
    // Sur iPhone, le produit se lit dans la transaction ; productId sert d'indice pour aiguiller.
    const gift = giftMonthsOf(productId) != null;
    if (gift) return await verifyGift(db, asUser, user, body);
    if (body.platform === "android" && !planOf(productId)) return json({ error: "unknown product" }, 400);
    return await verifySubscription(db, user, body);
  } catch (e) {
    if (e instanceof Refused) return json({ error: e.message }, 403);
    console.error("plus verify:", (e as Error).message);
    return json({ error: "store unavailable" }, 502);
  }
}

/** App Store Server Notifications V2 : on relit l'abonnement chez Apple. */
async function fromApple(req: Request, db: SupabaseClient): Promise<Response> {
  if (!appleConfigured()) return json({ error: "store not configured" }, 503);
  const body = await req.json().catch(() => null) as { signedPayload?: string } | null;
  if (!body?.signedPayload) return json({ error: "bad request" }, 400);
  const note = jwsPayload<{ notificationType?: string; data?: { signedTransactionInfo?: string } }>(body.signedPayload);
  const signed = note.data?.signedTransactionInfo;
  if (!signed) return json({ ignored: note.notificationType ?? "unknown" });
  const hinted = jwsPayload<{ originalTransactionId?: string; productId?: string }>(signed);
  if (!hinted.originalTransactionId || !planOf(hinted.productId ?? "")) {
    return json({ ignored: note.notificationType ?? "unknown" });
  }
  try {
    const state = await appleSubscription(hinted.originalTransactionId);
    if (!state) return json({ ignored: "unknown product" });
    const user = await ownerOf(db, "ios", state);
    if (!user) return json({ ignored: "unknown account" });
    await recordSubscription(db, user, "ios", state);
    return json({ ok: true });
  } catch (e) {
    if (e instanceof Refused) return json({ ignored: e.message });
    console.error("apple notification:", (e as Error).message);
    return json({ error: "retry" }, 500); // Apple réessaie plus tard.
  }
}

/** Google Play RTDN : le message Pub/Sub donne le jeton d'achat, on relit l'abonnement chez Google. */
async function fromGoogle(req: Request, db: SupabaseClient): Promise<Response> {
  if (!playConfigured()) return json({ error: "store not configured" }, 503);
  const refused = await authorizeRtdn(req);
  if (refused === "not configured") return json({ error: "store not configured" }, 503);
  if (refused) {
    console.warn("google notification refused:", refused);
    return json({ error: "unauthorized" }, 401);
  }
  const body = await req.json().catch(() => null) as { message?: { data?: string } } | null;
  let note: { subscriptionNotification?: { purchaseToken?: string } } = {};
  try {
    note = JSON.parse(atob(body?.message?.data ?? ""));
  } catch {
    return json({ ignored: "bad message" });
  }
  const token = note.subscriptionNotification?.purchaseToken;
  if (!token) return json({ ignored: "not a subscription" });
  try {
    const { state, raw } = await playSubscription(token);
    if (!state) return json({ ignored: "unknown product" });
    const user = await ownerOf(db, "android", state);
    if (!user) return json({ ignored: "unknown account" });
    await recordSubscription(db, user, "android", state);
    if (raw.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING" && state.status !== "expired") {
      await playAcknowledge(state.productId, state.storeId);
    }
    return json({ ok: true });
  } catch (e) {
    if (e instanceof Refused) return json({ ignored: e.message });
    console.error("google notification:", (e as Error).message);
    return json({ error: "retry" }, 500); // Pub/Sub réessaie plus tard.
  }
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  const db = adminClient();
  const path = new URL(req.url).pathname;
  if (path.endsWith("/apple")) return await fromApple(req, db);
  if (path.endsWith("/google")) return await fromGoogle(req, db);
  return await fromApp(req, db);
});
