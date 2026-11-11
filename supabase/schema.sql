-- NunuLo database schema: a snapshot of the live Supabase project (30 Oct 2026, updated 2 Nov 2026),
-- followed by the version 2.0.0 changes (iteration 6, 11 Nov 2026) at the end of the file.
--
-- The files in migrations/ only hold the changes made from iteration 3 onwards. The first
-- tables, policies and functions were created in the Supabase dashboard, so this file is the
-- one that can rebuild the whole database. It already includes every migration: iterations 3 to 5
-- are merged into the sections below, and the iteration 6 migrations are appended unchanged at the end
-- (they only use `create or replace`, `alter` and `drop ... create`, so the file still runs top to bottom).
--
-- How to use it on a new Supabase project:
--   1. Run this whole file in the SQL editor (as postgres).
--   2. Change the project URL in push_new_notification() to the new project's URL.
--   3. Deploy the Edge Functions in functions/ and set their secrets (see README).
--   4. Load the plant library and sources (they are data, not schema).
--
-- Generated from the database catalog (pg_get_functiondef, pg_policies, pg_get_triggerdef,
-- pg_get_indexdef), then ordered so it runs top to bottom.

create extension if not exists pg_net schema extensions;

-- =========================================================================================
-- Tables (foreign keys are added after all tables exist)
-- =========================================================================================

-- Accounts: one row per auth user, created by handle_new_user().
create table public.profiles (
  id uuid not null,
  display_name text default 'Citizen scientist'::text not null,
  role text default 'citizen'::text not null,
  reputation_points integer default 0 not null,
  consent_accepted_at timestamp with time zone,
  created_at timestamp with time zone default now() not null,
  constraint profiles_pkey primary key (id),
  constraint profiles_display_name_len check (((char_length(display_name) >= 1) and (char_length(display_name) <= 60))),
  constraint profiles_role_check check ((role = any (array['citizen'::text, 'expert'::text, 'admin'::text])))
);

-- Cited, expert-curated plant library.
create table public.verified_plants (
  id bigint generated always as identity not null,
  scientific_name text not null,
  local_name text not null,
  common_name text,
  family text,
  category text default 'Herb'::text not null,
  part_used text,
  preparation text,
  illness_treated text,
  warnings text,
  primary_image_url text,
  is_sensitive boolean default false not null,
  is_sample boolean default false not null,
  updated_at timestamp with time zone default now() not null,
  image_credit text,
  synonyms text,
  ailment_tags text,
  constraint verified_plants_scientific_name_key unique (scientific_name),
  constraint verified_plants_pkey primary key (id),
  constraint verified_plants_category_check check ((category = any (array['Herb'::text, 'Shrub'::text, 'Tree'::text, 'Climber'::text, 'Fern'::text, 'Other'::text])))
);

create table public.source_citations (
  id bigint generated always as identity not null,
  author text not null,
  year integer not null,
  title text not null,
  journal_or_doi text,
  notes text,
  constraint source_citations_pkey primary key (id)
);

-- Which sources support which plant (many-to-many), with an optional page number.
create table public.plant_citations (
  plant_id bigint not null,
  citation_id bigint not null,
  page text,
  constraint plant_citations_pkey primary key (plant_id, citation_id)
);

create table public.look_alikes (
  id bigint generated always as identity not null,
  plant_id bigint not null,
  look_alike_name text not null,
  look_alike_plant_id bigint,
  is_toxic boolean default false not null,
  distinguishing_feature text,
  constraint look_alikes_pkey primary key (id)
);

-- Geo-tagged photo submissions, verified by experts.
create table public.sightings (
  id bigint generated always as identity not null,
  user_id uuid default auth.uid() not null,
  plant_id bigint,
  latitude numeric(9,6) not null,
  longitude numeric(9,6) not null,
  location_name text,
  blur_location boolean default false not null,
  image_path text not null,
  api_species text,
  api_confidence numeric(5,2),
  status text default 'pending'::text not null,
  created_at timestamp with time zone default now() not null,
  updated_at timestamp with time zone default now() not null,
  constraint sightings_pkey primary key (id),
  constraint sightings_image_len check ((char_length(image_path) <= 300)),
  constraint sightings_latitude_check check (((latitude >= ('-90'::integer)::numeric) and (latitude <= (90)::numeric))),
  constraint sightings_location_len check (((location_name is null) or (char_length(location_name) <= 200))),
  constraint sightings_longitude_check check (((longitude >= ('-180'::integer)::numeric) and (longitude <= (180)::numeric))),
  constraint sightings_species_len check (((api_species is null) or (char_length(api_species) <= 200))),
  constraint sightings_status_check check ((status = any (array['pending'::text, 'confirmed'::text, 'retake_requested'::text, 'rejected'::text])))
);

create table public.expert_reviews (
  id bigint generated always as identity not null,
  sighting_id bigint not null,
  expert_id uuid not null,
  decision text not null,
  confirmed_plant_id bigint,
  citation_id bigint,
  feedback text,
  created_at timestamp with time zone default now() not null,
  constraint expert_reviews_pkey primary key (id),
  constraint expert_reviews_decision_check check ((decision = any (array['confirmed'::text, 'retake_requested'::text, 'rejected'::text]))),
  constraint reviews_feedback_len check (((feedback is null) or (char_length(feedback) <= 1000)))
);

-- Local names suggested by the community; public only after expert approval.
create table public.name_variants (
  id bigint generated always as identity not null,
  plant_id bigint not null,
  sighting_id bigint,
  submitted_by uuid default auth.uid() not null,
  local_name text not null,
  district text,
  source_person text,
  consent_given boolean default false not null,
  status text default 'pending'::text not null,
  created_at timestamp with time zone default now() not null,
  constraint name_variants_pkey primary key (id),
  constraint name_variants_district_len check (((district is null) or (char_length(district) <= 80))),
  constraint name_variants_local_len check (((char_length(local_name) >= 1) and (char_length(local_name) <= 80))),
  constraint name_variants_source_len check (((source_person is null) or (char_length(source_person) <= 120))),
  constraint name_variants_status_check check ((status = any (array['pending'::text, 'approved'::text, 'rejected'::text])))
);

-- Traditional-use claims from the community; experts label them, never "verified".
create table public.community_claims (
  id bigint generated always as identity not null,
  plant_id bigint,
  sighting_id bigint,
  submitted_by uuid default auth.uid() not null,
  claim_text text not null,
  source_person text,
  consent_given boolean default false not null,
  label text default 'unverified'::text not null,
  created_at timestamp with time zone default now() not null,
  constraint community_claims_pkey primary key (id),
  constraint claims_source_len check (((source_person is null) or (char_length(source_person) <= 120))),
  constraint claims_text_len check (((char_length(claim_text) >= 1) and (char_length(claim_text) <= 1000))),
  constraint community_claims_label_check check ((label = any (array['unverified'::text, 'needs_research'::text, 'rejected'::text])))
);

