-- Review fix: notifications that existed before push was added count as already pushed, so the public
-- send-push endpoint cannot be used to push old review decisions to people's phones.
update public.notifications set pushed_at = coalesce(pushed_at, created_at) where pushed_at is null;
