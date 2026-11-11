-- Iteration 6 (2.0.0): start clean. Run once on 11 Nov 2026, after the student confirmed.
--
-- The 12 sightings made while testing versions 1.x were reviewed under the old rules (no credentialed expert,
-- no wild-or-cultivated decision, no capture evidence), so they cannot be shown as evidence for 2.0.0.
-- A copy of the rows is kept in docs/evidence/test-sightings-before-2.0.0.csv.
-- This is a data clean-up, not schema: do NOT run it on a database that holds real sightings.

delete from public.sightings;            -- expert_reviews go with them (on delete cascade)
delete from public.community_claims;     -- the two test claims (their sighting link is only set null)
delete from public.name_variants where status <> 'approved';
delete from public.reputation_logs;
delete from public.user_badges;
delete from public.notifications;
update public.profiles set reputation_points = 0;

-- The photos in the private bucket `sighting-photos` cannot be deleted with SQL (Supabase blocks direct
-- deletes from storage tables). Empty the bucket in the dashboard: Storage → sighting-photos → select all → Delete.
