-- Iteration 6 (v2.0.0), part 3: a map of real locations.
-- The examiner's point: "the user can upload a location anywhere, even at their home". So:
--   1. The map gets a layer of PUBLISHED records (herbarium specimens from GBIF) that does not depend on users.
--   2. Each sighting carries capture evidence (camera or gallery, GPS at capture, accuracy, surroundings photo).
--   3. The expert decides wild or cultivated, on record. Only confirmed WILD sightings with a captured location
--      are mapped. A cultivated one keeps its species confirmation but gets no pin, no penalty and no +50.

-- 1. Published records ---------------------------------------------------------------------------------------

create table public.reference_localities (
  id bigint generated always as identity primary key,
  plant_id bigint not null references public.verified_plants(id) on delete cascade,
  source_type text not null default 'gbif',        -- 'gbif' now; 'literature' is reserved for paper localities
  citation_id bigint references public.source_citations(id) on delete set null,
  page text,
  gbif_key bigint unique,                          -- GBIF's id for the record; stops duplicates on re-import
  institution text,
  catalog_number text,
  basis_of_record text,
  event_year integer,
  licence text,
  locality_text text,                              -- the place as the source wrote it
  latitude numeric(9,6) not null,
  longitude numeric(9,6) not null,
  precision text not null default 'exact',
  created_at timestamptz not null default now(),
  constraint reference_localities_source_check check (source_type in ('gbif', 'literature')),
  constraint reference_localities_precision_check check (precision in ('exact', 'village', 'district')),
  constraint reference_localities_lat_check check (latitude between -90 and 90),
  constraint reference_localities_lon_check check (longitude between -180 and 180),
  constraint reference_localities_origin_check check (
    (source_type = 'gbif' and gbif_key is not null) or (source_type = 'literature' and citation_id is not null))
);
create index reference_localities_plant_id_idx on public.reference_localities (plant_id);
create index reference_localities_citation_id_idx on public.reference_localities (citation_id);

alter table public.reference_localities enable row level security;
-- Everyone may read records of non-sensitive plants. Only the import function (service role) writes.
create policy reference_localities_read on public.reference_localities for select to anon, authenticated
  using (not (select p.is_sensitive from public.verified_plants p where p.id = plant_id));
revoke all on public.reference_localities from anon, authenticated;
grant select on public.reference_localities to anon, authenticated;

-- One line describing a record, e.g. "Herbarium specimen · SAN 12345".
create or replace function public.reference_label(p_source text, p_institution text, p_catalog text)
 returns text language sql immutable set search_path to '' as $function$
  select case when p_source = 'gbif'
              then 'Herbarium specimen' || coalesce(' · ' || nullif(concat_ws(' ', p_institution, p_catalog), ''), '')
              else 'Recorded in a published study' end
$function$;

create or replace function public.public_reference_localities()
 returns table(id bigint, plant_id bigint, source_type text, latitude numeric, longitude numeric,
               "precision" text, locality_text text, label text, event_year integer, gbif_key bigint)
 language sql stable security definer set search_path to '' as $function$
  select r.id, r.plant_id, r.source_type, r.latitude, r.longitude, r.precision, r.locality_text,
         public.reference_label(r.source_type, r.institution, r.catalog_number), r.event_year, r.gbif_key
  from public.reference_localities r join public.verified_plants p on p.id = r.plant_id
  where not p.is_sensitive
$function$;

-- 2. Capture evidence on each sighting -----------------------------------------------------------------------

alter table public.sightings
  add column photo_source text,            -- 'camera' or 'gallery'; null for sightings from before v2.0.0
  add column location_source text,         -- 'gps_at_capture' or 'none'
  add column gps_accuracy_m numeric(8,1),
  add column captured_at timestamptz,
  add column is_mock_location boolean,     -- Android reported a fake-GPS app
  add column habitat text,                 -- the user's answer to "Where is it growing?"
  add column context_image_path text,      -- the wider "surroundings" photo
  add column is_wild boolean,              -- the expert's decision; null until confirmed
  alter column latitude drop not null,
  alter column longitude drop not null,
  add constraint sightings_photo_source_check check (photo_source is null or photo_source in ('camera', 'gallery')),
  add constraint sightings_location_source_check check (location_source is null or location_source in ('gps_at_capture', 'none')),
  add constraint sightings_habitat_check check (habitat is null or habitat in ('forest', 'roadside_field', 'riverbank', 'garden_pot')),
  add constraint sightings_context_len check (context_image_path is null or char_length(context_image_path) <= 300);

