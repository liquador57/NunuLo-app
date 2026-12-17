-- Iteration 9: a third location source, 'reported'.
--
-- Some participants photograph a plant on a phone that cannot run NunuLo (for example an iPhone) and send the photo
-- to the researcher, who logs it for them from the gallery. Messaging apps strip the photo's GPS, so the place they
-- name is stored as 'reported': the person who took the photo said where it was, but no device measured it.
--
-- A reported location is never treated as evidence:
--   * before_sighting_insert still stores every new sighting as 'gps_at_capture' or 'none', so the app cannot
--     send 'reported' itself; it is set afterwards by the researcher (admin) on that one sighting.
--   * review_sighting still refuses "confirm · wild" unless location_source = 'gps_at_capture', so a reported
--     sighting can never become a pin on the public map.
alter table public.sightings drop constraint if exists sightings_location_source_check;
alter table public.sightings
  add constraint sightings_location_source_check
  check (location_source is null or location_source in ('gps_at_capture', 'none', 'reported'));
