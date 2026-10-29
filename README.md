# NunuLo (Android)

A cited, offline field guide to Sabah's medicinal plants, with community sightings checked by experts.
Final Year Project, Universiti Malaysia Sabah.

## Stack
- Kotlin, Jetpack Compose, MVVM (Android Studio, AGP 9.1, Gradle 9.3)
- Room (SQLite): offline copy of the verified library
- Supabase: Auth, Postgres database (with row-level security), photo storage
- Supabase Edge Functions: `identify` (calls Plant.id v3 with a server-side key, 20/day per user), `delete-account`,
  `plant-id-usage` (admin credit balance) and `send-push` (push notifications)
- Firebase Cloud Messaging: push notifications only (Supabase stays the backend)
- osmdroid (OpenStreetMap): sightings map, no API key needed
- Google Play Services Location: GPS for sightings

## Setup
1. Open this folder in Android Studio.
2. `local.properties` (not in Git) holds:
   - `SUPABASE_URL`, `SUPABASE_KEY` (the publishable client key)
3. The Plant.id key is **not** in the app. Add it as a secret on the Supabase project
   (Dashboard → Edge Functions → Secrets → `PLANT_ID_API_KEY`). Until then the `identify` function answers in
   **demo mode** with a fixed example result.
4. Sign-up confirmation and password reset: in Supabase → Authentication → URL Configuration, set **Site URL** to
   `nunulo://auth` and add `nunulo://auth` and `nunulo://auth/reset` to the Redirect URLs (otherwise email links open `localhost:3000`).
   Reset emails to real users also need custom SMTP (the built-in sender only mails project team members).
5. Run on a phone or an emulator with at least 4 GB RAM.
6. Push notifications (optional; the app builds and runs without them):
   create a Firebase project, add an Android app with package `my.ums.nunulo`, put its `google-services.json` in
   `app/` (kept out of Git), then in Firebase → Project settings → Service accounts generate a private key and paste
   the whole JSON into Supabase → Edge Functions → Secrets as `FCM_SERVICE_ACCOUNT`.
7. Release build: `./gradlew assembleRelease` signs with `keystore/nunulo-release.jks` using `keystore.properties`
   (both kept out of Git). Back them up somewhere safe: without them the app can't be updated.

Plant photos are hot-linked from Wikimedia Commons; each plant stores its author, licence and source page in
`image_credit`, shown under the photo. `synonyms` lists other scientific names so Plant.id results still match.

## Project layout
```
app/src/main/java/my/ums/nunulo/
  AppContainer.kt          shared objects (Supabase, Room, repositories)
  data/remote/             Supabase client and DTOs, grouped by feature (Library, Sighting, Account, Admin)
  data/local/              Room entities, DAOs, database (offline library, sighting queue, workspace)
  data/repository/         one repository per area + pure-Kotlin rule files (unit-tested)
  ui/                      Compose screens + ViewModels, one folder per feature
  work/, push/             background upload (WorkManager), push notifications (FCM)
supabase/functions/        Edge Function source (deployed copies)
supabase/migrations/       SQL applied in Iterations 3-5 (change history)
supabase/schema.sql        full database snapshot; run it alone to rebuild the backend
```
How the code fits together, design trade-offs and "what if" answers: `docs/CODE-GUIDE.md`.
The backend (tables, security rules, server functions): `docs/backend-guide.md`.

## Backend (Supabase project "NunuLo", region ap-southeast-1)
- Library tables: `verified_plants`, `source_citations`, `plant_citations`, `look_alikes` (public read, admin write)
- Community: `sightings`, `name_variants`, `community_claims`, `expert_reviews`
- Gamification: `profiles.reputation_points`, `reputation_logs`, `gamification_badges`, `user_badges`
- Workspace: `saved_items` (bookmarks + field notes), `search_history`, `notifications`, `device_tokens` (push)
- Server functions: `review_sighting`, `resubmit_sighting`, `review_name_variant`, `label_claim`, `set_user_role`,
  `public_sightings` (blurred map data; sensitive species left out), `export_confirmed_sightings` (admin), `leaderboard`,
  `my_progress`, `use_identify_quota`, `delete_plant`, `delete_citation`, `withdraw_sighting`, `public_name_variants`
  (approved local names; the person who shared one only with consent), `admin_analytics`, `register_device_token`
- Storage buckets: `sighting-photos` (private, per-user folders), `plant-images` (public)
- Points rules live in the database: +10 when a sighting is submitted (max 10 per day), +50 when an expert confirms it.

The library has 24 cited plants (none marked sample). Each has `ailment_tags` for the library's "Used for" filter.

## Iterations
1. **Done:** consent, sign-in with roles from the database, offline library + search, plant profile with warnings, look-alikes and citations, camera/gallery + GPS, Plant.id, library matching and "not documented" result.
2. **Done:** log a sighting (saved on the phone, uploaded by WorkManager when online), local name variants and labelled claims with consent, My sightings with expert feedback and retake, notifications, expert review queue (sightings / local names / claims), admin library editing (plants + look-alikes) and role assignment.
3. **Done:** server-side identify, sightings map, badges and leaderboard, CSV/JSON export, plant photos, release build.
4. **Done (v1.1.0):** full CRUD (delete plants/sources, edit and delete look-alikes, citation pages, withdraw sightings,
   edit display name, delete notifications), Personal Workspace (bookmarks with field notes, search history, offline
   with sync), library filters (type, part used, ailment) and approved local names, admin analytics (review turnaround,
   AI-vs-expert agreement), expert alerts and FCM push, unread badges.
5. **Done (v1.2.0):** readability release: same behaviour, simpler and commented code, code guide and backend guide.

## Tests
- Unit tests: `./gradlew.bat :app:testDebugUnitTest` (name matching, filters, bookmark sync rules, validation, analytics).
- Security tests: run `supabase/tests/pentest.sql` in the Supabase SQL editor.
- Functional test cases and results: `docs/test-cases.md`.

## Testing the roles
New accounts are always citizens. To test the expert and admin screens, an existing admin changes the role
in **Me → Admin → User roles** (citizen ↔ expert only; nobody changes their own role). Admins can only be made in the
Supabase SQL editor:
`update profiles set role = 'admin' where id = (select id from auth.users where email = 'you@example.com');`
