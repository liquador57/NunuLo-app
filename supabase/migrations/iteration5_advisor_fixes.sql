-- Security advisor fixes (30 Oct 2026).

-- Role helpers are only used inside RLS policies for signed-in users and inside other
-- SECURITY DEFINER functions, so guests do not need to call them.
revoke execute on function public.is_admin() from public, anon;
revoke execute on function public.is_expert_or_admin() from public, anon;
grant execute on function public.is_admin() to authenticated;
grant execute on function public.is_expert_or_admin() to authenticated;

-- Trigger functions run when their trigger fires, which needs no EXECUTE grant,
-- so nobody should be able to call them through /rest/v1/rpc.
revoke execute on function public.notify_experts_new_sighting() from public, anon, authenticated;
revoke execute on function public.push_new_notification() from public, anon, authenticated;

-- device_tokens was created after the blanket truncate revoke in iteration3_security_hardening.
revoke truncate on public.device_tokens from anon, authenticated;

-- public_name_variants() and public_sightings() stay callable by guests on purpose:
-- they return only consented contributors and confirmed sightings with rounded locations.
