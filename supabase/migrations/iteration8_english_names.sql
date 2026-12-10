-- Iteration 8: English names for the library plants that had none (1 Dec 2026).
-- The student asked: "if there are english names for the plants then put english names for the plant".
-- Each name is taken from a published botanical reference, never made up. The app shows the first name before a
-- comma in English mode (see PlantNames.kt, parseCommonNames). Each update only applies while the old value is
-- unchanged, so running this file twice does nothing.
--
-- Sources (accessed 1 Dec 2026):
--   NParks  = National Parks Board Singapore, Flora & Fauna Web (nparks.gov.sg/florafaunaweb)
--   GRIN    = USDA ARS, GRIN-Taxonomy, via GBIF vernacular names (with Catalogue of Life, ITIS)
--   CABI    = CABI Compendium, Physalis minima (doi:10.1079/cabicompendium.40712)
--   ITIS    = Integrated Taxonomic Information System, TSN 504372
--
-- Left out: Tinospora crispa. NParks gives only Petawali (Malay), Makabuhai (Filipino) and Liane-quinine
-- (French), and GBIF has no English name, so it keeps showing its traditional name with the "local name" tag.

-- Blechnum orientale: "Centipede Fern" (NParks, as Blechnopsis orientalis; also lists Paku Lipan)
update public.verified_plants set common_name = 'Paku lipan, paku ikan (Malay); centipede fern (English)'
 where id = 9 and common_name = 'Paku lipan, paku ikan (Malay)';

-- Ficus septica: "septic fig" (GRIN Taxonomy; Catalogue of Life)
update public.verified_plants set common_name = 'septic fig (English)'
 where id = 10 and common_name is null;

-- Imperata cylindrica: "cogongrass", "blady grass" (Catalogue of Life; GRIIS; Korean vascular plant checklist)
update public.verified_plants set common_name = 'Lalang (Malay); cogongrass, blady grass (English)'
 where id = 12 and common_name = 'Lalang (Malay)';

-- Cheilocostus speciosus: "Crepe Ginger" (NParks)
update public.verified_plants set common_name = 'Setawar (Malay); crepe ginger (English)'
 where id = 16 and common_name = 'Setawar (Malay)';

-- Physalis minima: "Sunberry" (CABI preferred common name), "pygmy groundcherry" (ITIS).
-- Not GBIF's names: GBIF files P. minima under P. angulata, whose names (cut-leaf ground-cherry) are another plant.
update public.verified_plants set common_name = 'sunberry, pygmy groundcherry (English)'
 where id = 23 and common_name is null;

-- Caryota mitis: "Burmese fishtail palm", "clustering fishtail palm" (GRIN Taxonomy; ITIS; Catalogue of Life)
update public.verified_plants set common_name = 'Rabok, tukas (Malaysia); Burmese fishtail palm, clustering fishtail palm (English)'
 where id = 25 and common_name = 'Rabok, tukas (Malaysia)';

-- Bischofia javanica: "bishopwood", "Java cedar" (GRIN Taxonomy; ITIS; Catalogue of Life)
update public.verified_plants set common_name = 'Tuai (Sabah), jitang (Malaysia); bishopwood, Java cedar (English)'
 where id = 26 and common_name = 'Tuai (Sabah), jitang (Malaysia)';
