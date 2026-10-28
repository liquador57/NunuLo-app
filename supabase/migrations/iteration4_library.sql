-- Iteration 4: library filters (ailment groups) and public local names without the source person unless consented.

alter table public.verified_plants add column if not exists ailment_tags text;

-- Groups chosen from each plant's cited "used for" text.
update public.verified_plants set ailment_tags = 'Blood pressure' where id in (2, 3, 15, 21, 22, 23, 24);
update public.verified_plants set ailment_tags = 'Women''s health, Respiratory' where id = 5;   -- after childbirth; flu
update public.verified_plants set ailment_tags = 'Women''s health' where id in (7, 25);
update public.verified_plants set ailment_tags = 'Skin & wounds' where id in (8, 9, 19, 27);
update public.verified_plants set ailment_tags = 'Digestive, Women''s health' where id = 10;   -- wind; after childbirth
update public.verified_plants set ailment_tags = 'Digestive' where id in (11, 17, 20, 26);
update public.verified_plants set ailment_tags = 'Digestive, Pain & fever' where id = 12;
update public.verified_plants set ailment_tags = 'Pain & fever' where id in (14, 18, 30);
update public.verified_plants set ailment_tags = 'Respiratory' where id = 16;                 -- asthma

-- Approved local names for everyone; the person who shared a name is shown only with their consent.
create or replace function public.public_name_variants()
returns table (plant_id bigint, local_name text, district text, source_person text)
language sql stable security definer set search_path to '' as $$
  select v.plant_id, v.local_name, v.district, case when v.consent_given then v.source_person end
  from public.name_variants v
  where v.status = 'approved'
  order by v.plant_id, v.local_name
$$;
grant execute on function public.public_name_variants() to anon, authenticated;

-- Approved rows are no longer readable directly (that exposed source_person without consent).
drop policy if exists names_select on public.name_variants;
create policy names_select on public.name_variants for select to authenticated
  using (submitted_by = (select auth.uid()) or public.is_expert_or_admin());
