// Pure helpers for the GBIF import: building the search address and turning one GBIF record into a database
// row. No Deno or network code here, so the same file runs in the Edge Function and in the Node tests.

/** How many records GBIF returns per page (its maximum). */
export const PAGE_SIZE = 300;

/** A box around Sabah: latitude 4.0 to 7.6, longitude 115.3 to 119.4 (combined with country = Malaysia). */
const SABAH_LATITUDE = "4,7.6";
const SABAH_LONGITUDE = "115.3,119.4";

/** One row of `reference_localities`, as the import writes it. */
export interface ReferenceRow {
  plant_id: number;
  source_type: "gbif";
  gbif_key: number;
  latitude: number;
  longitude: number;
  institution: string | null;
  catalog_number: string | null;
  basis_of_record: string | null;
  event_year: number | null;
  licence: string | null;
  locality_text: string | null;
  precision: "exact";
}

/**
 * The GBIF occurrence search for one species (by GBIF's own taxon key, which also covers its synonyms).
 * Filters: Malaysia, inside the Sabah box, has coordinates, no known coordinate problem, and HERBARIUM
 * SPECIMENS ONLY. Other GBIF records are citizen observations, which would bring back the doubt this layer
 * is meant to remove.
 */
export function searchUrl(taxonKey: number, offset: number): string {
  const p = new URLSearchParams({
    taxonKey: String(taxonKey),
    country: "MY",
    basisOfRecord: "PRESERVED_SPECIMEN",
    hasCoordinate: "true",
    hasGeospatialIssue: "false",
    decimalLatitude: SABAH_LATITUDE,
    decimalLongitude: SABAH_LONGITUDE,
    limit: String(PAGE_SIZE),
    offset: String(offset),
  });
  return `https://api.gbif.org/v1/occurrence/search?${p}`;
}

const text = (v: unknown, max: number): string | null =>
  typeof v === "string" && v.trim() !== "" ? v.trim().slice(0, max) : null;

/**
 * Turns one GBIF occurrence into a row for [plantId], keeping the values as GBIF sent them.
 * Returns null for a record with no id or no coordinates, which cannot be stored or drawn.
 */
export function toRow(plantId: number, o: Record<string, unknown>): ReferenceRow | null {
  if (typeof o.key !== "number" || typeof o.decimalLatitude !== "number" || typeof o.decimalLongitude !== "number") {
    return null;
  }
  return {
    plant_id: plantId,
    source_type: "gbif",
    gbif_key: o.key,
    latitude: o.decimalLatitude,
    longitude: o.decimalLongitude,
    institution: text(o.institutionCode, 100),
    catalog_number: text(o.catalogNumber, 100),
    basis_of_record: text(o.basisOfRecord, 50),
    event_year: typeof o.year === "number" ? o.year : null,
    licence: text(o.license, 200),
    locality_text: text(o.locality, 300),
    precision: "exact",
  };
}
