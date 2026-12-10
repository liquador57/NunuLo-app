-- 2.1.0: where the plant sits in its photo (0 = top, 1 = bottom), so square crops in the app keep it in view.
-- STATUS: written 1 Dec 2026, NOT YET APPLIED to the live project (the apply was blocked by a permission check).
-- Apply it from the Supabase SQL editor (or ask Claude to apply it), then copy the column and the new
-- guard_plant_review into supabase/schema.sql. Until then the app shows every library photo centre-cropped.

alter table public.verified_plants
  add column if not exists image_focus_y real check (image_focus_y between 0 and 1);

-- Photo focus is presentation, not content: changing it must not clear an expert sign-off.
create or replace function public.guard_plant_review()
 returns trigger language plpgsql security definer set search_path to '' as $function$
declare
  skip text[] := array['reviewed_by', 'reviewed_at', 'review_note', 'updated_at', 'image_focus_y'];
begin
  if (to_jsonb(new) - skip) is distinct from (to_jsonb(old) - skip) then
    new.reviewed_by := null; new.reviewed_at := null; new.review_note := null;
  elsif coalesce(current_setting('nunulo.sign_off', true), 'off') <> 'on' then
    new.reviewed_by := old.reviewed_by; new.reviewed_at := old.reviewed_at; new.review_note := old.review_note;
  end if;
  return new;
end $function$;

-- Portrait photos only; landscape photos are cropped at the sides, so they stay centred (null).
update public.verified_plants set image_focus_y = v.y
from (values
  ('Orthosiphon aristatus', 0.88), ('Morinda citrifolia', 0.22), ('Curcuma longa', 0.30),
  ('Blumea balsamifera', 0.40), ('Urena lobata', 0.65), ('Cocos nucifera', 0.45),
  ('Bischofia javanica', 0.35), ('Dianella ensifolia', 0.55)
) as v(name, y)
where verified_plants.scientific_name = v.name;
