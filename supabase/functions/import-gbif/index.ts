// Admin-only: imports herbarium specimen records for the library's plants from GBIF (gbif.org) into
// `reference_localities`. These are the "published records" layer of the map: where each species has actually
// been collected in Sabah, independent of anything a user uploads.
//
// Body: { "plant_id": 12 } for one plant, or {} for every non-sample plant.
// Reply: { imported, plants, failed: [scientific names that could not be fetched] }.
// Running it again is safe: rows are matched on GBIF's record id, so nothing is duplicated.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.49.4";
import { PAGE_SIZE, type ReferenceRow, searchUrl, toRow } from "./gbif.ts";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

// GBIF asks automated clients to say who they are.
const HEADERS = { "User-Agent": "NunuLo-FYP/2.0 (student project, Universiti Malaysia Sabah)" };
/** A safety stop: no library plant has anywhere near this many specimens in Sabah. */
const MAX_PAGES = 10;

/** GBIF's taxon key for a scientific name, or null when GBIF does not know it as a species. */
async function taxonKey(name: string): Promise<number | null> {
  const res = await fetch(`https://api.gbif.org/v1/species/match?kingdom=Plantae&name=${encodeURIComponent(name)}`, { headers: HEADERS });
  if (!res.ok) throw new Error(`GBIF match ${res.status}`);
  const m = await res.json();
  // "HIGHERRANK" means GBIF only recognised the genus; importing that would bring in other species' records.
  if (m.matchType === "NONE" || m.matchType === "HIGHERRANK") return null;
  if (!["SPECIES", "SUBSPECIES", "VARIETY", "FORM"].includes(m.rank)) return null;
  // A name GBIF treats as a synonym points at the accepted species; searching that covers both names.
  return m.acceptedUsageKey ?? m.usageKey ?? null;
}

/** Every specimen record for one taxon, page by page. */
async function occurrences(key: number, plantId: number): Promise<ReferenceRow[]> {
  const rows: ReferenceRow[] = [];
  for (let page = 0; page < MAX_PAGES; page++) {
    const res = await fetch(searchUrl(key, page * PAGE_SIZE), { headers: HEADERS });
    if (!res.ok) throw new Error(`GBIF search ${res.status}`);
    const data = await res.json();
    for (const o of data.results ?? []) {
      const row = toRow(plantId, o);
      if (row) rows.push(row);
    }
    if (data.endOfRecords !== false) break;
  }
  return rows;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "POST only" }, 405);

  // Check the caller is an admin, using their own token.
  const caller = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });
  const isAdmin = await caller.rpc("is_admin");
  if (isAdmin.error || isAdmin.data !== true) return json({ error: "Admins only" }, 403);

  let body: { plant_id?: number } = {};
  try { body = await req.json(); } catch { /* an empty body means "every plant" */ }

  // The table can only be written with the service role, so users can never add "published" records themselves.
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  let query = db.from("verified_plants").select("id, scientific_name, synonyms").eq("is_sample", false);
  if (typeof body.plant_id === "number") query = query.eq("id", body.plant_id);
  const plants = await query;
  if (plants.error) return json({ error: "Could not read the library" }, 500);

  let imported = 0;
  let plantsWithRecords = 0;
  const failed: string[] = [];
  for (const plant of plants.data ?? []) {
    try {
      // The plant's own name plus any other scientific names the library lists for it.
      const names: string[] = [plant.scientific_name, ...String(plant.synonyms ?? "").split(",")]
        .map((n) => n.trim()).filter((n) => n !== "");
      // The names are looked up at the same time; results keep the names' order.
      const keys = new Set<number>();
      for (const key of await Promise.all(names.map(taxonKey))) {
        if (key !== null) keys.add(key);
      }
      // Two names can lead to the same GBIF record, so rows are collected by record id before saving.
      const byKey = new Map<number, ReferenceRow>();
      for (const key of keys) {
        for (const row of await occurrences(key, plant.id)) byKey.set(row.gbif_key, row);
      }
      const rows = [...byKey.values()];
      if (rows.length > 0) {
        const saved = await db.from("reference_localities").upsert(rows, { onConflict: "gbif_key" });
        if (saved.error) throw new Error(saved.error.message);
        imported += rows.length;
        plantsWithRecords++;
      }
    } catch (e) {
      // One plant failing must not stop the rest; it is reported back by name.
      console.error(`import-gbif: ${plant.scientific_name}: ${(e as Error).message}`);
      failed.push(plant.scientific_name);
    }
  }
  return json({ imported, plants: plantsWithRecords, failed });
});