create table public.gamification_badges (
  id bigint generated always as identity not null,
  name text not null,
  description text not null,
  icon text default 'leaf'::text not null,
  points_threshold integer not null,
  constraint gamification_badges_name_key unique (name),
  constraint gamification_badges_pkey primary key (id)
);

create table public.user_badges (
  user_id uuid not null,
  badge_id bigint not null,
  awarded_at timestamp with time zone default now() not null,
  constraint user_badges_pkey primary key (user_id, badge_id)
);

create table public.reputation_logs (
  id bigint generated always as identity not null,
  user_id uuid not null,
  points_delta integer not null,
  reason text not null,
  action_type text not null,
  created_at timestamp with time zone default now() not null,
  constraint reputation_logs_pkey primary key (id),
  constraint reputation_logs_action_type_check check ((action_type = any (array['SIGHTING_SUBMITTED'::text, 'SIGHTING_CONFIRMED'::text, 'SIGHTING_REJECTED'::text, 'SIGHTING_WITHDRAWN'::text])))
);

create table public.notifications (
  id bigint generated always as identity not null,
  user_id uuid not null,
  title text not null,
  message text not null,
  is_read boolean default false not null,
  created_at timestamp with time zone default now() not null,
  pushed_at timestamp with time zone,
  constraint notifications_pkey primary key (id)
);

-- FCM tokens for push notifications (one row per phone).
create table public.device_tokens (
  token text not null,
  user_id uuid not null,
  updated_at timestamp with time zone default now() not null,
  constraint device_tokens_pkey primary key (token)
);

-- One row per Plant.id call; used for the daily quota and to check the species a sighting claims.
create table public.identify_requests (
  id bigint generated always as identity not null,
  user_id uuid not null,
  created_at timestamp with time zone default now() not null,
  suggestions jsonb,
  constraint identify_requests_pkey primary key (id)
);

-- Personal workspace: bookmarks with an optional field note, and library search history.
create table public.saved_items (
  id bigint generated always as identity not null,
  user_id uuid default auth.uid() not null,
  plant_id bigint not null,
  note_text text,
  created_at timestamp with time zone default now() not null,
  updated_at timestamp with time zone default now() not null,
  constraint saved_items_user_id_plant_id_key unique (user_id, plant_id),
  constraint saved_items_user_plant_key unique (user_id, plant_id),
  constraint saved_items_pkey primary key (id),
  constraint saved_items_note_length check (((note_text is null) or (length(note_text) <= 1000)))
);

create table public.search_history (
  id bigint generated always as identity not null,
  user_id uuid default auth.uid() not null,
  query text not null,
  created_at timestamp with time zone default now() not null,
  constraint search_history_pkey primary key (id),
  constraint search_history_query_length check (((length(query) >= 1) and (length(query) <= 100)))
);

-- =========================================================================================
-- Foreign keys
-- =========================================================================================

alter table public.profiles add constraint profiles_id_fkey foreign key (id) references auth.users(id) on delete cascade;
alter table public.plant_citations add constraint plant_citations_citation_id_fkey foreign key (citation_id) references public.source_citations(id) on delete cascade;
alter table public.plant_citations add constraint plant_citations_plant_id_fkey foreign key (plant_id) references public.verified_plants(id) on delete cascade;
alter table public.look_alikes add constraint look_alikes_look_alike_plant_id_fkey foreign key (look_alike_plant_id) references public.verified_plants(id) on delete set null;
alter table public.look_alikes add constraint look_alikes_plant_id_fkey foreign key (plant_id) references public.verified_plants(id) on delete cascade;
alter table public.sightings add constraint sightings_plant_id_fkey foreign key (plant_id) references public.verified_plants(id) on delete set null;
alter table public.sightings add constraint sightings_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.expert_reviews add constraint expert_reviews_citation_id_fkey foreign key (citation_id) references public.source_citations(id) on delete set null;
alter table public.expert_reviews add constraint expert_reviews_confirmed_plant_id_fkey foreign key (confirmed_plant_id) references public.verified_plants(id) on delete set null;
alter table public.expert_reviews add constraint expert_reviews_expert_id_fkey foreign key (expert_id) references public.profiles(id) on delete cascade;
alter table public.expert_reviews add constraint expert_reviews_sighting_id_fkey foreign key (sighting_id) references public.sightings(id) on delete cascade;
alter table public.name_variants add constraint name_variants_plant_id_fkey foreign key (plant_id) references public.verified_plants(id) on delete cascade;
alter table public.name_variants add constraint name_variants_sighting_id_fkey foreign key (sighting_id) references public.sightings(id) on delete set null;
alter table public.name_variants add constraint name_variants_submitted_by_fkey foreign key (submitted_by) references public.profiles(id) on delete cascade;
alter table public.community_claims add constraint community_claims_plant_id_fkey foreign key (plant_id) references public.verified_plants(id) on delete set null;
alter table public.community_claims add constraint community_claims_sighting_id_fkey foreign key (sighting_id) references public.sightings(id) on delete set null;
alter table public.community_claims add constraint community_claims_submitted_by_fkey foreign key (submitted_by) references public.profiles(id) on delete cascade;
alter table public.user_badges add constraint user_badges_badge_id_fkey foreign key (badge_id) references public.gamification_badges(id) on delete cascade;
alter table public.user_badges add constraint user_badges_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.reputation_logs add constraint reputation_logs_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.notifications add constraint notifications_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.device_tokens add constraint device_tokens_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.identify_requests add constraint identify_requests_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.saved_items add constraint saved_items_plant_id_fkey foreign key (plant_id) references public.verified_plants(id) on delete cascade;
alter table public.saved_items add constraint saved_items_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;
alter table public.search_history add constraint search_history_user_id_fkey foreign key (user_id) references public.profiles(id) on delete cascade;

-- =========================================================================================
-- Indexes (one per foreign key, plus the ones queries filter on)
-- =========================================================================================

create index community_claims_plant_id_idx on public.community_claims using btree (plant_id);
create index community_claims_sighting_id_idx on public.community_claims using btree (sighting_id);
create index community_claims_submitted_by_idx on public.community_claims using btree (submitted_by);
create index expert_reviews_citation_id_idx on public.expert_reviews using btree (citation_id);
create index expert_reviews_confirmed_plant_id_idx on public.expert_reviews using btree (confirmed_plant_id);
create index expert_reviews_expert_id_idx on public.expert_reviews using btree (expert_id);
create index expert_reviews_sighting_id_idx on public.expert_reviews using btree (sighting_id);
create index identify_requests_user_day on public.identify_requests using btree (user_id, created_at);
create index look_alikes_look_alike_plant_id_idx on public.look_alikes using btree (look_alike_plant_id);
create index look_alikes_plant_id_idx on public.look_alikes using btree (plant_id);
create index name_variants_plant_id_idx on public.name_variants using btree (plant_id);
create index name_variants_sighting_id_idx on public.name_variants using btree (sighting_id);
create index name_variants_submitted_by_idx on public.name_variants using btree (submitted_by);
create index notifications_user_id_idx on public.notifications using btree (user_id);
create index plant_citations_citation_id_idx on public.plant_citations using btree (citation_id);
create index reputation_logs_user_id_idx on public.reputation_logs using btree (user_id);
create index saved_items_plant_id_idx on public.saved_items using btree (plant_id);
create index search_history_user_id_idx on public.search_history using btree (user_id);
create index sightings_plant_id_idx on public.sightings using btree (plant_id);
create index sightings_status_idx on public.sightings using btree (status);
create index sightings_user_id_idx on public.sightings using btree (user_id);
create index user_badges_badge_id_idx on public.user_badges using btree (badge_id);

