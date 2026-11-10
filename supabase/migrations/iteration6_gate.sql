-- Iteration 6 (v2.0.0), part 1: the identify gate.
-- The `identify` Edge Function now decides whether a photo may be named at all (see functions/identify/gate.ts)
-- and stores its decision here. For 'not_plant' and 'unsure' it stores no suggestions, so the
-- before_sighting_insert trigger cannot attach an AI species to a sighting made from that photo.

alter table public.identify_requests
  add column if not exists is_plant numeric(5,4),   -- Plant.id's "is this a plant?" probability, 0 to 1
  add column if not exists outcome text;            -- 'identified', 'not_plant' or 'unsure'

alter table public.identify_requests
  add constraint identify_requests_outcome_check
  check (outcome is null or outcome in ('identified', 'not_plant', 'unsure'));
