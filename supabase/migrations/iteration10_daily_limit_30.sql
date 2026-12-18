-- Iteration 10: raise the daily sighting limit from 10 to 30 per user (rolling 24 hours).
-- Ten was too low for a real field walk, where one person can pass many plants in an hour.
-- Everything else in the trigger is unchanged.
create or replace function public.before_sighting_insert()
 returns trigger
 language plpgsql
 security definer
 set search_path to ''
as $function$
declare v_prob numeric;
begin
  if (select count(*) from public.sightings
      where user_id = new.user_id and created_at > now() - interval '1 day') >= 30 then
    raise exception 'Daily sighting limit reached (30 per day)';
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
