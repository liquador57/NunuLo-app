-- Iteration 8: performance fixes from the Supabase performance advisor.
-- NOT YET APPLIED to any database. Run it in the SQL editor (as postgres) when ready,
-- then update schema.sql to match.
--
-- What it changes:
--   1. saved_items: drops the second, identical unique constraint on (user_id, plant_id).
--      The other one stays, so a user still cannot save the same plant twice.
--   2. device_tokens: adds an index on user_id (send-push looks tokens up by user, and
--      deleting a profile cascades through this column).
--   3. gamification_badges, look_alikes, plant_citations: the admin/curator policy was
--      FOR ALL, so SELECT was checked by two policies. It is split into INSERT, UPDATE and
--      DELETE policies with the same check; SELECT is left to the existing *_read policy.
--
-- It changes no access rule: every role can read and write exactly the same rows as before.

begin;

-- 1. Duplicate unique constraint on saved_items.
-- The app upserts with onConflict = "user_id,plant_id" (a column list, not a constraint
-- name), which works with either constraint. Keep the original (Postgres default name) and
-- drop the copy added in iteration4_workspace.sql. Stop if the one we keep is missing.
do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.saved_items'::regclass
      and conname = 'saved_items_user_id_plant_id_key'
  ) then
    raise exception 'saved_items_user_id_plant_id_key is missing; not dropping the other unique constraint';
  end if;
end $$;

alter table public.saved_items drop constraint if exists saved_items_user_plant_key;

-- 2. Index for the device_tokens foreign key.
create index if not exists device_tokens_user_id_idx on public.device_tokens (user_id);

-- 3. One SELECT policy per table for authenticated users.
-- A FOR ALL policy applies its USING to select/update/delete and its WITH CHECK to
-- insert/update; the three policies below copy that exactly, minus SELECT. SELECT was
-- already open to anon and authenticated through the *_read policy (using true).

-- gamification_badges: admins write.
drop policy if exists badges_admin on public.gamification_badges;
drop policy if exists badges_admin_insert on public.gamification_badges;
drop policy if exists badges_admin_update on public.gamification_badges;
drop policy if exists badges_admin_delete on public.gamification_badges;
create policy badges_admin_insert on public.gamification_badges for insert to authenticated
  with check (public.is_admin());
create policy badges_admin_update on public.gamification_badges for update to authenticated
  using (public.is_admin()) with check (public.is_admin());
create policy badges_admin_delete on public.gamification_badges for delete to authenticated
  using (public.is_admin());

-- look_alikes: experts and admins write.
drop policy if exists look_alikes_curate on public.look_alikes;
drop policy if exists look_alikes_curate_insert on public.look_alikes;
drop policy if exists look_alikes_curate_update on public.look_alikes;
drop policy if exists look_alikes_curate_delete on public.look_alikes;
create policy look_alikes_curate_insert on public.look_alikes for insert to authenticated
  with check ((select public.is_expert_or_admin()));
create policy look_alikes_curate_update on public.look_alikes for update to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
create policy look_alikes_curate_delete on public.look_alikes for delete to authenticated
  using ((select public.is_expert_or_admin()));

-- plant_citations: experts and admins write.
drop policy if exists plant_citations_curate on public.plant_citations;
drop policy if exists plant_citations_curate_insert on public.plant_citations;
drop policy if exists plant_citations_curate_update on public.plant_citations;
drop policy if exists plant_citations_curate_delete on public.plant_citations;
create policy plant_citations_curate_insert on public.plant_citations for insert to authenticated
  with check ((select public.is_expert_or_admin()));
create policy plant_citations_curate_update on public.plant_citations for update to authenticated
  using ((select public.is_expert_or_admin())) with check ((select public.is_expert_or_admin()));
create policy plant_citations_curate_delete on public.plant_citations for delete to authenticated
  using ((select public.is_expert_or_admin()));

commit;
