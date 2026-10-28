-- Iteration 4: push notifications (FCM). Every notification row is pushed once by the send-push Edge Function.

create extension if not exists pg_net;

create table if not exists public.device_tokens (
  token text primary key,
  user_id uuid not null references public.profiles (id) on delete cascade,
  updated_at timestamptz not null default now()
);
alter table public.device_tokens enable row level security;
create policy tokens_select_own on public.device_tokens for select to authenticated using (user_id = (select auth.uid()));
create policy tokens_delete_own on public.device_tokens for delete to authenticated using (user_id = (select auth.uid()));
-- No insert/update policy: tokens are written only by register_device_token.

-- A phone's token belongs to whoever signed in on it last (shared phones).
create or replace function public.register_device_token(p_token text) returns void
language plpgsql security definer set search_path to '' as $$
begin
  if (select auth.uid()) is null then raise exception 'Not signed in'; end if;
  if p_token is null or length(p_token) not between 20 and 4096 then raise exception 'Invalid token'; end if;
  insert into public.device_tokens (token, user_id) values (p_token, (select auth.uid()))
  on conflict (token) do update set user_id = excluded.user_id, updated_at = now();
end $$;

create or replace function public.unregister_device_token(p_token text) returns void
language sql security definer set search_path to '' as $$
  delete from public.device_tokens where token = p_token and user_id = (select auth.uid());
$$;

revoke execute on function public.register_device_token(text), public.unregister_device_token(text) from public, anon;
grant execute on function public.register_device_token(text), public.unregister_device_token(text) to authenticated;

alter table public.notifications add column if not exists pushed_at timestamptz;

-- Tell experts and admins that a new sighting is waiting.
create or replace function public.notify_experts_new_sighting() returns trigger
language plpgsql security definer set search_path to '' as $$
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
end $$;

drop trigger if exists notify_experts_new_sighting on public.sightings;
create trigger notify_experts_new_sighting after insert on public.sightings
  for each row execute function public.notify_experts_new_sighting();

-- Hand each new notification to send-push. The function only sends rows that exist and were not pushed yet,
-- so calling it directly cannot be used to send anything new.
create or replace function public.push_new_notification() returns trigger
language plpgsql security definer set search_path to '' as $$
begin
  perform net.http_post(
    url := 'https://zxqdmlgxrdqzgdhcjcsx.supabase.co/functions/v1/send-push',
    body := jsonb_build_object('notification_id', new.id),
    headers := '{"Content-Type": "application/json"}'::jsonb
  );
  return new;
end $$;

drop trigger if exists push_new_notification on public.notifications;
create trigger push_new_notification after insert on public.notifications
  for each row execute function public.push_new_notification();
