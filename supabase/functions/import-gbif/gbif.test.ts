// Tests for the GBIF import's pure code. Run with: node --test supabase/functions/import-gbif/gbif.test.ts
import { test } from "node:test";
import assert from "node:assert/strict";
import { searchUrl, toRow } from "./gbif.ts";

test("searchUrlHasEveryFilter", () => {
  const u = new URL(searchUrl(123, 300));
  assert.equal(u.origin + u.pathname, "https://api.gbif.org/v1/occurrence/search");
  assert.deepEqual(
    [
      u.searchParams.get("taxonKey"), u.searchParams.get("country"), u.searchParams.get("basisOfRecord"),
      u.searchParams.get("hasCoordinate"), u.searchParams.get("hasGeospatialIssue"),
      u.searchParams.get("decimalLatitude"), u.searchParams.get("decimalLongitude"),
      u.searchParams.get("limit"), u.searchParams.get("offset"),
    ],
    ["123", "MY", "PRESERVED_SPECIMEN", "true", "false", "4,7.6", "115.3,119.4", "300", "300"],
  );
});

test("rowKeepsWhatGbifSent", () =>
  assert.deepEqual(
    toRow(7, {
      key: 99, decimalLatitude: 5.9, decimalLongitude: 116.1, institutionCode: "SAN", catalogNumber: "12345",
      basisOfRecord: "PRESERVED_SPECIMEN", year: 1987, license: "CC_BY_4_0", locality: "Tambunan",
    }),
    {
      plant_id: 7, source_type: "gbif", gbif_key: 99, latitude: 5.9, longitude: 116.1, institution: "SAN",
      catalog_number: "12345", basis_of_record: "PRESERVED_SPECIMEN", event_year: 1987, licence: "CC_BY_4_0",
      locality_text: "Tambunan", precision: "exact",
    },
  ));

test("rowWithoutCoordinatesIsDropped", () => assert.equal(toRow(7, { key: 1 }), null));
test("rowWithoutKeyIsDropped", () => assert.equal(toRow(7, { decimalLatitude: 5, decimalLongitude: 116 }), null));
test("missingOptionalFieldsBecomeNull", () =>
  assert.equal(toRow(7, { key: 2, decimalLatitude: 5, decimalLongitude: 116 })!.institution, null));
test("longLocalityIsCutTo300", () =>
  assert.equal(toRow(7, { key: 3, decimalLatitude: 5, decimalLongitude: 116, locality: "x".repeat(500) })!.locality_text!.length, 300));
