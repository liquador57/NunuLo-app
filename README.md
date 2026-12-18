# NunuLo (Android)

A cited, offline field guide to Sabah's medicinal plants, with community sightings checked by credentialed
experts and a map of where each herb really grows (published herbarium records and expert-confirmed wild sightings).
Final Year Project, Universiti Malaysia Sabah.

**Current version: 2.1.0** ([download the APK](https://github.com/liquador57/NunuLo-app/releases/latest)).

## Stack
- Kotlin, Jetpack Compose, MVVM (Android Studio, AGP 9.1, Gradle 9.3)
- Room (SQLite): offline copy of the verified library
- Supabase: Auth, Postgres database (with row-level security), photo storage
- Supabase Edge Functions: `identify` (calls Plant.id v3 with a server-side key, 20/day per user, and refuses photos
  that are not plants), `import-gbif` (admin: herbarium records from GBIF), `delete-account`, `plant-id-usage`
  (admin credit balance) and `send-push` (push notifications)
- Firebase Cloud Messaging: push notifications only (Supabase stays the backend)
- osmdroid (OpenStreetMap): the map, no API key needed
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
Since 2.1.0, `image_focus_y` (0 top – 1 bottom) says where the plant sits in its photo, so square crops keep it in
view; apply `supabase/migrations/iteration7_image_focus.sql` once for it to take effect.

The app bundles two fonts under the SIL Open Font Licence 1.1: Fraunces (titles) and Inter (everything else),
from github.com/google/fonts. Their licence texts are in `app/src/main/assets/licenses/`.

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
supabase/migrations/       SQL applied since Iteration 3 (change history)
supabase/schema.sql        full database snapshot; run it alone to rebuild the backend
```
How the code fits together, design trade-offs and "what if" answers: `docs/CODE-GUIDE.md`.
The backend (tables, security rules, server functions): `docs/backend-guide.md`.
What version 2.0.0 changed and its honest limits: the first section of `docs/features.md`.
The interface and Nielsen's heuristics: `docs/ux-heuristics.md`.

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
- Version 2.0.0: `expert_profiles` (credentials and approval), `reference_localities` (published records), and the
  functions `submit_expert_application`, `decide_expert_application`, `admin_enter_expert`, `sign_off_plant`,
  `sighting_review_context`, `public_reference_localities`, `public_plant_reviews`, `my_sighting_reviews`
- Points rules live in the database: +10 when a sighting is submitted (max 30 sightings per day), +50 when an expert confirms it
  as growing wild, 0 when it is confirmed as cultivated, −10 when it is rejected.

The library has 24 cited plants (none marked sample). No entry has been signed off by a real expert yet; each
reads "Cited · awaiting expert review" until one does. Each has `ailment_tags` for the library's "Used for" filter.

## Iterations
1. **Done:** consent, sign-in with roles from the database, offline library + search, plant profile with warnings, look-alikes and citations, camera/gallery + GPS, Plant.id, library matching and "not documented" result.
2. **Done:** log a sighting (saved on the phone, uploaded by WorkManager when online), local name variants and labelled claims with consent, My sightings with expert feedback and retake, notifications, expert review queue (sightings / local names / claims), admin library editing (plants + look-alikes) and role assignment.
3. **Done:** server-side identify, sightings map, badges and leaderboard, CSV/JSON export, plant photos, release build.
4. **Done (v1.1.0):** full CRUD (delete plants/sources, edit and delete look-alikes, citation pages, withdraw sightings,
   edit display name, delete notifications), Personal Workspace (bookmarks with field notes, search history, offline
   with sync), library filters (type, part used, ailment) and approved local names, admin analytics (review turnaround,
   AI-vs-expert agreement), expert alerts and FCM push, unread badges.
5. **Done (v1.2.0):** readability release: same behaviour, simpler and commented code, code guide and backend guide.
6. **Done (v2.0.0):** the examiners' four points: a non-plant photo returns no species; only a credentialed expert
   reviews (admins cannot); the map shows published herbarium records and expert-confirmed wild sightings; every
   screen rebuilt on Nielsen's heuristics.
7. **Done (v2.1.0):** UI revamp: "rainforest" look (warm paper page, green header with a leaf fringe, Fraunces and
   Inter fonts, leaf-tip shapes that never frame a plant photo), a plant-name setting (English by default;
   traditional, scientific or Malay), crops centred on the plant, and short, calm interaction animations.

## Tests
- Unit tests: `./gradlew.bat :app:testDebugUnitTest` (198 tests: matching, filters, sync, validation, the gate, capture,
  log steps, review flags, roles and tabs).
- Server unit tests: `node --test supabase/functions/identify/gate.test.ts supabase/functions/import-gbif/gbif.test.ts`.
- Security tests: run `supabase/tests/pentest.sql`, `pentest_v2_expert.sql` and `pentest_v2_map.sql` in the Supabase SQL editor.
- Functional test cases and results: `docs/test-cases.md`.

## Testing the roles
New accounts are always citizens. To make an expert, the user applies in **Me → Apply to review as an expert** (or an
admin uses **Admin → Experts → Add an expert**), and an admin approves the application with a note on how the
credentials were checked. For a presentation without a real expert, tick "Demo placeholder account": that account
is shown everywhere as "Demo expert (placeholder account)". Nobody changes their own role. Admins can only be made in the
Supabase SQL editor:
`update profiles set role = 'admin' where id = (select id from auth.users where email = 'you@example.com');`
