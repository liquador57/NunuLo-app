-- Iteration 6 (2.0.0): the analytics also count what the identify gate decided.
--
-- Every identification request records its outcome (identified / not_plant / unsure, see iteration6_gate.sql).
-- The admin Analytics tab shows these as "Photos the AI refused", which is the evidence that a photo of
-- something that is not a plant gets no species. Requests made before the gate have no outcome and are not counted.
-- The rest of the function is unchanged.

create or replace function public.admin_analytics()
 returns jsonb
 language plpgsql
 stable security definer
 set search_path to ''
as $function$
declare result jsonb;
begin
  if not public.is_admin() then raise exception 'Only admins can view analytics'; end if;

  with first_review as (
    select distinct on (r.sighting_id) r.sighting_id, r.created_at
    from public.expert_reviews r order by r.sighting_id, r.created_at
  ),
  turnaround as (
    select extract(epoch from (f.created_at - s.created_at)) / 3600.0 as hours
    from first_review f join public.sightings s on s.id = f.sighting_id
  ),
  confirmation as (
    select s.id, s.api_species, coalesce(
      (select r.confirmed_plant_id from public.expert_reviews r
        where r.sighting_id = s.id and r.decision = 'confirmed' order by r.created_at desc limit 1),
      s.plant_id) as plant_id
    from public.sightings s where s.status = 'confirmed'
  ),
  agreement as (
    select c.id,
      lower(regexp_replace(replace(c.api_species, '×', ' '), '\s+', ' ', 'g')) = lower(p.scientific_name)
      or lower(regexp_replace(replace(c.api_species, '×', ' '), '\s+', ' ', 'g')) = any (
        select lower(trim(x)) from unnest(string_to_array(coalesce(p.synonyms, ''), ',')) x) as matched
    from confirmation c join public.verified_plants p on p.id = c.plant_id
    where c.api_species is not null
  )
  select jsonb_build_object(
    'by_status', (select jsonb_build_object(
        'pending', count(*) filter (where status = 'pending'),
        'confirmed', count(*) filter (where status = 'confirmed'),
        'retake_requested', count(*) filter (where status = 'retake_requested'),
        'rejected', count(*) filter (where status = 'rejected')) from public.sightings),
    'queue', jsonb_build_object(
        'sightings', (select count(*) from public.sightings where status = 'pending'),
        'names', (select count(*) from public.name_variants where status = 'pending'),
        'claims', (select count(*) from public.community_claims where label = 'unverified')),
    'turnaround_hours', (select jsonb_build_object(
        'avg', round(avg(hours)::numeric, 3),
        'median', round((percentile_cont(0.5) within group (order by hours))::numeric, 3),
        'n', count(*)) from turnaround),
    'ai_agreement', (select jsonb_build_object(
        'matched', count(*) filter (where matched), 'total', count(*)) from agreement),
    'confirmed_outside_library', (select count(*) from confirmation where plant_id is null),
    'by_district', coalesce((select jsonb_agg(jsonb_build_object('district', d, 'n', n) order by n desc, d)
        from (select coalesce(nullif(trim(location_name), ''), 'Not given') d, count(*) n
              from public.sightings group by 1 order by 2 desc, 1 limit 10) t), '[]'::jsonb),
    'active_contributors_30d', (select count(distinct user_id) from public.sightings
        where created_at > now() - interval '30 days'),
    'reviews_per_expert', coalesce((select jsonb_agg(jsonb_build_object('name', p.display_name, 'n', t.n) order by t.n desc)
        from (select expert_id, count(*) n from public.expert_reviews group by 1) t
        join public.profiles p on p.id = t.expert_id), '[]'::jsonb),
    'identify_gate', (select jsonb_build_object(
        'identified', count(*) filter (where outcome = 'identified'),
        'not_plant', count(*) filter (where outcome = 'not_plant'),
        'unsure', count(*) filter (where outcome = 'unsure')) from public.identify_requests),
    'library', jsonb_build_object(
        'plants', (select count(*) from public.verified_plants),
        'citations', (select count(*) from public.source_citations),
        'no_look_alikes', (select count(*) from public.verified_plants p
            where not exists (select 1 from public.look_alikes l where l.plant_id = p.id)),
        'no_photo', (select count(*) from public.verified_plants where primary_image_url is null))
  ) into result;
  return result;
end $function$;
