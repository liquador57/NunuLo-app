// Calls Plant.id for the app so the API key never ships inside the APK.
// Set the key with: supabase secrets set PLANT_ID_API_KEY=...  (or in the dashboard).
// Without a key the function answers in demo mode so the flow can still be tested.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.49.4";

const DAILY_LIMIT = 20;
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "POST only" }, 405);

  const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });

  // Counts this call against the user's daily quota (raises when the limit is reached).
  const quota = await supabase.rpc("use_identify_quota", { p_limit: DAILY_LIMIT });
  if (quota.error) return json({ error: quota.error.message }, 429);

  let body: { image?: string; latitude?: number; longitude?: number };
  try { body = await req.json(); } catch { return json({ error: "Invalid JSON" }, 400); }
  if (!body.image || body.image.length > 8_000_000) return json({ error: "Missing or oversized image" }, 400);

  const apiKey = Deno.env.get("PLANT_ID_API_KEY") ?? "";
  if (!apiKey) {
    return json({
      demo: true,
      remaining: quota.data,
      is_plant: 0.99,
      suggestions: [
        { name: "Etlingera coccinea", probability: 0.92 },
        { name: "Etlingera elatior", probability: 0.05 },
        { name: "Dieffenbachia seguine", probability: 0.02 },
      ],
    });
  }

  const res = await fetch("https://plant.id/api/v3/identification", {
    method: "POST",
    headers: { "Api-Key": apiKey, "Content-Type": "application/json" },
    // Location is optional; only send it when the phone had a GPS fix (Plant.id rejects null coordinates).
    body: JSON.stringify({
      images: [body.image],
      ...(typeof body.latitude === "number" && typeof body.longitude === "number"
        ? { latitude: body.latitude, longitude: body.longitude }
        : {}),
    }),
  });
  if (!res.ok) {
    // Logged server-side only (never the key): helps tell a bad key (401) from no credits (402/429) or a bad image (400).
    console.error(`Plant.id error ${res.status}: ${(await res.text()).slice(0, 300)}`);
    return json({ error: `Plant.id error ${res.status}` }, 502);
  }
  const data = await res.json();
  const suggestions = (data?.result?.classification?.suggestions ?? [])
    .slice(0, 5)
    .map((s: { name: string; probability: number }) => ({ name: s.name, probability: s.probability }));
  return json({ demo: false, remaining: quota.data, is_plant: data?.result?.is_plant?.probability ?? null, suggestions });
});
