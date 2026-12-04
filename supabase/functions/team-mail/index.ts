// E-mails de l'équipe : alertes métier (choisies « e-mail » dans Rapports et alertes) et rapport du lundi.
// - Appelée chaque heure par la base (secret rangé dans Vault) : envoie ce qui est dû.
// - Appelée depuis le dashboard avec le jeton d'un membre de l'équipe : lui envoie le rapport de la semaine.
// Secrets : BREVO_API_KEY (comme delete-account), DASHBOARD_URL facultatif (lien dans l'e-mail).
import { createClient } from "npm:@supabase/supabase-js@2.120.0";
import { adminClient, authorized, json } from "../_shared/db.ts";
import { mailConfigured, sendMail } from "../_shared/mail.ts";
import { alertMail, isReportTime, weeklyReport, type WeeklyData } from "../_shared/report.ts";

const dashboardUrl = Deno.env.get("DASHBOARD_URL") || undefined;

// Pas de CORS : la base et le serveur du dashboard (action serveur) l'appellent, jamais un navigateur.
// Sans Access-Control-Allow-Origin, aucune page web ne peut la déclencher avec un jeton volé.

type Recipient = { user_id: string; display_name: string; email: string };

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204 });
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);
  if (!mailConfigured()) return json({ skipped: "BREVO_API_KEY manquant" });
  const db = adminClient();

  if (await authorized(req, db)) return json(await scheduled(db));

  // « M'envoyer celui de cette semaine » : la base vérifie le rôle et la double authentification.
  const token = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!token) return json({ error: "unauthorized" }, 401);
  const asUser = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const who = await asUser.rpc("admin_whoami");
  const me = (Array.isArray(who.data) ? who.data[0] : who.data) as { display_name: string; mfa_passed: boolean } | null;
  if (who.error || !me?.mfa_passed) return json({ error: "forbidden" }, 403);
  const { data: user } = await asUser.auth.getUser(token);
  if (!user.user?.email) return json({ error: "pas d'e-mail" }, 400);
  const report = await asUser.rpc("admin_weekly_report");
  if (report.error) return json({ error: report.error.message }, 500);
  await sendMail(user.user.email, weeklyReport(me.display_name, report.data as WeeklyData, dashboardUrl));
  return json({ sent: 1 }, 200);
});

async function scheduled(db: ReturnType<typeof adminClient>) {
  const result = { alerts: 0, weekly: 0 };

  // Alertes déclenchées depuis le dernier passage. Celles qui ne vont pas par e-mail sont seulement marquées.
  const since = new Date(Date.now() - 24 * 3600 * 1000).toISOString();
  const [events, settings] = await Promise.all([
    db.from("business_alert_events").select("id, alert_id, value").is("emailed_at", null).gte("at", since),
    db.from("app_settings").select("value").eq("key", "business_alerts").maybeSingle(),
  ]);
  if (events.error) throw new Error(events.error.message);
  const config = (settings.data?.value ?? {}) as Record<string, { channel?: string }>;
  const pending = (events.data ?? []) as { id: number; alert_id: string; value: string }[];
  const byMail = pending.filter((e) => (config[e.alert_id]?.channel ?? "").includes("email"));
  if (byMail.length) {
    const to = await recipients(db, "alerts");
    for (const r of to) await sendMail(r.email, alertMail(byMail, dashboardUrl)).catch((e) => console.error(e.message));
    result.alerts = byMail.length;
  }
  if (pending.length) {
    await db.from("business_alert_events").update({ emailed_at: new Date().toISOString() }).in("id", pending.map((e) => e.id));
  }

  // Rapport du lundi, une seule fois par semaine.
  if (isReportTime(new Date())) {
    const report = await db.rpc("weekly_report_data");
    if (report.error) throw new Error(report.error.message);
    const data = report.data as WeeklyData;
    const done = await db.from("weekly_report_runs").select("week").eq("week", data.week_start).maybeSingle();
    if (!done.data) {
      const to = await recipients(db, "weekly");
      let sent = 0;
      for (const r of to) {
        try {
          await sendMail(r.email, weeklyReport(r.display_name, data, dashboardUrl));
          sent++;
        } catch (e) {
          console.error("weekly report not sent:", (e as Error).message);
        }
      }
      await db.from("weekly_report_runs").insert({ week: data.week_start, recipients: sent });
      result.weekly = sent;
    }
  }
  return result;
}

async function recipients(db: ReturnType<typeof adminClient>, kind: "weekly" | "alerts"): Promise<Recipient[]> {
  const { data, error } = await db.rpc("team_mail_recipients", { p_kind: kind });
  if (error) throw new Error(error.message);
  return (data ?? []) as Recipient[];
}
