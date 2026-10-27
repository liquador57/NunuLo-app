-- Iteration 3 backend hardening (applied to the NunuLo Supabase project).

-- 1. Sensitive species never appear on the public map, not even blurred.
create or replace function public.public_sightings(p_plant_id bigint default null)
returns table(sighting_id bigint, plant_id bigint, local_name text, latitude numeric, longitude numeric,
              is_blurred boolean, location_name text, confirmed_at timestamptz)
language sql stable security definer set search_path = ''
as $$
  select s.id, s.plant_id, p.local_name,
         case when s.blur_location then round(s.latitude, 1) else s.latitude end,
         case when s.blur_location then round(s.longitude, 1) else s.longitude end,
         s.blur_location, s.location_name, s.updated_at
  from public.sightings s join public.verified_plants p on p.id = s.plant_id
  where s.status = 'confirmed' and not p.is_sensitive
    and (p_plant_id is null or s.plant_id = p_plant_id)
$$;

-- 2. Daily quota for Plant.id calls (used by the "identify" Edge Function).
create table public.identify_requests (
  id bigint generated always as identity primary key,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now()
);
create index identify_requests_user_day on public.identify_requests (user_id, created_at);
alter table public.identify_requests enable row level security;
-- No policies: only the security definer function below touches this table.

create or replace function public.use_identify_quota(p_limit integer default 20)
returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid uuid := (select auth.uid());
  v_used integer;
begin
  if v_uid is null then raise exception 'Sign in to identify plants'; end if;
  select count(*) into v_used from public.identify_requests
   where user_id = v_uid and created_at > now() - interval '1 day';
  if v_used >= p_limit then
    raise exception 'Daily identification limit reached (%). Try again tomorrow.', p_limit;
  end if;
  insert into public.identify_requests (user_id) values (v_uid);
  return p_limit - v_used - 1;
end $$;
revoke execute on function public.use_identify_quota(integer) from public, anon;
grant execute on function public.use_identify_quota(integer) to authenticated;

-- 3. Retake: return the old photo path so the app can delete it.
drop function public.resubmit_sighting(bigint, text);
create function public.resubmit_sighting(p_sighting_id bigint, p_image_path text)
returns text
language plpgsql security definer set search_path = ''
as $$
declare v_old text;
begin
  select image_path into v_old from public.sightings
   where id = p_sighting_id and user_id = (select auth.uid()) and status = 'retake_requested'
   for update;
  if not found then raise exception 'Nothing to resubmit'; end if;
  update public.sightings set image_path = p_image_path, status = 'pending', updated_at = now()
   where id = p_sighting_id;
  return v_old;
end $$;
revoke execute on function public.resubmit_sighting(bigint, text) from public, anon;
grant execute on function public.resubmit_sighting(bigint, text) to authenticated;

-- Owners may delete photos in their own folder (replaced retake photos).
create policy sighting_photos_delete_own on storage.objects for delete to authenticated
  using (bucket_id = 'sighting-photos' and (storage.foldername(name))[1] = (select auth.uid())::text);

-- 4. Points and sighting counts for the "Badges and leaderboard" screen.
create or replace function public.my_progress()
returns table(reputation_points integer, confirmed_sightings bigint, total_sightings bigint)
language sql stable security definer set search_path = ''
as $$
  select pr.reputation_points,
         (select count(*) from public.sightings s where s.user_id = pr.id and s.status = 'confirmed'),
         (select count(*) from public.sightings s where s.user_id = pr.id)
  from public.profiles pr where pr.id = (select auth.uid())
$$;
revoke execute on function public.my_progress() from public, anon;
grant execute on function public.my_progress() to authenticated;