-- =========================================================================================
-- Functions
-- All run as SECURITY DEFINER with an empty search_path, and check the caller's role inside.
-- =========================================================================================

-- Role helpers (used by RLS policies).
create or replace function public.is_admin()
 returns boolean
 language sql
 stable security definer
 set search_path to ''
as $function$
  select coalesce((select role = 'admin' from public.profiles where id = (select auth.uid())), false)
$function$;

create or replace function public.is_expert_or_admin()
 returns boolean
 language sql
 stable security definer
 set search_path to ''
as $function$
  select coalesce((select role in ('expert','admin') from public.profiles where id = (select auth.uid())), false)
$function$;

-- Points and badges.
create or replace function public.award_badges(p_user uuid)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  insert into public.user_badges (user_id, badge_id)
  select p_user, b.id from public.gamification_badges b
  join public.profiles p on p.id = p_user
  where p.reputation_points >= b.points_threshold
  on conflict do nothing;
end $function$;

create or replace function public.add_points(p_user uuid, p_delta integer, p_reason text, p_action text)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  update public.profiles set reputation_points = reputation_points + p_delta where id = p_user;
  insert into public.reputation_logs (user_id, points_delta, reason, action_type)
  values (p_user, p_delta, p_reason, p_action);
  perform public.award_badges(p_user);
end $function$;

-- Trigger functions.
create or replace function public.handle_new_user()
 returns trigger
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  insert into public.profiles (id, display_name)
  values (new.id, coalesce(nullif(new.raw_user_meta_data->>'display_name',''), 'Citizen scientist'));
  return new;
end $function$;

create or replace function public.before_sighting_insert()
 returns trigger
 language plpgsql
 security definer
 set search_path to ''
as $function$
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

create or replace function public.after_sighting_insert()
 returns trigger
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  perform public.add_points(new.user_id, 10, 'Sighting submitted', 'SIGHTING_SUBMITTED');
  return new;
end $function$;

create or replace function public.before_community_insert() returns trigger
language plpgsql security definer set search_path to '' as $function$
begin
  if tg_table_name = 'name_variants' then
    if (select count(*) from public.name_variants
        where submitted_by = new.submitted_by and created_at > now() - interval '1 day') >= 10 then
      raise exception 'Daily local name limit reached (10 per day)';
    end if;
    new.status := 'pending';
  else
    if (select count(*) from public.community_claims
        where submitted_by = new.submitted_by and created_at > now() - interval '1 day') >= 10 then
      raise exception 'Daily claim limit reached (10 per day)';
    end if;
    new.label := 'unverified';
  end if;
  new.created_at := now();
  return new;
end $function$;

create or replace function public.notify_experts_new_sighting()
 returns trigger
 language plpgsql
 security definer
 set search_path to ''
as $function$
declare v_name text;
begin
  select coalesce(p.local_name, new.api_species, 'Unidentified plant') into v_name
  from (select 1) x left join public.verified_plants p on p.id = new.plant_id;
  insert into public.notifications (user_id, title, message)
  select pr.id, 'New sighting waiting for review',
         coalesce(v_name, 'Unidentified plant') || ' from ' || coalesce(nullif(trim(new.location_name), ''), 'an unknown place')
  from public.profiles pr
  where pr.role in ('expert', 'admin') and pr.id <> new.user_id;
  return new;
end $function$;

-- Calls the send-push Edge Function for each new notification. Change the URL for a new project.
create or replace function public.push_new_notification()
 returns trigger
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  perform net.http_post(
    url := 'https://zxqdmlgxrdqzgdhcjcsx.supabase.co/functions/v1/send-push',
    body := jsonb_build_object('notification_id', new.id),
    headers := '{"Content-Type": "application/json"}'::jsonb
  );
  return new;
end $function$;

-- Citizen actions.
create or replace function public.use_identify_quota(p_limit integer default 20)
 returns integer
 language plpgsql
 security definer
 set search_path to ''
as $function$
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
end $function$;

create or replace function public.resubmit_sighting(p_sighting_id bigint, p_image_path text)
 returns text
 language plpgsql
 security definer
 set search_path to ''
as $function$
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
end $function$;

create or replace function public.withdraw_sighting(p_id bigint)
 returns text
 language plpgsql
 security definer
 set search_path to ''
as $function$
declare v_path text; v_uid uuid := (select auth.uid());
begin
  select image_path into v_path from public.sightings
   where id = p_id and user_id = v_uid and status = 'pending'
   for update;
  if not found then raise exception 'Only your own pending sightings can be withdrawn'; end if;
  delete from public.name_variants where sighting_id = p_id;
  delete from public.community_claims where sighting_id = p_id;
  perform public.add_points(v_uid, -10, 'Sighting withdrawn', 'SIGHTING_WITHDRAWN');
  delete from public.sightings where id = p_id;
  return v_path;
end $function$;

create or replace function public.my_progress()
 returns table(reputation_points integer, confirmed_sightings bigint, total_sightings bigint)
 language sql
 stable security definer
 set search_path to ''
as $function$
  select pr.reputation_points,
         (select count(*) from public.sightings s where s.user_id = pr.id and s.status = 'confirmed'),
         (select count(*) from public.sightings s where s.user_id = pr.id)
  from public.profiles pr where pr.id = (select auth.uid())
$function$;

create or replace function public.leaderboard(p_limit integer default 20)
 returns table(user_id uuid, display_name text, confirmed_sightings bigint, reputation_points integer)
 language sql
 stable security definer
 set search_path to ''
as $function$
  select case when pr.id = (select auth.uid()) then pr.id end, pr.display_name,
         count(s.id) filter (where s.status = 'confirmed'), pr.reputation_points
  from public.profiles pr left join public.sightings s on s.user_id = pr.id
  where pr.role = 'citizen'
  group by pr.id
  order by 4 desc, 3 desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50)
$function$;

create or replace function public.register_device_token(p_token text)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  if (select auth.uid()) is null then raise exception 'Not signed in'; end if;
  if p_token is null or length(p_token) not between 20 and 4096 then raise exception 'Invalid token'; end if;
  insert into public.device_tokens (token, user_id) values (p_token, (select auth.uid()))
  on conflict (token) do update set user_id = excluded.user_id, updated_at = now();
end $function$;

create or replace function public.unregister_device_token(p_token text)
 returns void
 language sql
 security definer
 set search_path to ''
