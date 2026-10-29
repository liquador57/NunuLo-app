-- Role rules (29 Oct 2026).
-- Admins change other users between citizen and expert only. Nobody changes their own role, and an
-- admin's role cannot be changed from the app. Experts curate the library (add and edit plants,
-- sources, citation links and look-alikes); deleting a whole plant or source stays admin-only.

create or replace function public.set_user_role(p_user uuid, p_role text) returns void
language plpgsql security definer set search_path to '' as $$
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
end $$;

-- Plants and sources: experts and admins add and edit; only admins delete.
drop policy if exists plants_admin on public.verified_plants;
create policy plants_insert on public.verified_plants for insert to authenticated with check ((select public.is_expert_or_admin()));
create policy plants_update on public.verified_plants for update to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
create policy plants_delete on public.verified_plants for delete to authenticated using ((select public.is_admin()));

drop policy if exists citations_admin on public.source_citations;
create policy citations_insert on public.source_citations for insert to authenticated with check ((select public.is_expert_or_admin()));
create policy citations_update on public.source_citations for update to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
create policy citations_delete on public.source_citations for delete to authenticated using ((select public.is_admin()));

-- Citation links and look-alikes are part of editing a plant, so experts manage them fully.
drop policy if exists plant_citations_admin on public.plant_citations;
create policy plant_citations_curate on public.plant_citations for all to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));

drop policy if exists look_alikes_admin on public.look_alikes;
create policy look_alikes_curate on public.look_alikes for all to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
