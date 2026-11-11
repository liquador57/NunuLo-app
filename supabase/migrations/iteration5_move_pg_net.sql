-- Security advisor: pg_net was installed in the public schema. It cannot be moved with ALTER EXTENSION, so it is
-- reinstalled in the extensions schema. Its functions stay in the net schema, so push_new_notification() is unchanged.
drop extension pg_net;
create schema if not exists extensions;
create extension pg_net schema extensions;
