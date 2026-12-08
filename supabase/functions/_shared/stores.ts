// Ziko Plus : lecture des achats chez Apple (App Store Server API) et chez Google
// (Google Play Developer API). Le serveur ne croit jamais l'app ni une notification sur parole :
// il redemande toujours l'état de l'achat au magasin, avec ses propres clés.
//
// Secrets (aucun n'est dans le dépôt, voir docs/ziko-plus-stores.md) :
// - APPLE_ISSUER_ID, APPLE_KEY_ID, APPLE_PRIVATE_KEY (clé .p8 « In-App Purchase »), APPLE_BUNDLE_ID ;
// - GOOGLE_PLAY_SERVICE_ACCOUNT (JSON du compte de service), PLAY_PACKAGE_NAME.

import { base64url, pemToDer } from "./fcm.ts";

export type Plan = "monthly" | "yearly" | "duo";
export type Status = "trial" | "active" | "grace" | "paused" | "expired";

/** Les produits vendus, identiques dans les deux magasins. */
export const PRODUCTS: Record<string, { plan: Plan } | { giftMonths: 1 | 3 }> = {
  "app.ziko.plus.monthly": { plan: "monthly" },
  "app.ziko.plus.yearly": { plan: "yearly" },
  "app.ziko.plus.duo": { plan: "duo" },
  "app.ziko.plus.gift.1m": { giftMonths: 1 },
  "app.ziko.plus.gift.3m": { giftMonths: 3 },
};

/** Ce que la base enregistre d'un abonnement (plus_record_subscription). */
export interface SubscriptionState {
  storeId: string;
  productId: string;
  plan: Plan;
  status: Status;
  expiresAt: string | null;
  trialEndsAt: string | null;
  renews: boolean;
  renewalPrice: string | null;
  pausedUntil: string | null;
  /** Le compte Ziko que l'app a attaché à l'achat (appAccountToken, obfuscatedAccountId). */
  accountId: string | null;
}

/** Un achat ponctuel (cadeau) vérifié. */
export interface OneTimePurchase {
  transactionId: string;
  productId: string;
  months: 1 | 3;
  accountId: string | null;
  valid: boolean;
}

export function planOf(productId: string): Plan | null {
  const p = PRODUCTS[productId];
  return p && "plan" in p ? p.plan : null;
}

export function giftMonthsOf(productId: string): 1 | 3 | null {
  const p = PRODUCTS[productId];
  return p && "giftMonths" in p ? p.giftMonths : null;
}

/** « 59,99 € » : le prix comme l'app l'affiche. */
export function formatPrice(amount: number, currency: string): string {
  return new Intl.NumberFormat("fr-FR", { style: "currency", currency }).format(amount).replace(/ | /g, " ");
}

function iso(ms: number | string | undefined | null): string | null {
  if (ms == null || ms === "") return null;
  const d = new Date(typeof ms === "string" && /^\d+$/.test(ms) ? Number(ms) : ms);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}

/** La charge utile d'un JWS d'Apple. Il vient de l'API d'Apple, appelée par nous en TLS. */
export function jwsPayload<T>(jws: string): T {
  const part = jws.split(".")[1];
  if (!part) throw new Error("JWS invalide");
  const b64 = part.replaceAll("-", "+").replaceAll("_", "/");
  const bytes = Uint8Array.from(atob(b64 + "=".repeat((4 - (b64.length % 4)) % 4)), (c) => c.charCodeAt(0));
  return JSON.parse(new TextDecoder().decode(bytes)) as T;
}

// ---------------------------------------------------------------------------
// Apple
// ---------------------------------------------------------------------------

export interface AppleTransaction {
  transactionId: string;
  originalTransactionId: string;
  bundleId: string;
  productId: string;
  type: string;
  expiresDate?: number;
  revocationDate?: number;
  appAccountToken?: string;
  offerType?: number;
  offerDiscountType?: string;
  environment?: string;
}

export interface AppleRenewal {
  autoRenewStatus?: number;
  autoRenewProductId?: string;
  renewalPrice?: number;
  currency?: string;
  gracePeriodExpiresDate?: number;
}

export function appleConfigured(): boolean {
  return ["APPLE_ISSUER_ID", "APPLE_KEY_ID", "APPLE_PRIVATE_KEY", "APPLE_BUNDLE_ID"].every((k) => Deno.env.get(k));
}

export function appleBundleId(): string {
  return Deno.env.get("APPLE_BUNDLE_ID") ?? "";
}

let appleJwt: { token: string; issued: number } | null = null;

