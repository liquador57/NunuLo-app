-- Iteration 4: CRUD completion (delete plant / citation, withdraw sighting, delete notifications).

alter table public.reputation_logs drop constraint reputation_logs_action_type_check;
alter table public.reputation_logs add constraint reputation_logs_action_type_check
  check (action_type in ('SIGHTING_SUBMITTED', 'SIGHTING_CONFIRMED', 'SIGHTING_REJECTED', 'SIGHTING_WITHDRAWN'));

create or replace function public.delete_plant(p_id bigint) returns void
language plpgsql security definer set search_path to '' as $$
begin
  if not public.is_admin() then raise exception 'Only admins can delete plants'; end if;
  if exists (select 1 from public.sightings where plant_id = p_id)
     or exists (select 1 from public.community_claims where plant_id = p_id)
     or exists (select 1 from public.expert_reviews where confirmed_plant_id = p_id) then
    raise exception 'This plant has sightings, claims or reviews; mark it as a sample or sensitive instead';
  end if;
  delete from public.verified_plants where id = p_id;
  if not found then raise exception 'Plant not found'; end if;
end $$;

create or replace function public.delete_citation(p_id bigint) returns void
language plpgsql security definer set search_path to '' as $$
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
end $$;

-- Returns the photo path so the app can remove the file from storage.
create or replace function public.withdraw_sighting(p_id bigint) returns text
language plpgsql security definer set search_path to '' as $$
declare v_path text; v_uid uuid := (select auth.uid());
begin
  select image_path into v_path from public.sightings
   where id = p_id and user_id = v_uid and status = 'pending'
   for update;
  if not found then raise exception 'Only your own pending sightings can be withdrawn'; end if;
  delete from public.name_variants where sighting_id = p_id;
  delete from public.community_claims where sighting_id = p_id;
  -- Every sighting earned +10 when it was submitted.
  perform public.add_points(v_uid, -10, 'Sighting withdrawn', 'SIGHTING_WITHDRAWN');
  delete from public.sightings where id = p_id;
  return v_path;
end $$;

revoke execute on function public.delete_plant(bigint), public.delete_citation(bigint),
  public.withdraw_sighting(bigint) from public, anon;
grant execute on function public.delete_plant(bigint), public.delete_citation(bigint),
  public.withdraw_sighting(bigint) to authenticated;

create policy notif_delete on public.notifications for delete to authenticated
  using (user_id = (select auth.uid()));
