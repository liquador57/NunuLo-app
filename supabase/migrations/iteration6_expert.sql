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