as $function$
  delete from public.device_tokens where token = p_token and user_id = (select auth.uid());
$function$;

-- Public read-only views of community data (guests may call these).
create or replace function public.public_sightings(p_plant_id bigint default null::bigint)
 returns table(sighting_id bigint, plant_id bigint, local_name text, latitude numeric, longitude numeric, is_blurred boolean, location_name text, confirmed_at timestamp with time zone)
 language sql
 stable security definer
 set search_path to ''
as $function$
  select s.id, s.plant_id, p.local_name,
         case when s.blur_location then round(s.latitude, 1) else round(s.latitude, 3) end,
         case when s.blur_location then round(s.longitude, 1) else round(s.longitude, 3) end,
         s.blur_location,
         case when s.blur_location then null else s.location_name end,
         s.updated_at
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  where s.status = 'confirmed' and not p.is_sensitive
    and (p_plant_id is null or s.plant_id = p_plant_id)
$function$;

create or replace function public.public_name_variants()
 returns table(plant_id bigint, local_name text, district text, source_person text)
 language sql
 stable security definer
 set search_path to ''
as $function$
  select v.plant_id, v.local_name, v.district, case when v.consent_given then v.source_person end
  from public.name_variants v
  where v.status = 'approved'
  order by v.plant_id, v.local_name
$function$;

-- Expert actions.
create or replace function public.review_sighting(p_sighting_id bigint, p_decision text, p_confirmed_plant_id bigint default null::bigint, p_feedback text default null::text, p_citation_id bigint default null::bigint)
returns void language plpgsql security definer set search_path to '' as $function$
declare s public.sightings; plant_name text;
begin
  if not public.is_expert_or_admin() then raise exception 'Only experts can review sightings'; end if;
  select * into s from public.sightings where id = p_sighting_id for update;
  if not found then raise exception 'Sighting not found'; end if;
  if s.user_id = (select auth.uid()) then raise exception 'You cannot review your own sighting'; end if;
  if s.status <> 'pending' then raise exception 'Sighting is not pending'; end if;
  if p_decision not in ('confirmed','retake_requested','rejected') then raise exception 'Invalid decision'; end if;
  if p_decision in ('retake_requested','rejected') and coalesce(trim(p_feedback),'') = '' then
    raise exception 'A reason is required'; end if;
  if p_decision = 'confirmed' and coalesce(p_confirmed_plant_id, s.plant_id) is null then
    raise exception 'Choose the confirmed species'; end if;

  insert into public.expert_reviews (sighting_id, expert_id, decision, confirmed_plant_id, citation_id, feedback)
  values (p_sighting_id, (select auth.uid()), p_decision, coalesce(p_confirmed_plant_id, s.plant_id), p_citation_id, p_feedback);

  update public.sightings
     set status = p_decision,
         plant_id = case when p_decision = 'confirmed' then coalesce(p_confirmed_plant_id, s.plant_id) else plant_id end,
         updated_at = now()
   where id = p_sighting_id;

  select local_name into plant_name from public.verified_plants where id = coalesce(p_confirmed_plant_id, s.plant_id);

  if p_decision = 'confirmed' then
    perform public.add_points(s.user_id, 50, 'Sighting confirmed', 'SIGHTING_CONFIRMED');
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting confirmed', coalesce(plant_name,'Your sighting') || ' was confirmed. +50 points.' || coalesce(' Note: ' || p_feedback, ''));
  elsif p_decision = 'retake_requested' then
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Retake requested', p_feedback);
  else
    perform public.add_points(s.user_id, -10, 'Sighting rejected', 'SIGHTING_REJECTED');
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting not accepted', p_feedback || ' The 10 points for this sighting were taken back.');
  end if;
end $function$;

create or replace function public.review_name_variant(p_id bigint, p_status text)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  if not public.is_expert_or_admin() then raise exception 'Only experts can review names'; end if;
  if p_status not in ('approved','rejected') then raise exception 'Invalid status'; end if;
  update public.name_variants set status = p_status
   where id = p_id and submitted_by <> (select auth.uid());
  if not found then raise exception 'Name not found or own submission'; end if;
end $function$;

create or replace function public.label_claim(p_id bigint, p_label text)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  if not public.is_expert_or_admin() then raise exception 'Only experts can label claims'; end if;
  if p_label not in ('unverified','needs_research','rejected') then raise exception 'Invalid label'; end if;
  update public.community_claims set label = p_label where id = p_id and submitted_by <> (select auth.uid());
  if not found then raise exception 'Claim not found or own submission'; end if;
end $function$;

create or replace function public.delete_community_item(p_kind text, p_id bigint)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  if not public.is_expert_or_admin() then raise exception 'Only experts can delete community submissions'; end if;
  if p_kind = 'name' then
    delete from public.name_variants where id = p_id;
  elsif p_kind = 'claim' then
    delete from public.community_claims where id = p_id;
  else
    raise exception 'Unknown item type';
  end if;
  if not found then raise exception 'Item not found'; end if;
end $function$;

-- Admin actions.
create or replace function public.set_user_role(p_user uuid, p_role text)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
declare
  v_current text;
begin
  if not public.is_admin() then raise exception 'Only admins can change roles'; end if;
  if p_user = (select auth.uid()) then raise exception 'You cannot change your own role'; end if;
  if p_role not in ('citizen', 'expert') then raise exception 'Users can only be made a citizen or an expert'; end if;
  select role into v_current from public.profiles where id = p_user;
  if v_current is null then raise exception 'User not found'; end if;
  if v_current = 'admin' then raise exception 'An admin''s role cannot be changed in the app'; end if;
  update public.profiles set role = p_role where id = p_user;
end $function$;

create or replace function public.delete_plant(p_id bigint)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  if not public.is_admin() then raise exception 'Only admins can delete plants'; end if;
  if exists (select 1 from public.sightings where plant_id = p_id)
     or exists (select 1 from public.community_claims where plant_id = p_id)
     or exists (select 1 from public.expert_reviews where confirmed_plant_id = p_id) then
    raise exception 'This plant has sightings, claims or reviews; mark it as a sample or sensitive instead';
  end if;
  delete from public.verified_plants where id = p_id;
  if not found then raise exception 'Plant not found'; end if;
end $function$;

create or replace function public.delete_citation(p_id bigint)
 returns void
 language plpgsql
 security definer
 set search_path to ''
as $function$
begin
  if not public.is_admin() then raise exception 'Only admins can delete sources'; end if;
  if exists (
    select 1 from public.plant_citations pc
    join public.verified_plants p on p.id = pc.plant_id and not p.is_sample
    where pc.citation_id = p_id
      and not exists (select 1 from public.plant_citations o
                      where o.plant_id = pc.plant_id and o.citation_id <> p_id)
  ) then
    raise exception 'A plant would be left without a source; link another source to it first';
  end if;
  delete from public.source_citations where id = p_id;
  if not found then raise exception 'Source not found'; end if;