async function appleToken(): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (appleJwt && now - appleJwt.issued < 30 * 60) return appleJwt.token;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(Deno.env.get("APPLE_PRIVATE_KEY")!),
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );
  const unsigned = `${base64url(JSON.stringify({ alg: "ES256", kid: Deno.env.get("APPLE_KEY_ID"), typ: "JWT" }))}.${
    base64url(JSON.stringify({
      iss: Deno.env.get("APPLE_ISSUER_ID"),
      iat: now,
      exp: now + 45 * 60,
      aud: "appstoreconnect-v1",
      bid: appleBundleId(),
    }))
  }`;
  const signature = new Uint8Array(
    await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, new TextEncoder().encode(unsigned)),
  );
  appleJwt = { token: `${unsigned}.${base64url(signature)}`, issued: now };
  return appleJwt.token;
}

/** Production d'abord ; un achat de test (TestFlight, Xcode) répond 404 et passe par le bac à sable. */
async function appleGet<T>(path: string): Promise<T> {
  const headers = { authorization: `Bearer ${await appleToken()}` };
  for (const host of ["api.storekit.itunes.apple.com", "api.storekit-sandbox.itunes.apple.com"]) {
    const res = await fetch(`https://${host}${path}`, { headers });
    if (res.ok) return await res.json() as T;
    const text = await res.text();
    if (res.status !== 404) throw new Error(`App Store HTTP ${res.status} ${text.slice(0, 200)}`);
  }
  throw new Error("Achat introuvable chez Apple");
}

export async function appleTransaction(transactionId: string): Promise<AppleTransaction> {
  const { signedTransactionInfo } = await appleGet<{ signedTransactionInfo: string }>(
    `/inApps/v1/transactions/${encodeURIComponent(transactionId)}`,
  );
  const tx = jwsPayload<AppleTransaction>(signedTransactionInfo);
  if (tx.bundleId !== appleBundleId()) throw new Error("Achat d'une autre app");
  return tx;
}

interface AppleStatusResponse {
  data?: {
    lastTransactions?: { originalTransactionId: string; status: number; signedTransactionInfo: string; signedRenewalInfo: string }[];
  }[];
}

/** Statut Apple : 1 actif, 2 expiré, 3 nouvel essai de paiement, 4 délai de grâce, 5 remboursé. */
export function appleState(status: number, tx: AppleTransaction, renewal: AppleRenewal): SubscriptionState | null {
  const plan = planOf(tx.productId);
  if (!plan) return null;
  const trial = tx.offerType === 1 && (tx.offerDiscountType ?? "FREE_TRIAL") === "FREE_TRIAL";
  const mapped: Status = status === 1 ? (trial ? "trial" : "active") : status === 4 ? "grace" : "expired";
  const expires = status === 4 && renewal.gracePeriodExpiresDate ? renewal.gracePeriodExpiresDate : tx.expiresDate;
  return {
    storeId: tx.originalTransactionId,
    productId: tx.productId,
    plan,
    status: tx.revocationDate ? "expired" : mapped,
    expiresAt: iso(expires),
    trialEndsAt: trial ? iso(tx.expiresDate) : null,
    renews: renewal.autoRenewStatus === 1,
    renewalPrice: renewal.renewalPrice != null && renewal.currency
      ? formatPrice(renewal.renewalPrice / 1000, renewal.currency)
      : null,
    pausedUntil: null,
    accountId: tx.appAccountToken?.toLowerCase() ?? null,
  };
}

export async function appleSubscription(transactionId: string): Promise<SubscriptionState | null> {
  const res = await appleGet<AppleStatusResponse>(`/inApps/v1/subscriptions/${encodeURIComponent(transactionId)}`);
  for (const group of res.data ?? []) {
    for (const last of group.lastTransactions ?? []) {
      const tx = jwsPayload<AppleTransaction>(last.signedTransactionInfo);
      if (tx.bundleId !== appleBundleId()) continue;
      const state = appleState(last.status, tx, jwsPayload<AppleRenewal>(last.signedRenewalInfo));
      if (state) return state;
    }
  }
  return null;
}

export function appleOneTime(tx: AppleTransaction): OneTimePurchase | null {
  const months = giftMonthsOf(tx.productId);
  if (!months) return null;
  return {
    transactionId: tx.transactionId,
    productId: tx.productId,
    months,
    accountId: tx.appAccountToken?.toLowerCase() ?? null,
    valid: !tx.revocationDate,
  };
}

// ---------------------------------------------------------------------------
// Google Play
// ---------------------------------------------------------------------------

interface PlayAccount {
  client_email: string;
  private_key: string;
  token_uri?: string;
}