create or replace function public.before_sighting_insert()
 returns trigger language plpgsql security definer set search_path to '' as $function$
declare v_prob numeric;
begin
  if (select count(*) from public.sightings
      where user_id = new.user_id and created_at > now() - interval '1 day') >= 10 then
    raise exception 'Daily sighting limit reached (10 per day)';
  end if;
  if new.image_path is null or split_part(new.image_path, '/', 1) <> new.user_id::text then
    raise exception 'Photo must be uploaded to your own folder';
  end if;
  if new.context_image_path is not null and split_part(new.context_image_path, '/', 1) <> new.user_id::text then
    raise exception 'Photo must be uploaded to your own folder';
  end if;

  -- A location only counts when it was captured with a camera photo. A gallery photo, a photo with no GPS fix,
  -- and anything sent by an older app version are stored with no location at all, so they can never be mapped.
  if new.photo_source = 'camera' and new.location_source = 'gps_at_capture'
     and new.latitude is not null and new.longitude is not null then
    null;
  else
    new.location_source := 'none';
    new.latitude := null;
    new.longitude := null;
    new.gps_accuracy_m := null;
  end if;
  -- Wild or cultivated is the expert's decision, never the contributor's.
  new.is_wild := null;

  new.api_confidence := null;
  if new.api_species is not null then
    select max((s->>'probability')::numeric) * 100 into v_prob
      from public.identify_requests r, jsonb_array_elements(coalesce(r.suggestions, '[]'::jsonb)) s
     where r.user_id = new.user_id and r.created_at > now() - interval '1 day'
       and s->>'name' = new.api_species;
    if v_prob is null then
      new.api_species := null;
    else
      new.api_confidence := round(v_prob, 2);
    end if;
  end if;

  new.status := 'pending';
  new.created_at := now();
  new.updated_at := now();
  return new;
end $function$;

-- A retake replaces both photos (the old two-argument resubmit_sighting stays for the older app).
create or replace function public.resubmit_sighting_photos(p_sighting_id bigint, p_image_path text, p_context_image_path text)
 returns void language plpgsql security definer set search_path to '' as $function$
declare v_uid text := (select auth.uid())::text;
begin
  if split_part(coalesce(p_image_path, ''), '/', 1) <> v_uid
     or split_part(coalesce(p_context_image_path, ''), '/', 1) <> v_uid then
    raise exception 'Photo must be uploaded to your own folder';
  end if;
  update public.sightings
     set image_path = p_image_path, context_image_path = p_context_image_path, status = 'pending', updated_at = now()
   where id = p_sighting_id and user_id = (select auth.uid()) and status = 'retake_requested';
  if not found then raise exception 'Nothing to resubmit'; end if;
end $function$;

-- 3. The expert's evidence and decision ----------------------------------------------------------------------

