-- Must-fix items from the verification run (29 Oct 2026).

-- Leaderboard ranks by points (student's decision); confirmed sightings break ties.
create or replace function public.leaderboard(p_limit integer default 20)
returns table (user_id uuid, display_name text, confirmed_sightings bigint, reputation_points integer)
language sql stable security definer set search_path to '' as $$
  select case when pr.id = (select auth.uid()) then pr.id end, pr.display_name,
         count(s.id) filter (where s.status = 'confirmed'), pr.reputation_points
  from public.profiles pr left join public.sightings s on s.user_id = pr.id
  where pr.role = 'citizen'
  group by pr.id
  order by 4 desc, 3 desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50)
$$;

-- The app always keeps at least one admin.
create or replace function public.set_user_role(p_user uuid, p_role text) returns void
language plpgsql security definer set search_path to '' as $$
begin
  if not public.is_admin() then raise exception 'Only admins can change roles'; end if;
  if p_role not in ('citizen', 'expert', 'admin') then raise exception 'Invalid role'; end if;
  if p_role <> 'admin'
     and exists (select 1 from public.profiles where id = p_user and role = 'admin')
     and (select count(*) from public.profiles where role = 'admin') <= 1 then
    raise exception 'The app needs at least one admin. Make someone else an admin first.';
  end if;
  update public.profiles set role = p_role where id = p_user;
end $$;

-- Experts and admins can delete a submitted local name or claim (spam, duplicates, withdrawn consent).
create or replace function public.delete_community_item(p_kind text, p_id bigint) returns void
language plpgsql security definer set search_path to '' as $$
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
end $$;

revoke execute on function public.delete_community_item(text, bigint) from public, anon;
grant execute on function public.delete_community_item(text, bigint) to authenticated;