end $function$;

create or replace function public.export_confirmed_sightings()
 returns table(sighting_id bigint, scientific_name text, local_name text, latitude numeric, longitude numeric, is_blurred boolean, location_name text, api_confidence numeric, confirmed_at timestamp with time zone)
 language plpgsql
 stable security definer
 set search_path to ''
as $function$
begin
  if not public.is_admin() then raise exception 'Only admins can export data'; end if;
  return query
  select s.id, p.scientific_name, p.local_name,
         case when s.blur_location or p.is_sensitive then round(s.latitude, 1) else s.latitude end,
         case when s.blur_location or p.is_sensitive then round(s.longitude, 1) else s.longitude end,
         (s.blur_location or p.is_sensitive), s.location_name, s.api_confidence, s.updated_at
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  where s.status = 'confirmed' order by s.updated_at;
end $function$;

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
    'library', jsonb_build_object(
        'plants', (select count(*) from public.verified_plants),
        'citations', (select count(*) from public.source_citations),
        'no_look_alikes', (select count(*) from public.verified_plants p
            where not exists (select 1 from public.look_alikes l where l.plant_id = p.id)),
        'no_photo', (select count(*) from public.verified_plants where primary_image_url is null))
  ) into result;
  return result;
end $function$;

-- =========================================================================================
-- Triggers
-- =========================================================================================

create trigger on_auth_user_created after insert on auth.users for each row execute function public.handle_new_user();
create trigger sightings_before_insert before insert on public.sightings for each row execute function public.before_sighting_insert();
create trigger sightings_after_insert after insert on public.sightings for each row execute function public.after_sighting_insert();
create trigger notify_experts_new_sighting after insert on public.sightings for each row execute function public.notify_experts_new_sighting();
create trigger name_variants_before_insert before insert on public.name_variants for each row execute function public.before_community_insert();
create trigger community_claims_before_insert before insert on public.community_claims for each row execute function public.before_community_insert();
create trigger push_new_notification after insert on public.notifications for each row execute function public.push_new_notification();

-- =========================================================================================
-- Row level security
-- =========================================================================================

alter table public.community_claims enable row level security;
alter table public.device_tokens enable row level security;
alter table public.expert_reviews enable row level security;
alter table public.gamification_badges enable row level security;
alter table public.identify_requests enable row level security;  -- no policies: only functions touch it
alter table public.look_alikes enable row level security;
alter table public.name_variants enable row level security;
alter table public.notifications enable row level security;
alter table public.plant_citations enable row level security;
alter table public.profiles enable row level security;
alter table public.reputation_logs enable row level security;
alter table public.saved_items enable row level security;
alter table public.search_history enable row level security;
alter table public.sightings enable row level security;
alter table public.source_citations enable row level security;
alter table public.user_badges enable row level security;
alter table public.verified_plants enable row level security;

-- Library: everyone reads; experts and admins edit; only admins delete.
create policy plants_read on public.verified_plants for select to anon, authenticated using (true);
create policy plants_insert on public.verified_plants for insert to authenticated with check ((select public.is_expert_or_admin()));
create policy plants_update on public.verified_plants for update to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
create policy plants_delete on public.verified_plants for delete to authenticated using ((select public.is_admin()));

create policy citations_read on public.source_citations for select to anon, authenticated using (true);
create policy citations_insert on public.source_citations for insert to authenticated with check ((select public.is_expert_or_admin()));
create policy citations_update on public.source_citations for update to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
create policy citations_delete on public.source_citations for delete to authenticated using ((select public.is_admin()));

create policy plant_citations_read on public.plant_citations for select to anon, authenticated using (true);
create policy plant_citations_curate on public.plant_citations for all to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));

create policy look_alikes_read on public.look_alikes for select to anon, authenticated using (true);
create policy look_alikes_curate on public.look_alikes for all to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));

create policy badges_read on public.gamification_badges for select to anon, authenticated using (true);
create policy badges_admin on public.gamification_badges for all to authenticated
  using (public.is_admin()) with check (public.is_admin());

-- Own rows only (experts and admins can also see profiles, sightings and community items).
create policy profiles_select on public.profiles for select to authenticated
  using (((id = (select auth.uid())) or public.is_expert_or_admin()));
create policy profiles_update_own on public.profiles for update to authenticated
  using ((id = (select auth.uid()))) with check ((id = (select auth.uid())));

create policy sightings_select on public.sightings for select to authenticated
  using (((user_id = (select auth.uid())) or public.is_expert_or_admin()));
create policy sightings_insert on public.sightings for insert to authenticated
  with check ((user_id = (select auth.uid())));

create policy reviews_select on public.expert_reviews for select to authenticated
  using ((public.is_expert_or_admin() or (exists (select 1 from public.sightings s
    where ((s.id = expert_reviews.sighting_id) and (s.user_id = (select auth.uid())))))));

create policy names_select on public.name_variants for select to authenticated
  using (((submitted_by = (select auth.uid())) or public.is_expert_or_admin()));
create policy names_insert on public.name_variants for insert to authenticated
  with check ((submitted_by = (select auth.uid())));

create policy claims_select on public.community_claims for select to authenticated
  using (((submitted_by = (select auth.uid())) or public.is_expert_or_admin()));
create policy claims_insert on public.community_claims for insert to authenticated
  with check ((submitted_by = (select auth.uid())));

create policy notif_select on public.notifications for select to authenticated using ((user_id = (select auth.uid())));
create policy notif_update on public.notifications for update to authenticated
  using ((user_id = (select auth.uid()))) with check ((user_id = (select auth.uid())));
create policy notif_delete on public.notifications for delete to authenticated using ((user_id = (select auth.uid())));

create policy rep_logs_select on public.reputation_logs for select to authenticated using ((user_id = (select auth.uid())));
create policy user_badges_select on public.user_badges for select to authenticated using ((user_id = (select auth.uid())));

create policy tokens_select_own on public.device_tokens for select to authenticated using ((user_id = (select auth.uid())));
create policy tokens_delete_own on public.device_tokens for delete to authenticated using ((user_id = (select auth.uid())));

create policy saved_select on public.saved_items for select to authenticated using ((user_id = (select auth.uid())));
create policy saved_insert on public.saved_items for insert to authenticated with check ((user_id = (select auth.uid())));
create policy saved_update on public.saved_items for update to authenticated
  using ((user_id = (select auth.uid()))) with check ((user_id = (select auth.uid())));
create policy saved_delete on public.saved_items for delete to authenticated using ((user_id = (select auth.uid())));

create policy search_select on public.search_history for select to authenticated using ((user_id = (select auth.uid())));
create policy search_insert on public.search_history for insert to authenticated with check ((user_id = (select auth.uid())));
create policy search_delete on public.search_history for delete to authenticated using ((user_id = (select auth.uid())));

-- =========================================================================================
-- Privileges
-- =========================================================================================

-- Nobody but the owner may empty a table.
revoke truncate on all tables in schema public from anon, authenticated;

