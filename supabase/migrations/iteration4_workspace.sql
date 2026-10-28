-- Iteration 4: Personal Workspace sync. One bookmark per user and plant; updated_at decides which edit wins.
alter table public.saved_items add column if not exists updated_at timestamptz not null default now();
alter table public.saved_items add constraint saved_items_user_plant_key unique (user_id, plant_id);
alter table public.saved_items add constraint saved_items_note_length check (note_text is null or length(note_text) <= 1000);
alter table public.search_history add constraint search_history_query_length check (length(query) between 1 and 100);
