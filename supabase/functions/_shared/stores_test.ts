// deno test supabase/functions/_shared
import assert from "node:assert/strict";
import { appleOneTime, appleState, formatPrice, giftMonthsOf, jwsPayload, planOf, playState } from "./stores.ts";
import { base64url } from "./fcm.ts";

const tx = {
  transactionId: "2000000222",
  originalTransactionId: "2000000111",
  bundleId: "app.kiko",
  productId: "app.kiko.plus.yearly",
  type: "Auto-Renewable Subscription",
  expiresDate: Date.UTC(2027, 0, 10),
  appAccountToken: "6F9619FF-8B86-D011-B42D-00C04FC964FF",
};

Deno.test("produits : formules et cadeaux", () => {
  assert.equal(planOf("app.kiko.plus.duo"), "duo");
  assert.equal(planOf("app.kiko.plus.gift.3m"), null);
  assert.equal(giftMonthsOf("app.kiko.plus.gift.3m"), 3);
  assert.equal(giftMonthsOf("app.kiko.plus.yearly"), null);
});

Deno.test("prix au format français", () => {
  assert.equal(formatPrice(59.99, "EUR"), "59,99 €");
});

Deno.test("JWS : la charge utile se lit", () => {
  const jws = `${base64url("{}")}.${base64url(JSON.stringify({ productId: "é" }))}.sig`;
  assert.equal(jwsPayload<{ productId: string }>(jws).productId, "é");
});

Deno.test("Apple : essai gratuit actif, renouvellement à 59,99 €", () => {
  const s = appleState(1, { ...tx, offerType: 1 }, { autoRenewStatus: 1, renewalPrice: 59990, currency: "EUR" })!;
  assert.equal(s.status, "trial");
  assert.equal(s.plan, "yearly");
  assert.equal(s.storeId, "2000000111");
  assert.equal(s.renews, true);
  assert.equal(s.renewalPrice, "59,99 €");
  assert.equal(s.trialEndsAt, "2027-01-10T00:00:00.000Z");
  assert.equal(s.accountId, "6f9619ff-8b86-d011-b42d-00c04fc964ff");
});

Deno.test("Apple : résilié mais encore payé, grâce, remboursé", () => {
  assert.equal(appleState(1, tx, { autoRenewStatus: 0 })!.renews, false);
  assert.equal(appleState(1, tx, { autoRenewStatus: 0 })!.status, "active");
  const grace = appleState(4, tx, { gracePeriodExpiresDate: Date.UTC(2027, 0, 26) })!;
  assert.equal(grace.status, "grace");
  assert.equal(grace.expiresAt, "2027-01-26T00:00:00.000Z");
  assert.equal(appleState(1, { ...tx, revocationDate: 1 }, {})!.status, "expired");
  assert.equal(appleState(3, tx, {})!.status, "expired");
  assert.equal(appleState(1, { ...tx, productId: "autre" }, {}), null);
});

Deno.test("Apple : un cadeau remboursé n'est pas valable", () => {
  const gift = { ...tx, productId: "app.kiko.plus.gift.1m", type: "Consumable" };
  assert.equal(appleOneTime(gift)!.months, 1);
  assert.equal(appleOneTime({ ...gift, revocationDate: 1 })!.valid, false);
  assert.equal(appleOneTime(tx), null);
});

Deno.test("Google : états d'abonnement", () => {
  const base = {
    subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
    externalAccountIdentifiers: { obfuscatedExternalAccountId: "6f9619ff-8b86-d011-b42d-00c04fc964ff" },
    lineItems: [{
      productId: "app.kiko.plus.monthly",
      expiryTime: "2027-01-10T00:00:00Z",
      autoRenewingPlan: { autoRenewEnabled: true, recurringPrice: { currencyCode: "EUR", units: "7", nanos: 990000000 } },
    }],
  };
  const active = playState("tok", base)!;
  assert.equal(active.status, "active");
  assert.equal(active.plan, "monthly");
  assert.equal(active.renewalPrice, "7,99 €");
  assert.equal(active.accountId, "6f9619ff-8b86-d011-b42d-00c04fc964ff");
  const trial = playState("tok", { ...base, lineItems: [{ ...base.lineItems[0], offerPhase: { freeTrial: {} } }] })!;
  assert.equal(trial.status, "trial");
  const cancelled = playState("tok", { ...base, subscriptionState: "SUBSCRIPTION_STATE_CANCELED" })!;
  assert.equal(cancelled.status, "active");
  assert.equal(cancelled.renews, false);
  assert.equal(playState("tok", { ...base, subscriptionState: "SUBSCRIPTION_STATE_ON_HOLD" })!.status, "expired");
  const paused = playState("tok", {
    ...base,
    subscriptionState: "SUBSCRIPTION_STATE_PAUSED",
    pausedStateContext: { autoResumeTime: "2027-02-10T00:00:00Z" },
  })!;
  assert.equal(paused.status, "paused");
  assert.equal(paused.pausedUntil, "2027-02-10T00:00:00.000Z");
});