-- Users may only change their name and consent time; notifications only their read flag.
-- Points and roles change only through the functions above.
revoke update on public.profiles from anon, authenticated;
grant update (display_name, consent_accepted_at) on public.profiles to authenticated;
revoke update on public.notifications from anon, authenticated;
grant update (is_read) on public.notifications to authenticated;

-- Functions: closed by default, then opened per role.
revoke execute on all functions in schema public from public, anon, authenticated;
grant execute on function public.public_sightings(bigint) to anon, authenticated;
grant execute on function public.public_name_variants() to anon, authenticated;
grant execute on function
  public.is_admin(), public.is_expert_or_admin(),
  public.use_identify_quota(integer), public.resubmit_sighting(bigint, text), public.withdraw_sighting(bigint),
  public.my_progress(), public.leaderboard(integer),
  public.register_device_token(text), public.unregister_device_token(text),
  public.review_sighting(bigint, text, bigint, text, bigint), public.review_name_variant(bigint, text),
  public.label_claim(bigint, text), public.delete_community_item(text, bigint),
  public.set_user_role(uuid, text), public.delete_plant(bigint), public.delete_citation(bigint),
  public.export_confirmed_sightings(), public.admin_analytics()
  to authenticated;
-- add_points, award_badges and the trigger functions stay closed.

