// Deletes the signed-in user's account, their photos and (through ON DELETE CASCADE)
// their sightings, names, claims, points and notifications. Required for PDPA requests.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.49.4";

const BUCKET = "sighting-photos";
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  const url = Deno.env.get("SUPABASE_URL")!;
  const asUser = createClient(url, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });
  const { data: { user }, error } = await asUser.auth.getUser();
  if (error || !user) return json({ error: "Not signed in" }, 401);

  const admin = createClient(url, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  // Remove every photo in the user's folder (paged, 100 at a time).
  for (;;) {
    const { data: files, error: listError } = await admin.storage.from(BUCKET).list(user.id, { limit: 100 });
    if (listError) return json({ error: listError.message }, 500);
    if (!files || files.length === 0) break;
    const { error: removeError } = await admin.storage.from(BUCKET).remove(files.map((f) => `${user.id}/${f.name}`));
    if (removeError) return json({ error: removeError.message }, 500);
  }
  const { error: deleteError } = await admin.auth.admin.deleteUser(user.id);
  if (deleteError) return json({ error: deleteError.message }, 500);
  return json({ deleted: true });
});
