// Admin-only: reports how many Plant.id credits the project's key has left.
// The key stays on the server; only the counts are returned.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.49.4";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });
  const admin = await supabase.rpc("is_admin");
  if (admin.error || admin.data !== true) return json({ error: "Admins only" }, 403);

  const apiKey = Deno.env.get("PLANT_ID_API_KEY") ?? "";
  if (!apiKey) return json({ configured: false });

  const res = await fetch("https://plant.id/api/v3/usage_info", { headers: { "Api-Key": apiKey } });
  if (!res.ok) {
    console.error(`Plant.id usage error ${res.status}: ${(await res.text()).slice(0, 300)}`);
    return json({ error: `Plant.id error ${res.status}` }, 502);
  }
  const data = await res.json();
  return json({
    configured: true,
    remaining: data?.remaining?.total ?? null,
    used: data?.used?.total ?? null,
    limit: data?.credit_limits?.total ?? null,
    can_use: data?.can_use_credits?.value ?? null,
  });
});
