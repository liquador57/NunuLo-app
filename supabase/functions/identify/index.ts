// Calls Plant.id for the app so the API key never ships inside the APK.
// Set the key with: supabase secrets set PLANT_ID_API_KEY=...  (or in the dashboard).
// Without a key the function answers in demo mode so the flow can still be tested.
//
// Every answer passes through the gate (gate.ts): a photo that is not a plant, or that Plant.id cannot name
// with any confidence, gets NO species suggestions. The decision is made here, on the server, so an old or
// modified app cannot skip it.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.49.4";
import { classify, type Outcome } from "./gate.ts";

const DAILY_LIMIT = 20;
type Suggestion = { name: string; probability: number };

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "POST only" }, 405);

  const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });

  // Counts this call against the user's daily quota (raises when the limit is reached).
  // A photo the gate later refuses still counts, because the Plant.id credit was spent.
  const quota = await supabase.rpc("use_identify_quota", { p_limit: DAILY_LIMIT });
  if (quota.error) return json({ error: quota.error.message }, 429);

  // Records what Plant.id suggested and what the gate decided (service role), so a sighting's confidence can be
  // checked against it by the database instead of trusting the number the phone sends.
  // The user lookup is started below, before the Plant.id call, so it runs while Plant.id works.
  let userLookup: ReturnType<typeof supabase.auth.getUser> | null = null;
  const record = async (suggestions: Suggestion[], isPlant: number | null, outcome: Outcome) => {
    const { data: { user } } = await (userLookup ?? supabase.auth.getUser());
    if (!user) return;
    const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
    const { data: last } = await admin.from("identify_requests").select("id")
      .eq("user_id", user.id).order("created_at", { ascending: false }).limit(1).maybeSingle();
    if (last) {
      await admin.from("identify_requests")
        .update({ suggestions, is_plant: isPlant, outcome }).eq("id", last.id);
    }
  };

  let body: { image?: string; latitude?: number; longitude?: number };
  try { body = await req.json(); } catch { return json({ error: "Invalid JSON" }, 400); }
  if (!body.image || body.image.length > 8_000_000) return json({ error: "Missing or oversized image" }, 400);
  userLookup = supabase.auth.getUser();
  userLookup.catch(() => {}); // no unhandled rejection if we return early; record() still sees the error

  const apiKey = Deno.env.get("PLANT_ID_API_KEY") ?? "";
  if (!apiKey) {
    // Demo mode: a fixed example answer, always "identified".
    const suggestions = [
      { name: "Etlingera coccinea", probability: 0.92 },
      { name: "Etlingera elatior", probability: 0.05 },
      { name: "Dieffenbachia seguine", probability: 0.02 },
    ];
    await record(suggestions, 0.99, "identified");
    return json({ demo: true, remaining: quota.data, is_plant: 0.99, outcome: "identified", suggestions });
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
  const all: Suggestion[] = (data?.result?.classification?.suggestions ?? [])
    .slice(0, 5)
    .map((s: Suggestion) => ({ name: s.name, probability: s.probability }));

  // The gate: Plant.id lists its best guess first, so all[0] is the top confidence.
  const isPlant = data?.result?.is_plant ?? null;
  const isPlantProbability: number | null = typeof isPlant?.probability === "number" ? isPlant.probability : null;
  const top = all.length > 0 ? all[0].probability : null;
  const outcome = classify(isPlant, top);

  // A refused photo names nothing: not in the reply, and not in the database.
  const suggestions = outcome === "identified" ? all : [];
  if (outcome !== "identified") {
    console.log(`identify gate: ${outcome} (is_plant=${isPlantProbability ?? "none"}, top=${top ?? "none"})`);
  }
  await record(suggestions, isPlantProbability, outcome);
  return json({ demo: false, remaining: quota.data, is_plant: isPlantProbability, outcome, suggestions });
});