export function playConfigured(): boolean {
  return Boolean(Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT") && Deno.env.get("PLAY_PACKAGE_NAME"));
}

let playOAuth: { token: string; expires: number } | null = null;

async function playToken(): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (playOAuth && playOAuth.expires > now + 60) return playOAuth.token;
  const sa = JSON.parse(Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT")!) as PlayAccount;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const tokenUri = sa.token_uri ?? "https://oauth2.googleapis.com/token";
  const unsigned = `${base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }))}.${
    base64url(JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/androidpublisher",
      aud: tokenUri,
      iat: now,
      exp: now + 3600,
    }))
  }`;
  const signature = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)));
  const res = await fetch(tokenUri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${base64url(signature)}`,
    }),
  });
  if (!res.ok) throw new Error(`OAuth Google Play : HTTP ${res.status} ${await res.text()}`);
  const body = await res.json();
  playOAuth = { token: body.access_token, expires: now + (body.expires_in ?? 3600) };
  return playOAuth.token;
}

async function play<T>(path: string, method = "GET"): Promise<T> {
  const pkg = encodeURIComponent(Deno.env.get("PLAY_PACKAGE_NAME")!);
  const res = await fetch(`https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${pkg}${path}`, {
    method,
    headers: { authorization: `Bearer ${await playToken()}` },
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`Google Play HTTP ${res.status} ${text.slice(0, 200)}`);
  return (text ? JSON.parse(text) : {}) as T;
}

export interface PlaySubscription {
  subscriptionState: string;
  acknowledgementState?: string;
  linkedPurchaseToken?: string;
  externalAccountIdentifiers?: { obfuscatedExternalAccountId?: string };
  pausedStateContext?: { autoResumeTime?: string };
  lineItems?: {
    productId: string;
    expiryTime?: string;
    autoRenewingPlan?: {
      autoRenewEnabled?: boolean;
      recurringPrice?: { currencyCode?: string; units?: string; nanos?: number };
    };
    offerPhase?: { freeTrial?: Record<string, never> };
    offerDetails?: { offerId?: string; offerTags?: string[] };
  }[];
}

export function playState(token: string, sub: PlaySubscription): SubscriptionState | null {
  const item = sub.lineItems?.find((l) => planOf(l.productId));
  if (!item) return null;
  const plan = planOf(item.productId)!;
  const trial = item.offerPhase?.freeTrial != null || (item.offerDetails?.offerTags ?? []).includes("trial");
  const status: Status = (() => {
    switch (sub.subscriptionState) {
      case "SUBSCRIPTION_STATE_ACTIVE":
      case "SUBSCRIPTION_STATE_CANCELED":
        return trial ? "trial" : "active";
      case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
        return "grace";
      case "SUBSCRIPTION_STATE_PAUSED":
        return "paused";
      default:
        return "expired";
    }
  })();
  const price = item.autoRenewingPlan?.recurringPrice;
  const amount = price ? Number(price.units ?? 0) + (price.nanos ?? 0) / 1e9 : null;
  return {
    storeId: token,
    productId: item.productId,
    plan,
    status,
    expiresAt: iso(item.expiryTime),
    trialEndsAt: trial ? iso(item.expiryTime) : null,
    renews: sub.subscriptionState !== "SUBSCRIPTION_STATE_CANCELED" && item.autoRenewingPlan?.autoRenewEnabled === true,
    renewalPrice: amount != null && price?.currencyCode ? formatPrice(amount, price.currencyCode) : null,
    pausedUntil: iso(sub.pausedStateContext?.autoResumeTime),
    accountId: sub.externalAccountIdentifiers?.obfuscatedExternalAccountId?.toLowerCase() ?? null,
  };
}

export async function playSubscription(token: string): Promise<{ state: SubscriptionState | null; raw: PlaySubscription }> {
  const raw = await play<PlaySubscription>(`/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`);
  return { state: playState(token, raw), raw };
}

/** Google rembourse un achat non confirmé sous 3 jours : on confirme dès qu'il est enregistré. */
export async function playAcknowledge(productId: string, token: string): Promise<void> {
  await play(
    `/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`,
    "POST",
  );
}

interface PlayProduct {
  purchaseState?: number;
  consumptionState?: number;
  orderId?: string;
  obfuscatedExternalAccountId?: string;
}

export async function playOneTime(productId: string, token: string): Promise<OneTimePurchase | null> {
  const months = giftMonthsOf(productId);
  if (!months) return null;
  const p = await play<PlayProduct>(
    `/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}`,
  );
  return {
    transactionId: p.orderId ?? token,
    productId,
    months,
    accountId: p.obfuscatedExternalAccountId?.toLowerCase() ?? null,
    valid: p.purchaseState === 0,
  };
}

/** Un cadeau consommé peut être racheté pour quelqu'un d'autre. */
export async function playConsume(productId: string, token: string): Promise<void> {
  await play(`/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:consume`, "POST");
}
