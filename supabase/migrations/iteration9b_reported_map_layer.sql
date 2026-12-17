-- Iteration 9b: a separate map layer for sightings whose location was REPORTED by the photographer.
-- Agreed with the supervisor on 17 Dec 2026.
--
-- public_sightings() is unchanged: green pins are still only expert-confirmed WILD plants with a GPS location
-- captured with the photo. This function feeds a second, visibly different layer ("Reported", orange pins):
-- expert-confirmed sightings whose place was reported, not measured. The app labels every one of them as reported,
-- and they never earn the +50 wild bonus (review_sighting still allows "wild" only with GPS).
create or replace function public.public_reported_sightings(p_plant_id bigint default null)
returns table(sighting_id bigint, plant_id bigint, local_name text, latitude numeric, longitude numeric,
              is_blurred boolean, location_name text, confirmed_at timestamptz, confirmed_by text, is_wild boolean)
language sql stable security definer set search_path to ''
as $function$
  select s.id, s.plant_id, p.local_name,
         case when s.blur_location then round(s.latitude, 1) else round(s.latitude, 3) end,
         case when s.blur_location then round(s.longitude, 1) else round(s.longitude, 3) end,
         s.blur_location,
         case when s.blur_location then null else s.location_name end,
         s.updated_at,
         (select public.expert_byline(r.expert_id) from public.expert_reviews r
           where r.sighting_id = s.id and r.decision = 'confirmed' order by r.created_at desc limit 1),
         s.is_wild
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  where s.status = 'confirmed' and s.location_source = 'reported'
    and s.latitude is not null and s.longitude is not null
    and not p.is_sensitive
    and (p_plant_id is null or s.plant_id = p_plant_id)
$function$;

revoke all on function public.public_reported_sightings(bigint) from public;
grant execute on function public.public_reported_sightings(bigint) to anon, authenticated, service_role;