-- Distance in metres between two points (haversine formula; accurate enough at Sabah's scale, no PostGIS needed).
create or replace function public.distance_m(lat1 numeric, lon1 numeric, lat2 numeric, lon2 numeric)
 returns double precision language sql immutable set search_path to '' as $function$
  select 2 * 6371000 * asin(sqrt(
    power(sin(radians((lat2 - lat1)::float8) / 2), 2) +
    cos(radians(lat1::float8)) * cos(radians(lat2::float8)) * power(sin(radians((lon2 - lon1)::float8) / 2), 2)))
$function$;

-- What the expert sees beside a sighting: how many published records the species has, the nearest one, and
-- the 20 nearest for the mini-map. p_plant_id lets the screen ask again when the expert picks another species.
create or replace function public.sighting_review_context(p_sighting_id bigint, p_plant_id bigint default null)
 returns json language plpgsql stable security definer set search_path to '' as $function$
declare s public.sightings; v_plant bigint; v json;
begin
  if not public.is_verified_expert() then raise exception 'Only a credentialed expert can review sightings'; end if;
  select * into s from public.sightings where id = p_sighting_id;
  if not found then raise exception 'Sighting not found'; end if;
  v_plant := coalesce(p_plant_id, s.plant_id);
  with near as (
    select r.latitude, r.longitude, r.event_year,
           public.reference_label(r.source_type, r.institution, r.catalog_number) as label,
           case when s.latitude is null then null
                else public.distance_m(s.latitude, s.longitude, r.latitude, r.longitude) end as d
    from public.reference_localities r
    where r.plant_id = v_plant
    order by d nulls last
    limit 20
  )
  select json_build_object(
    'record_count', (select count(*) from public.reference_localities r where r.plant_id = v_plant),
    'nearest_distance_m', (select d from near order by d nulls last limit 1),
    'nearest_label', (select label from near where d is not null order by d limit 1),
    'nearest_year', (select event_year from near where d is not null order by d limit 1),
    'nearby', coalesce((select json_agg(json_build_object('latitude', latitude, 'longitude', longitude, 'label', label)) from near), '[]'::json)
  ) into v;
  return v;
end $function$;

drop function public.review_sighting(bigint, text, bigint, text, bigint);
create or replace function public.review_sighting(p_sighting_id bigint, p_decision text, p_confirmed_plant_id bigint default null::bigint, p_feedback text default null::text, p_citation_id bigint default null::bigint, p_is_wild boolean default null)
returns void language plpgsql security definer set search_path to '' as $function$
declare s public.sightings; plant_name text; v_by text;
begin
  if not public.is_verified_expert() then raise exception 'Only a credentialed expert can review sightings'; end if;
  select * into s from public.sightings where id = p_sighting_id for update;
  if not found then raise exception 'Sighting not found'; end if;
  if s.user_id = (select auth.uid()) then raise exception 'You cannot review your own sighting'; end if;
  if s.status <> 'pending' then raise exception 'Sighting is not pending'; end if;
  if p_decision not in ('confirmed','retake_requested','rejected') then raise exception 'Invalid decision'; end if;
  if p_decision in ('retake_requested','rejected') and coalesce(trim(p_feedback),'') = '' then
    raise exception 'A reason is required'; end if;
  if p_decision = 'confirmed' then
    if coalesce(p_confirmed_plant_id, s.plant_id) is null then raise exception 'Choose the confirmed species'; end if;
    if p_is_wild is null then raise exception 'Say whether the plant is growing wild or is cultivated'; end if;
    -- "Wild" puts a pin on the map, so it needs the evidence: a location captured with the photo, and the
    -- surroundings photo the judgment is made from.
    if p_is_wild and (s.location_source is distinct from 'gps_at_capture' or s.latitude is null or s.context_image_path is null) then
      raise exception 'This sighting cannot be confirmed as wild: it has no captured location or no surroundings photo';
    end if;
  end if;

  insert into public.expert_reviews (sighting_id, expert_id, decision, confirmed_plant_id, citation_id, feedback)
  values (p_sighting_id, (select auth.uid()), p_decision, coalesce(p_confirmed_plant_id, s.plant_id), p_citation_id, p_feedback);

  update public.sightings
     set status = p_decision,
         plant_id = case when p_decision = 'confirmed' then coalesce(p_confirmed_plant_id, s.plant_id) else plant_id end,
         is_wild = case when p_decision = 'confirmed' then p_is_wild else null end,
         updated_at = now()
   where id = p_sighting_id;

  select local_name into plant_name from public.verified_plants where id = coalesce(p_confirmed_plant_id, s.plant_id);
  v_by := coalesce(' Confirmed by ' || public.expert_byline((select auth.uid())) || '.', '');

  if p_decision = 'confirmed' and p_is_wild then
    perform public.add_points(s.user_id, 50, 'Sighting confirmed', 'SIGHTING_CONFIRMED');
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting confirmed', coalesce(plant_name,'Your sighting') || ' was confirmed. +50 points.' || v_by || coalesce(' Note: ' || p_feedback, ''));
  elsif p_decision = 'confirmed' then
    -- Cultivated: the species is confirmed, but there is no pin, no bonus and no penalty.
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting confirmed', coalesce(plant_name,'Your sighting') || ' was confirmed. It is a planted herb, so it is not shown on the map.' || v_by || coalesce(' Note: ' || p_feedback, ''));
  elsif p_decision = 'retake_requested' then
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Retake requested', p_feedback);
  else
    perform public.add_points(s.user_id, -10, 'Sighting rejected', 'SIGHTING_REJECTED');
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting not accepted', p_feedback || ' The 10 points for this sighting were taken back.');
  end if;
end $function$;

-- 4. The public map and the research export ------------------------------------------------------------------

drop function public.public_sightings(bigint);
create or replace function public.public_sightings(p_plant_id bigint default null::bigint)
 returns table(sighting_id bigint, plant_id bigint, local_name text, latitude numeric, longitude numeric, is_blurred boolean, location_name text, confirmed_at timestamp with time zone, confirmed_by text)
 language sql stable security definer set search_path to '' as $function$
  select s.id, s.plant_id, p.local_name,
         case when s.blur_location then round(s.latitude, 1) else round(s.latitude, 3) end,
         case when s.blur_location then round(s.longitude, 1) else round(s.longitude, 3) end,
         s.blur_location,
         case when s.blur_location then null else s.location_name end,
         s.updated_at,
         (select public.expert_byline(r.expert_id) from public.expert_reviews r
           where r.sighting_id = s.id and r.decision = 'confirmed' order by r.created_at desc limit 1)
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  -- Only expert-confirmed WILD sightings with a captured location are mapped.
  where s.status = 'confirmed' and s.is_wild and s.latitude is not null and s.longitude is not null
    and not p.is_sensitive
    and (p_plant_id is null or s.plant_id = p_plant_id)
$function$;

drop function public.export_confirmed_sightings();
create or replace function public.export_confirmed_sightings()
 returns table(sighting_id bigint, scientific_name text, local_name text, latitude numeric, longitude numeric, is_blurred boolean, location_name text, api_confidence numeric, is_wild boolean, location_source text, gps_accuracy_m numeric, confirmed_by text, confirmed_at timestamp with time zone)
 language plpgsql stable security definer set search_path to '' as $function$
begin
  if not public.is_admin() then raise exception 'Only admins can export data'; end if;
  return query
  select s.id, p.scientific_name, p.local_name,
         case when s.blur_location or p.is_sensitive then round(s.latitude, 1) else s.latitude end,
         case when s.blur_location or p.is_sensitive then round(s.longitude, 1) else s.longitude end,
         (s.blur_location or p.is_sensitive), s.location_name, s.api_confidence,
         s.is_wild, s.location_source, s.gps_accuracy_m,
         (select public.expert_byline(r.expert_id) from public.expert_reviews r
           where r.sighting_id = s.id and r.decision = 'confirmed' order by r.created_at desc limit 1),
         s.updated_at
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  where s.status = 'confirmed' order by s.updated_at;
end $function$;

-- 5. Grants --------------------------------------------------------------------------------------------------

revoke execute on function
  public.reference_label(text, text, text), public.public_reference_localities(),
  public.resubmit_sighting_photos(bigint, text, text), public.distance_m(numeric, numeric, numeric, numeric),
  public.sighting_review_context(bigint, bigint),
  public.review_sighting(bigint, text, bigint, text, bigint, boolean),
  public.public_sightings(bigint), public.export_confirmed_sightings()
  from public, anon, authenticated;
grant execute on function public.public_reference_localities(), public.public_sightings(bigint) to anon, authenticated;
grant execute on function
  public.resubmit_sighting_photos(bigint, text, text), public.sighting_review_context(bigint, bigint),
  public.review_sighting(bigint, text, bigint, text, bigint, boolean), public.export_confirmed_sightings()
  to authenticated;
