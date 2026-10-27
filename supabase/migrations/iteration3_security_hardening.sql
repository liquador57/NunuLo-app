-- Security hardening after the penetration test (docs/security-report.md).

-- 1. Citizens could submit a local name already "approved" or a claim already labelled,
--    skipping expert review. Force the starting state on insert.
create or replace function public.before_community_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_table_name = 'name_variants' then
    new.status := 'pending';
  else
    new.label := 'unverified';
  end if;
  new.created_at := now();
  return new;
end $$;
revoke execute on function public.before_community_insert() from public, anon, authenticated;
drop trigger if exists name_variants_before_insert on public.name_variants;
create trigger name_variants_before_insert before insert on public.name_variants
  for each row execute function public.before_community_insert();
drop trigger if exists community_claims_before_insert on public.community_claims;
create trigger community_claims_before_insert before insert on public.community_claims
  for each row execute function public.before_community_insert();

-- 2. The Plant.id confidence on a sighting was whatever the phone sent. The identify
--    function now records each result server-side; a sighting only keeps a confidence
--    that matches one of the user's own identifications from the last day.
alter table public.identify_requests add column if not exists suggestions jsonb;

-- 3. A sighting could point at another user's photo. Photos must be in the user's own folder.
create or replace function public.before_sighting_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
declare v_prob numeric;
begin
  if (select count(*) from public.sightings
      where user_id = new.user_id and created_at > now() - interval '1 day') >= 10 then
    raise exception 'Daily sighting limit reached (10 per day)';
  end if;
  if new.image_path is null or split_part(new.image_path, '/', 1) <> new.user_id::text then
    raise exception 'Photo must be uploaded to your own folder';
  end if;

  new.api_confidence := null;
  if new.api_species is not null then
    select max((s->>'probability')::numeric) * 100 into v_prob
      from public.identify_requests r, jsonb_array_elements(coalesce(r.suggestions, '[]'::jsonb)) s
     where r.user_id = new.user_id and r.created_at > now() - interval '1 day'
       and s->>'name' = new.api_species;
    if v_prob is null then
      new.api_species := null;   -- not something Plant.id actually suggested to this user
    else
      new.api_confidence := round(v_prob, 2);
    end if;
  end if;

  new.status := 'pending';
  new.created_at := now();
  new.updated_at := now();
  return new;
end $$;

create or replace function public.resubmit_sighting(p_sighting_id bigint, p_image_path text) returns text
language plpgsql security definer set search_path = '' as $$
declare v_old text;
begin
  if split_part(coalesce(p_image_path, ''), '/', 1) <> (select auth.uid())::text then
    raise exception 'Photo must be uploaded to your own folder';
  end if;
  select image_path into v_old from public.sightings
   where id = p_sighting_id and user_id = (select auth.uid()) and status = 'retake_requested'
   for update;
  if not found then raise exception 'Nothing to resubmit'; end if;
  update public.sightings set image_path = p_image_path, status = 'pending', updated_at = now()
   where id = p_sighting_id;
  return v_old;
end $$;

-- 4. The daily identify limit was a client-supplied parameter. Cap it on the server.
create or replace function public.use_identify_quota(p_limit integer default 20) returns integer
language plpgsql security definer set search_path = '' as $$
declare
  v_uid uuid := (select auth.uid());
  v_limit integer := least(greatest(coalesce(p_limit, 20), 1), 20);
  v_used integer;
begin
  if v_uid is null then raise exception 'Sign in to identify plants'; end if;
  select count(*) into v_used from public.identify_requests
   where user_id = v_uid and created_at > now() - interval '1 day';
  if v_used >= v_limit then
    raise exception 'Daily identification limit reached (%). Try again tomorrow.', v_limit;
  end if;
  insert into public.identify_requests (user_id) values (v_uid);
  return v_limit - v_used - 1;
end $$;

-- 5. Public map: hide the place name of blurred sightings, and never publish more than
--    ~100 m precision for unblurred ones (exact points stay visible to experts and admins).
create or replace function public.public_sightings(p_plant_id bigint default null)
returns table(sighting_id bigint, plant_id bigint, local_name text, latitude numeric, longitude numeric,
              is_blurred boolean, location_name text, confirmed_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select s.id, s.plant_id, p.local_name,
         case when s.blur_location then round(s.latitude, 1) else round(s.latitude, 3) end,
         case when s.blur_location then round(s.longitude, 1) else round(s.longitude, 3) end,
         s.blur_location,
         case when s.blur_location then null else s.location_name end,
         s.updated_at
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  where s.status = 'confirmed' and not p.is_sensitive
    and (p_plant_id is null or s.plant_id = p_plant_id)
$$;

-- 6. The leaderboard was readable without signing in and exposed every user's account id.
--    Now: signed-in users only, and only your own id is returned (to highlight your row).
create or replace function public.leaderboard(p_limit integer default 20)
returns table(user_id uuid, display_name text, confirmed_sightings bigint, reputation_points integer)
language sql stable security definer set search_path = '' as $$
  select case when pr.id = (select auth.uid()) then pr.id end, pr.display_name,
         count(s.id) filter (where s.status = 'confirmed'), pr.reputation_points
  from public.profiles pr left join public.sightings s on s.user_id = pr.id
  where pr.role = 'citizen'
  group by pr.id
  order by 3 desc, 4 desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50)
$$;
revoke execute on function public.leaderboard(integer) from public, anon;
grant execute on function public.leaderboard(integer) to authenticated;

-- 7. Length limits on free text (a 5,000-character display name was accepted).
alter table public.profiles        add constraint profiles_display_name_len  check (char_length(display_name) between 1 and 60);
alter table public.name_variants   add constraint name_variants_local_len    check (char_length(local_name) between 1 and 80);
alter table public.name_variants   add constraint name_variants_district_len check (district is null or char_length(district) <= 80);
alter table public.name_variants   add constraint name_variants_source_len   check (source_person is null or char_length(source_person) <= 120);
alter table public.community_claims add constraint claims_text_len           check (char_length(claim_text) between 1 and 1000);
alter table public.community_claims add constraint claims_source_len         check (source_person is null or char_length(source_person) <= 120);
alter table public.sightings       add constraint sightings_location_len     check (location_name is null or char_length(location_name) <= 200);
alter table public.sightings       add constraint sightings_species_len      check (api_species is null or char_length(api_species) <= 200);
alter table public.sightings       add constraint sightings_image_len        check (char_length(image_path) <= 300);
alter table public.expert_reviews  add constraint reviews_feedback_len       check (feedback is null or char_length(feedback) <= 1000);

-- 8. Defence in depth: the API roles never need TRUNCATE (it ignores row-level security).
revoke truncate on all tables in schema public from anon, authenticated;
