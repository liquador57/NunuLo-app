// Sends one notification row to the user's phones through Firebase Cloud Messaging (HTTP v1).
// Called by a database trigger with {"notification_id": N}. It only sends a row that exists and has not been
// pushed yet, and marks it first, so calling it directly cannot send anything new or send twice.
// Needs the secret FCM_SERVICE_ACCOUNT (the Firebase service-account JSON); without it, it does nothing.
import { createClient } from "npm:@supabase/supabase-js@2.49.4";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

type ServiceAccount = { project_id: string; client_email: string; private_key: string };

const b64url = (data: Uint8Array | string) =>
  btoa(typeof data === "string" ? data : String.fromCharCode(...data))
    .replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

// Exchanges a signed JWT for a short-lived Google access token.
async function accessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const key = await crypto.subtle.importKey(
    "pkcs8", Uint8Array.from(atob(pem), (c) => c.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"],
  );
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${header}.${claims}`)));
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${header}.${claims}.${b64url(sig)}`,
    }),
  });
  if (!res.ok) throw new Error(`Google token error ${res.status}`);
  return (await res.json()).access_token;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  const id = Number((await req.json().catch(() => ({}))).notification_id);
  if (!Number.isInteger(id) || id <= 0) return json({ error: "notification_id required" }, 400);

  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  // Claim the row: only the first call for a row gets it back.
  const { data: rows, error } = await db.from("notifications")
    .update({ pushed_at: new Date().toISOString() })
    .eq("id", id).is("pushed_at", null)
    .select("user_id, title, message");
  if (error) return json({ error: error.message }, 500);
  const note = rows?.[0];
  if (!note) return json({ sent: 0, reason: "missing or already pushed" });

  const secret = Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!secret) {
    console.log("send-push: no FCM secret, skipped", id);
    return json({ sent: 0, reason: "push not configured" });
  }
  const sa: ServiceAccount = JSON.parse(secret);
  const { data: tokens } = await db.from("device_tokens").select("token").eq("user_id", note.user_id);
  if (!tokens?.length) return json({ sent: 0, reason: "no devices" });

  const bearer = await accessToken(sa);
  let sent = 0;
  // One request per phone, all sent at the same time.
  await Promise.all(tokens.map(async ({ token }) => {
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${bearer}` },
      body: JSON.stringify({
        message: {
          token,
          notification: { title: note.title, body: note.message },
          data: { route: "notifications" },
          android: { notification: { channel_id: "sightings" } },
        },
      }),
    });
    if (res.ok) { sent++; return; }
    const body = await res.text();
    console.log("send-push: FCM error", res.status, body.slice(0, 200));
    // The app was uninstalled or the token expired: forget it.
    if (res.status === 404 || body.includes("UNREGISTERED")) await db.from("device_tokens").delete().eq("token", token);
  }));
  return json({ sent });
});