-- =========================================================================================
-- Storage
-- =========================================================================================

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types) values
  ('sighting-photos', 'sighting-photos', false, 5242880, array['image/jpeg', 'image/png', 'image/webp']),
  ('plant-images', 'plant-images', true, 5242880, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

-- Sighting photos live in a folder named after the uploader's user id.
create policy sighting_photos_insert_own on storage.objects for insert to authenticated
  with check (((bucket_id = 'sighting-photos'::text) and ((storage.foldername(name))[1] = ((select auth.uid()))::text)));
create policy sighting_photos_read on storage.objects for select to authenticated
  using (((bucket_id = 'sighting-photos'::text) and (((storage.foldername(name))[1] = ((select auth.uid()))::text) or public.is_expert_or_admin())));
create policy sighting_photos_delete_own on storage.objects for delete to authenticated
  using (((bucket_id = 'sighting-photos'::text) and ((storage.foldername(name))[1] = ((select auth.uid()))::text)));

-- Library photos are public to read; only admins upload or change them.
create policy plant_images_admin_insert on storage.objects for insert to authenticated
  with check (((bucket_id = 'plant-images'::text) and public.is_admin()));
create policy plant_images_admin_update on storage.objects for update to authenticated
  using (((bucket_id = 'plant-images'::text) and public.is_admin()));
create policy plant_images_admin_delete on storage.objects for delete to authenticated
  using (((bucket_id = 'plant-images'::text) and public.is_admin()));

-- =========================================================================================
-- Reference data
-- =========================================================================================

insert into public.gamification_badges (name, description, icon, points_threshold) values
  ('First Sighting', 'Submitted your first sighting', 'leaf', 10),
  ('Kinabalu Scout', 'Reached 100 points', 'map', 100),
  ('Herbal Scholar', 'Reached 300 points', 'book', 300),
  ('Field Expert', 'Reached 600 points', 'award', 600);

-- =========================================================================================
-- Version 2.0.0 (iteration 6): identify gate, credentialed experts, published records and
-- capture evidence, reviewer byline, gate analytics. Copied from migrations/iteration6_*.sql
-- in the order they were applied.
-- =========================================================================================

-- ---- migrations/iteration6_gate.sql ----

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

-- ---- migrations/iteration6_expert.sql ----

-- Iteration 6 (v2.0.0), part 2: a credentialed expert.
-- Before this, "expert" was only a role flag an admin could flip, and admins could confirm sightings themselves.
-- Now: credentials are stored (expert_profiles), an admin records HOW they were checked, and only a verified
-- expert (role expert + approved profile) may confirm sightings, approve local names, label claims or sign off
-- a library entry. Admins cannot.

-- 1. Credentials -------------------------------------------------------------------------------------------

create table public.expert_profiles (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  title text,                                  -- e.g. "Dr"; shown publicly once approved
  full_name text not null,                     -- shown publicly once approved
  qualification text not null,                 -- shown publicly once approved
  affiliation text not null,                   -- shown publicly once approved
  specialty text,
  evidence text,                               -- staff page link or other proof; admins only
  status text not null default 'pending',
  is_demo boolean not null default false,      -- a placeholder account for demonstrations, never a real person
  entered_by uuid references public.profiles(id) on delete set null,  -- set when an admin typed it in for them
  applied_at timestamptz not null default now(),
  decided_by uuid references public.profiles(id) on delete set null,
  decided_at timestamptz,
  verification_note text,                      -- how the admin checked the credentials
  constraint expert_profiles_status_check check (status in ('pending','approved','rejected','revoked')),
  constraint expert_profiles_len check (
    char_length(full_name) between 1 and 120 and char_length(qualification) between 1 and 120
    and char_length(affiliation) between 1 and 120
    and (title is null or char_length(title) <= 30) and (specialty is null or char_length(specialty) <= 120)
    and (evidence is null or char_length(evidence) <= 500)
    and (verification_note is null or char_length(verification_note) <= 500))
);
create index expert_profiles_status_idx on public.expert_profiles (status);
create index expert_profiles_entered_by_idx on public.expert_profiles (entered_by);
create index expert_profiles_decided_by_idx on public.expert_profiles (decided_by);

alter table public.expert_profiles enable row level security;
-- A user sees their own application; admins see all. Nobody writes the table directly: only the functions below.
create policy expert_profiles_select on public.expert_profiles for select to authenticated
  using (user_id = (select auth.uid()) or (select public.is_admin()));
revoke all on public.expert_profiles from anon, authenticated;
grant select on public.expert_profiles to authenticated;

-- 2. Who counts as an expert -------------------------------------------------------------------------------

create or replace function public.is_verified_expert()
 returns boolean language sql stable security definer set search_path to '' as $function$
  select coalesce((
    select p.role = 'expert' and e.status = 'approved'
    from public.profiles p join public.expert_profiles e on e.user_id = p.id
    where p.id = (select auth.uid())), false)
$function$;

-- The line shown wherever an expert's decision is displayed. A demo account never shows a name or institution.
create or replace function public.expert_byline(p_user uuid)
 returns text language sql stable security definer set search_path to '' as $function$
  select case when e.is_demo then 'Demo expert (placeholder account)'
              else concat_ws(' ', nullif(trim(e.title), ''), e.full_name) || ', ' || e.affiliation end
  from public.expert_profiles e where e.user_id = p_user
$function$;

-- 3. Applying, entering and deciding -----------------------------------------------------------------------

create or replace function public.submit_expert_application(
  p_title text, p_full_name text, p_qualification text, p_affiliation text, p_specialty text, p_evidence text)
 returns void language plpgsql security definer set search_path to '' as $function$
declare v_uid uuid := (select auth.uid()); v_status text;
begin
  if v_uid is null then raise exception 'Sign in to apply'; end if;
  if coalesce(trim(p_full_name), '') = '' or coalesce(trim(p_qualification), '') = '' or coalesce(trim(p_affiliation), '') = '' then
    raise exception 'Full name, qualification and affiliation are required';
  end if;
  select status into v_status from public.expert_profiles where user_id = v_uid;
  if v_status in ('approved', 'revoked') then raise exception 'This application has already been decided'; end if;
  insert into public.expert_profiles (user_id, title, full_name, qualification, affiliation, specialty, evidence)
  values (v_uid, nullif(trim(p_title), ''), trim(p_full_name), trim(p_qualification), trim(p_affiliation),
          nullif(trim(p_specialty), ''), nullif(trim(p_evidence), ''))
  on conflict (user_id) do update set
    title = excluded.title, full_name = excluded.full_name, qualification = excluded.qualification,
    affiliation = excluded.affiliation, specialty = excluded.specialty, evidence = excluded.evidence,
    status = 'pending', applied_at = now(), decided_by = null, decided_at = null, verification_note = null;
  -- Tell the admins there is something to check.
  insert into public.notifications (user_id, title, message)
  select pr.id, 'New expert application', trim(p_full_name) || ' applied to review as an expert.'
  from public.profiles pr where pr.role = 'admin';
end $function$;

create or replace function public.admin_enter_expert(
  p_user uuid, p_title text, p_full_name text, p_qualification text, p_affiliation text, p_specialty text,
  p_evidence text, p_is_demo boolean)
 returns void language plpgsql security definer set search_path to '' as $function$
declare v_role text;
begin
  if not public.is_admin() then raise exception 'Only admins can enter an expert''s details'; end if;
  if p_user = (select auth.uid()) then raise exception 'You cannot enter yourself as an expert'; end if;
  select role into v_role from public.profiles where id = p_user;
  if v_role is null then raise exception 'User not found'; end if;
  if v_role = 'admin' then raise exception 'An admin cannot be made an expert'; end if;
  if coalesce(trim(p_full_name), '') = '' or coalesce(trim(p_qualification), '') = '' or coalesce(trim(p_affiliation), '') = '' then
    raise exception 'Full name, qualification and affiliation are required';
  end if;
  insert into public.expert_profiles (user_id, title, full_name, qualification, affiliation, specialty, evidence, is_demo, entered_by)
  values (p_user, nullif(trim(p_title), ''), trim(p_full_name), trim(p_qualification), trim(p_affiliation),
          nullif(trim(p_specialty), ''), nullif(trim(p_evidence), ''), coalesce(p_is_demo, false), (select auth.uid()))
  on conflict (user_id) do update set
    title = excluded.title, full_name = excluded.full_name, qualification = excluded.qualification,
    affiliation = excluded.affiliation, specialty = excluded.specialty, evidence = excluded.evidence,
    is_demo = excluded.is_demo, entered_by = excluded.entered_by,
    status = 'pending', applied_at = now(), decided_by = null, decided_at = null, verification_note = null;
end $function$;

create or replace function public.decide_expert_application(p_user uuid, p_approve boolean, p_note text)
 returns void language plpgsql security definer set search_path to '' as $function$
declare v_status text;
begin
  if not public.is_admin() then raise exception 'Only admins can decide expert applications'; end if;
  if p_user = (select auth.uid()) then raise exception 'You cannot decide your own application'; end if;
  if coalesce(trim(p_note), '') = '' then raise exception 'Say how the credentials were checked'; end if;
  select status into v_status from public.expert_profiles where user_id = p_user for update;
  if v_status is null then raise exception 'No application found'; end if;
  if v_status <> 'pending' then raise exception 'This application has already been decided'; end if;
  update public.expert_profiles
     set status = case when p_approve then 'approved' else 'rejected' end,
         decided_by = (select auth.uid()), decided_at = now(), verification_note = trim(p_note)
   where user_id = p_user;
  if p_approve then
    update public.profiles set role = 'expert' where id = p_user and role = 'citizen';
    insert into public.notifications (user_id, title, message)
    values (p_user, 'Expert application approved', 'You can now review sightings and sign off library entries.');
  else
    insert into public.notifications (user_id, title, message)
    values (p_user, 'Expert application not approved', trim(p_note));
  end if;
end $function$;

-- An expert needs approved credentials; moving one back to citizen revokes them.
create or replace function public.set_user_role(p_user uuid, p_role text)
 returns void language plpgsql security definer set search_path to '' as $function$
declare v_current text;
begin
  if not public.is_admin() then raise exception 'Only admins can change roles'; end if;
  if p_user = (select auth.uid()) then raise exception 'You cannot change your own role'; end if;
  if p_role not in ('citizen', 'expert') then raise exception 'Users can only be made a citizen or an expert'; end if;
  select role into v_current from public.profiles where id = p_user;
  if v_current is null then raise exception 'User not found'; end if;
  if v_current = 'admin' then raise exception 'An admin''s role cannot be changed in the app'; end if;
  if p_role = 'expert' and not exists (
       select 1 from public.expert_profiles where user_id = p_user and status = 'approved') then
    raise exception 'This user needs an approved expert application first';
  end if;
  update public.profiles set role = p_role where id = p_user;
  if p_role = 'citizen' then
    update public.expert_profiles set status = 'revoked', decided_by = (select auth.uid()), decided_at = now()
     where user_id = p_user and status = 'approved';
  end if;
end $function$;

-- 4. Only a verified expert confirms ------------------------------------------------------------------------

create or replace function public.review_sighting(p_sighting_id bigint, p_decision text, p_confirmed_plant_id bigint default null::bigint, p_feedback text default null::text, p_citation_id bigint default null::bigint)
returns void language plpgsql security definer set search_path to '' as $function$
declare s public.sightings; plant_name text;
begin
  if not public.is_verified_expert() then raise exception 'Only a credentialed expert can review sightings'; end if;
  select * into s from public.sightings where id = p_sighting_id for update;
  if not found then raise exception 'Sighting not found'; end if;
  if s.user_id = (select auth.uid()) then raise exception 'You cannot review your own sighting'; end if;
  if s.status <> 'pending' then raise exception 'Sighting is not pending'; end if;
  if p_decision not in ('confirmed','retake_requested','rejected') then raise exception 'Invalid decision'; end if;
  if p_decision in ('retake_requested','rejected') and coalesce(trim(p_feedback),'') = '' then
    raise exception 'A reason is required'; end if;
  if p_decision = 'confirmed' and coalesce(p_confirmed_plant_id, s.plant_id) is null then
    raise exception 'Choose the confirmed species'; end if;

  insert into public.expert_reviews (sighting_id, expert_id, decision, confirmed_plant_id, citation_id, feedback)
  values (p_sighting_id, (select auth.uid()), p_decision, coalesce(p_confirmed_plant_id, s.plant_id), p_citation_id, p_feedback);

  update public.sightings
     set status = p_decision,
         plant_id = case when p_decision = 'confirmed' then coalesce(p_confirmed_plant_id, s.plant_id) else plant_id end,
         updated_at = now()
   where id = p_sighting_id;

  select local_name into plant_name from public.verified_plants where id = coalesce(p_confirmed_plant_id, s.plant_id);

  if p_decision = 'confirmed' then
    perform public.add_points(s.user_id, 50, 'Sighting confirmed', 'SIGHTING_CONFIRMED');
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting confirmed', coalesce(plant_name,'Your sighting') || ' was confirmed. +50 points.' || coalesce(' Note: ' || p_feedback, ''));
  elsif p_decision = 'retake_requested' then
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Retake requested', p_feedback);
  else
    perform public.add_points(s.user_id, -10, 'Sighting rejected', 'SIGHTING_REJECTED');
    insert into public.notifications (user_id, title, message)
    values (s.user_id, 'Sighting not accepted', p_feedback || ' The 10 points for this sighting were taken back.');
  end if;
end $function$;

create or replace function public.review_name_variant(p_id bigint, p_status text)
 returns void language plpgsql security definer set search_path to '' as $function$
begin
  if not public.is_verified_expert() then raise exception 'Only a credentialed expert can review names'; end if;
  if p_status not in ('approved','rejected') then raise exception 'Invalid status'; end if;
  update public.name_variants set status = p_status
   where id = p_id and submitted_by <> (select auth.uid());
  if not found then raise exception 'Name not found or own submission'; end if;
end $function$;

create or replace function public.label_claim(p_id bigint, p_label text)
 returns void language plpgsql security definer set search_path to '' as $function$
begin
  if not public.is_verified_expert() then raise exception 'Only a credentialed expert can label claims'; end if;
  if p_label not in ('unverified','needs_research','rejected') then raise exception 'Invalid label'; end if;
  update public.community_claims set label = p_label where id = p_id and submitted_by <> (select auth.uid());
  if not found then raise exception 'Claim not found or own submission'; end if;
end $function$;

-- New-sighting alerts go to the people who can act on them: verified experts only.
create or replace function public.notify_experts_new_sighting()
 returns trigger language plpgsql security definer set search_path to '' as $function$
declare v_name text;
begin
  select coalesce(p.local_name, new.api_species, 'Unidentified plant') into v_name
  from (select 1) x left join public.verified_plants p on p.id = new.plant_id;
  insert into public.notifications (user_id, title, message)
  select pr.id, 'New sighting waiting for review',
         coalesce(v_name, 'Unidentified plant') || ' from ' || coalesce(nullif(trim(new.location_name), ''), 'an unknown place')
  from public.profiles pr join public.expert_profiles e on e.user_id = pr.id and e.status = 'approved'
  where pr.role = 'expert' and pr.id <> new.user_id;
  return new;
end $function$;

-- 5. Library sign-off ---------------------------------------------------------------------------------------

alter table public.verified_plants
  add column reviewed_by uuid references public.profiles(id) on delete set null,
  add column reviewed_at timestamptz,
  add column review_note text,
  add constraint verified_plants_review_note_len check (review_note is null or char_length(review_note) <= 500);
create index verified_plants_reviewed_by_idx on public.verified_plants (reviewed_by);

create or replace function public.sign_off_plant(p_plant_id bigint, p_note text)
 returns void language plpgsql security definer set search_path to '' as $function$
begin
  if not public.is_verified_expert() then raise exception 'Only a credentialed expert can sign off a library entry'; end if;
  -- Tells the trigger below that this change to the review columns is a real sign-off (this transaction only).
  perform set_config('nunulo.sign_off', 'on', true);
  update public.verified_plants
     set reviewed_by = (select auth.uid()), reviewed_at = now(), review_note = nullif(trim(p_note), '')
   where id = p_plant_id;
  if not found then raise exception 'Plant not found'; end if;
  perform set_config('nunulo.sign_off', 'off', true);
end $function$;

-- Any edit to an entry's content clears its sign-off, and the review columns cannot be written by a plain UPDATE.
create or replace function public.guard_plant_review()
 returns trigger language plpgsql security definer set search_path to '' as $function$
declare
  skip text[] := array['reviewed_by', 'reviewed_at', 'review_note', 'updated_at'];
begin
  if (to_jsonb(new) - skip) is distinct from (to_jsonb(old) - skip) then
    new.reviewed_by := null; new.reviewed_at := null; new.review_note := null;
  elsif coalesce(current_setting('nunulo.sign_off', true), 'off') <> 'on' then
    new.reviewed_by := old.reviewed_by; new.reviewed_at := old.reviewed_at; new.review_note := old.review_note;
  end if;
  return new;
end $function$;
create trigger verified_plants_guard_review before update on public.verified_plants
  for each row execute function public.guard_plant_review();

-- Who reviewed each entry, for the offline library copy. Names come out only through expert_byline.
create or replace function public.public_plant_reviews()
 returns table(plant_id bigint, reviewed_by_label text, reviewed_at timestamptz, is_demo boolean)
 language sql stable security definer set search_path to '' as $function$
  select p.id, public.expert_byline(p.reviewed_by), p.reviewed_at, coalesce(e.is_demo, false)
  from public.verified_plants p join public.expert_profiles e on e.user_id = p.reviewed_by
  where p.reviewed_by is not null
$function$;

-- 6. Grants (functions are closed by default in this project) ----------------------------------------------

revoke execute on function
  public.is_verified_expert(), public.expert_byline(uuid),
  public.submit_expert_application(text, text, text, text, text, text),
  public.admin_enter_expert(uuid, text, text, text, text, text, text, boolean),
  public.decide_expert_application(uuid, boolean, text),
  public.sign_off_plant(bigint, text), public.guard_plant_review(), public.public_plant_reviews()
  from public, anon, authenticated;
grant execute on function
  public.is_verified_expert(),
  public.submit_expert_application(text, text, text, text, text, text),
  public.admin_enter_expert(uuid, text, text, text, text, text, text, boolean),
  public.decide_expert_application(uuid, boolean, text),
  public.sign_off_plant(bigint, text)
  to authenticated;
grant execute on function public.public_plant_reviews() to anon, authenticated;

-- 7. Existing data -----------------------------------------------------------------------------------------
-- The one existing `expert` account is a test account with no credentials. It becomes the labelled demo
-- placeholder, so the review flow can still be shown; it is displayed as "Demo expert (placeholder account)".
insert into public.expert_profiles (user_id, full_name, qualification, affiliation, status, is_demo, decided_at, verification_note)
select id, 'Demo expert', 'None (placeholder)', 'None (placeholder)', 'approved', true, now(),
       'Demo account for presentations; not a real expert.'
from public.profiles where role = 'expert'
on conflict (user_id) do nothing;

-- ---- migrations/iteration6_map.sql ----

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

-- ---- migrations/iteration6_review_byline.sql ----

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

-- ---- migrations/iteration6_analytics_gate.sql ----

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
