-- Iteration 6 (2.0.0): who reviewed my sighting.
--
-- The "Sighting details" screen shows "Confirmed by <expert>" to the contributor. The reviewer's name is only ever
-- given out through expert_byline (a real expert's title, name and affiliation, or the fixed demo label), never
-- as the raw profile. This function returns the reviews of the CALLER'S OWN sightings with that byline.

create or replace function public.my_sighting_reviews()
 returns table(sighting_id bigint, decision text, feedback text, created_at timestamptz, reviewed_by text)
 language sql stable security definer set search_path to '' as $function$
  select r.sighting_id, r.decision, r.feedback, r.created_at, public.expert_byline(r.expert_id)
  from public.expert_reviews r
  join public.sightings s on s.id = r.sighting_id
  where s.user_id = (select auth.uid())
  order by r.created_at desc
$function$;

revoke execute on function public.my_sighting_reviews() from public, anon, authenticated;
grant execute on function public.my_sighting_reviews() to authenticated;
