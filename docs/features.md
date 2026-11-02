# NunuLo: feature catalogue

*Written from the source code and the live Supabase project (`zxqdmlgxrdqzgdhcjcsx`) on 27 October 2026,
app version 1.1.0 (minSdk 26, targetSdk 36). It describes what the code does now, not what is planned.*

## Overview

NunuLo is an Android app (Kotlin and Jetpack Compose) for Sabah's traditional medicinal plants. It has two
halves. The first is a **cited field guide**: a library of plants, each linked to published sources, that is
copied onto the phone and works without internet. The second is **community science**: signed-in users
photograph a plant, get species suggestions from the Plant.id AI service, and log a "sighting" with GPS. A
human expert then confirms, rejects or asks for a better photo. Confirmed sightings appear on a public map,
and contributors earn points and badges. The AI only *suggests* a species. Whether the app shows any
traditional use is decided by the cited library alone, and every plant screen says it is not medical advice.
The backend is Supabase: login, a Postgres database protected by row-level security, photo storage, and three
small server functions ("edge functions").

---

## Features by user role

Roles are stored in the database (`profiles.role`). The app never lets users pick their own role. New
accounts are always **citizens**. An admin can move other users between **citizen** and **expert**. Nobody can change their own role, and admin roles cannot be changed in the app. A **guest** is anyone
who has not signed in.

### Everyone (guest and up)

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| First-launch safety notice and consent | Shown once per phone. The user must tick "not medical advice" and "I will ask permission and credit knowledge holders" before continuing. | `ConsentScreen` | None (stored on the phone only) | Works fully offline |
| Home | Greeting, an offline-status pill ("Library available offline · N plants"), a large "Identify a plant" card, and shortcuts to the library and the map | `HomeScreen` | None | Works; the pill says when it is showing saved data |
| Plant library and search | Lists every plant. The search box matches local name, scientific name, Malay/English name and "used for" text. Each row is marked "Cited" or "Sample entry". | `LibraryScreen` | Copied from `verified_plants`, `look_alikes`, `source_citations`, `plant_citations` into Room (SQLite) | **Fully offline** after one sync. The sync runs on every app start and from Me → "Sync library now". It replaces the whole copy in one transaction, so a half-finished sync cannot happen. |
| Plant profile | Photo with credit (author/licence), local, scientific and common names, family, category, part used, preparation, "used for", a red **Safety** box (warnings plus "Not medical advice"), look-alikes (toxic ones flagged), and a full reference list | `PlantProfileScreen` | Same Room copy; photos hot-linked from Wikimedia Commons | Text works offline. Photos only show if the phone has cached them before. |
| Sightings map | OpenStreetMap of Sabah with expert-confirmed sightings. Filter chips per plant. Tapping a point shows the place, date and a link to the plant profile. Blurred sightings show as a shaded circle about 11 km across, not a pin. | `MapScreen` | RPC `public_sightings` (sensitive species are left out; blurred points are rounded) | Needs internet for the points. Shows an "offline" notice; previously viewed map tiles may still appear. |
| Sign up / sign in / forgot password | Email and password accounts. Sign-up takes a display name. "Forgot password" emails a link that opens the app (`nunulo://auth`) on a "Choose a new password" screen. | `SignInScreen`, `ResetPasswordScreen` | Supabase Auth; trigger `handle_new_user` creates the `profiles` row | Needs internet |

### Citizen (signed in)

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| Identify a plant | Take a photo or choose one from the gallery. Location is requested but optional. The photo is shrunk to about 1280 px and sent to the server, which asks Plant.id. Up to 5 candidates are shown with percentages. Below 50% the app shows a "Low confidence" warning. The user can tap any candidate, and it is matched against the library again (scientific name or a listed synonym). If it matches: "Found in the Sabah library" with a link to the profile. If not: "Not a documented medicinal plant… Do not eat or use this plant." | `IdentifyScreen` / `IdentifyViewModel` | Edge function `identify` → Plant.id v3; RPC `use_identify_quota` (20 per user per rolling 24 h) | Offline, the app keeps the photo and offers "Save sighting without ID", "Find it in the library" or "Try again" |
| Demo mode | If the server has no Plant.id key, `identify` returns a fixed example answer and the app shows a "Demo result" banner | `IdentifyScreen` | `identify` | n/a |
| Log a sighting | Opened from an identify result (or the offline path). Shows the GPS position (with a button to allow location), a "Blur my exact location on the public map" switch, an optional district/village, an optional local name (only for library plants), "Who shared this knowledge?" with a consent tick box (required if a person is named), and an optional "traditional use you have heard" text marked **Unverified claim** | `LogSightingScreen` | On upload: storage bucket `sighting-photos`, tables `sightings`, `name_variants`, `community_claims`. Triggers cap 10 sightings, 10 local names and 10 claims per day, and award +10 points. | **Saved on the phone first** (Room table `pending_sightings`, photo copied to app storage). WorkManager uploads it when the phone is online and retries with back-off. A photo is never uploaded twice. |
| My sightings | Lists the user's sightings with a status chip (pending / confirmed / retake requested / rejected) and the expert's latest note. Shows "N waiting to upload" for queued items. For "retake requested" there is a **Retake photo** button: the new photo is uploaded, the sighting goes back to pending, and the old photo is deleted. | `MySightingsScreen` | `sightings`, `expert_reviews`, RPC `resubmit_sighting`, signed photo URLs | Shows the last downloaded list (saved as a JSON file on the phone) with an "offline" note. Retake needs internet. |
| Notifications | In-app list of messages written by the database when an expert decides on a sighting ("Sighting confirmed… +50 points", "Retake requested", "Sighting not accepted"). Opening the list marks all as read. | `NotificationsScreen` | `notifications` (written inside `review_sighting`) | Needs internet |
| Badges and leaderboard | Points total, confirmed/total sightings, a progress bar to the next badge, the 4 badges (First Sighting 10, Kinabalu Scout 100, Herbal Scholar 300, Field Expert 600) shown as earned or locked, and the top 10 citizens by confirmed sightings | `ProgressScreen` | RPCs `my_progress`, `leaderboard`; tables `gamification_badges`, `user_badges` | Needs internet |
| Me / profile | Name, role, points; links to the screens above; sign out (also wipes the cached sightings list); offline library count with "Sync library now" | `MeScreen` | `profiles` | Profile shows from the last load; a note appears if it could not load |
| Delete my account and data | Confirmation dialog, then the server deletes every photo in the user's folder and the account. The database removes their sightings, names, claims, points, badges and notifications through cascading deletes. | `MeScreen` | Edge function `delete-account` | Needs internet; shows an error if it fails |

### Expert (and admin)

Experts also open **Me → Library: add plants and sources**, a "Library curation" screen with only the Library and Sources tabs. They can add and edit plants, sources, citation links and look-alikes. Deleting a whole plant or source, user roles, analytics, export and the Plant.id credits card stay admin-only.

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| Review queue | Three tabs with counts: **Sightings** (pending), **Local names** (pending), **Claims** (unlabelled). The expert's own submissions are filtered out, and the database also refuses them. | `ExpertQueueScreen` | `sightings`, `name_variants`, `community_claims` | Needs internet; shows an error message |
| Review one sighting | Shows the private photo (30-minute signed link), the Plant.id guess and confidence, coordinates, the district, and whether it will be blurred. The expert picks the confirmed species from the library and can write a note. **Confirm** (+50 points to the contributor), **Ask for retake** or **Reject**. Retake and reject require a reason. | `ExpertReviewScreen` | RPC `review_sighting` (checks role, blocks self-review, requires pending status, writes `expert_reviews`, awards points and badges, writes the notification) | Needs internet |
| Approve local names | Approve or reject a submitted local name. The card shows the district, who shared it and whether consent was recorded. | `ExpertQueueScreen` | RPC `review_name_variant` | Needs internet |
| Label claims | Mark a traditional-use claim "Needs research" or "Reject". Claims are never published as advice. | `ExpertQueueScreen` | RPC `label_claim` | Needs internet |

### Admin

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| **Plant.id credits card (new)** | A card at the top of the Admin screen, visible on every tab. It reads "N credits left of M · K used" and adds "· key is blocked" if Plant.id says the key cannot spend credits. If no key is set it says "No Plant.id key set; identification runs in demo mode". If the key gave no balance it says so. On any failure it says "Could not check Plant.id credits. Check your connection." The Plant.id key never leaves the server; only the counts come back. | `AdminScreen` (`AdminViewModel.load`) | Edge function `plant-id-usage`: checks `is_admin()` (403 otherwise), then calls Plant.id `GET /api/v3/usage_info` and returns `configured`, `remaining`, `used`, `limit`, `can_use`. Repository: `AdminRepository.plantIdUsage()`, DTO `PlantIdUsage`. | Shows the failure message |
| Library editing | List of plants → **Add a plant** / tap to edit. The form covers the local name, scientific name, Malay/English name, family, category (Herb/Shrub/Tree/Climber/Fern), part used, preparation, used for, warnings, a "Sensitive species" tick, a "Sample entry" tick, linking existing sources, adding a new source (author, year, title, journal/DOI), and adding one look-alike (name, how to tell apart, toxic tick). | `AdminScreen` (Library tab), `PlantEditScreen` | `verified_plants`, `source_citations`, `plant_citations`, `look_alikes` (row-level security: experts and admins add and edit; only admins delete plants and sources) | Needs internet |
| User roles | Every profile with points. For other non-admin users, tap Citizen / Expert to change the role. Your own card says you cannot change your own role; other admins' cards say an admin's role cannot be changed in the app. | `AdminScreen` (User roles tab) | RPC `set_user_role` (admin-only; refuses your own account, admin targets and any role other than citizen/expert) | Needs internet |
| Research export | Exports expert-confirmed sightings as CSV or JSON and opens the Android share sheet. Columns are id, scientific and local name, lat/long, is_blurred, place, AI confidence and date. No names or emails. Blurred **and sensitive-species** points are rounded to 0.1° (about 11 km). | `AdminScreen` (Export tab) | RPC `export_confirmed_sightings` (admin-only) | Needs internet |

---

## Data integrity and privacy features

- **Citation rule.** The plant form will not save a real (non-sample) entry unless at least one published
  source is linked. Warnings are required too (the form suggests "None recorded in source"). Each profile shows
  its full reference list and a "Cited" pill.
- **AI suggests, the library decides.** A Plant.id result only shows a traditional use if it matches a cited
  library entry. Otherwise the app says the plant is not documented and should not be eaten or used. Synonyms
  (e.g. *Costus speciosus* for *Cheilocostus speciosus*) and hybrid names with "×" are matched.
- **Not medical advice** appears on the consent screen, on every plant's Safety box and on the Me screen.
- **Community knowledge is kept apart.** Claims are stored as "unverified", experts can only label them, and they
  are never shown as advice. Naming the person who shared a name or use requires their recorded consent.
- **Sensitive species.** A plant marked sensitive is left out of the public map completely (not just blurred),
  and its coordinates are rounded in the research export.
- **Location blurring.** If the contributor asks, their coordinates are rounded to 0.1° (about 11 km) on the map
  and in the export, and the map draws an approximate circle instead of a pin.
- **Quotas.** Each account gets 20 identifications per rolling 24 hours (`use_identify_quota`, enforced on the
  server) and can submit 10 sightings per 24 hours (database trigger). This protects the paid Plant.id credits
  and stops points farming.
- **Points cannot be faked.** Points and badges are changed only by database functions (+10 on submission, −10 if rejected, +50
  on confirmation). Users may update only `display_name` and `consent_accepted_at` on their own profile, not
  their role or points.
- **Expert decisions are checked by the database.** `review_sighting` checks the role, blocks self-review,
  accepts only pending sightings and requires a reason for retake or reject.
- **Row-level security** is on for all 16 public tables. In short: the library and badges can be read by
  anyone. Experts and admins add and edit library entries; only admins delete plants and sources, and badges are written only by admins. Users see only their own sightings, claims, notifications, points log and
  badges, and experts/admins can see all sightings. Sighting photos are in a **private** bucket, in a folder
  per user. Only the owner, experts and admins can read them, and only through 30-minute signed links.
- **Account deletion (PDPA).** In-app "Delete my account and data" removes the photos and the account, and the
  database cascades the deletion to every related record. Signing out also deletes the cached sightings file on the phone.
- **API key kept on the server.** The Plant.id key is a Supabase secret, used only by the `identify` and
  `plant-id-usage` functions. The app ships only the public Supabase URL and publishable key. Server logs record
  Plant.id error codes but never the key.
- **Data use.** Photos are shrunk before upload, which saves mobile data.

---

## Backend summary (checked against the live project)

**Tables (16, all with RLS):** `profiles` (2 rows), `verified_plants` (24 plants, 0 marked sample, 0 marked
sensitive, 19 with a photo), `source_citations` (8), `plant_citations` (63 links), `look_alikes` (0),
`sightings` (6: 3 confirmed, 3 rejected), `name_variants` (0), `community_claims` (1), `expert_reviews` (7),
`gamification_badges` (4), `user_badges` (2), `reputation_logs` (9), `notifications` (7),
`identify_requests` (7), `saved_items` (0), `search_history` (0).

**Database functions (all `security definer`):** `review_sighting`, `resubmit_sighting`,
`review_name_variant`, `label_claim`, `set_user_role`, `public_sightings`, `export_confirmed_sightings`,
`leaderboard`, `my_progress`, `use_identify_quota`, `is_admin`, `is_expert_or_admin`, `add_points`,
`award_badges`; triggers `before_sighting_insert` (daily cap, forces status "pending"),
`after_sighting_insert` (+10 points), `handle_new_user` (on `auth.users`, creates the profile).

**Edge functions (all deployed, JWT required):**
- `identify` (v4): quota check, then Plant.id v3 identification; demo answer if no key.
- `delete-account` (v2): removes the user's photos, then the auth user.
- `plant-id-usage` (v1, new): admin-only Plant.id credit balance.

**Storage buckets:** `sighting-photos` (private, per-user folders; owners may upload and delete their own
files) and `plant-images` (public, admin write). The app currently does not use `plant-images` (see below).

**On the phone:** Room database with `plants`, `look_alikes`, `citations`, `plant_citations` (the offline
library) and `pending_sightings` (the upload queue); SharedPreferences for consent; a JSON cache of My sightings.

---

## New in version 1.1.0 (Iteration 4)

| Feature | Who | Screen | Backend | Offline |
|---|---|---|---|---|
| Plant form: photo URL, photo credit, other scientific names, ailment groups, page number per source | Admin | `PlantEditScreen` | `verified_plants`, `plant_citations.page` | Needs internet |
| Edit and delete look-alikes | Admin | `PlantEditScreen` | `look_alikes` (admin RLS) | Needs internet |
| Delete a plant (refused if it has sightings, claims or reviews) | Admin | `PlantEditScreen` | RPC `delete_plant` | Needs internet |
| Sources tab: edit and delete citations (refused if a real plant would have no source) | Admin | `AdminSourcesTab` | RPC `delete_citation` | Needs internet |
| Analytics tab: queue, review turnaround, AI-vs-expert agreement, districts, reviews per expert, library health | Admin | `AdminAnalyticsTab` | RPC `admin_analytics` | Needs internet |
| Withdraw a pending sighting (takes back the +10 points, deletes the photo) | Citizen | `MySightingsScreen` | RPC `withdraw_sighting` | Needs internet |
| Discard a sighting still waiting to upload | Citizen | `MySightingsScreen` | Room `pending_sightings` | Works offline |
| Edit display name | Signed in | `MeScreen` | `profiles.display_name` | Needs internet |
| Delete one notification / clear all | Signed in | `NotificationsScreen` | `notifications` (owner DELETE policy) | Needs internet |
| Bookmarks with field notes ("Saved plants") | Signed in | `PlantProfileScreen`, `SavedScreen` | Room `saved_items` ↔ `saved_items` (latest edit wins) | Works offline, syncs later |
| Recent searches | Everyone | `LibraryScreen` | Room `search_history`, uploaded when signed in | Works offline |
| Library filters: type, part used, used for (ailment group) | Everyone | `LibraryScreen` | `verified_plants.ailment_tags` | Works offline |
| Approved local names on the plant profile (person shown only with consent) | Everyone | `PlantProfileScreen` | RPC `public_name_variants`, Room `name_variants` | Works offline after sync |
| Expert alert for every new sighting | Expert/admin | `NotificationsScreen` | Trigger `notify_experts_new_sighting` | Needs internet |
| Push notifications (FCM) | Signed in | System notification → Notifications | `device_tokens`, `register_device_token`, Edge Function `send-push` | n/a |
| Unread badge on Home, "N new" on Me, "N waiting for review" card for experts | Signed in | `HomeScreen`, `MeScreen` | `notifications`, pending sightings | Refreshed on resume and every minute |

Security change: approved local names are no longer readable straight from `name_variants` (that showed who shared
a name even without their consent); the app reads them through `public_name_variants`.

## Known limitations and unfinished parts

- **Push needs Firebase set up** (`google-services.json` in `app/` and the `FCM_SERVICE_ACCOUNT` secret). Without
  it, notifications still appear in the app and badges work, but nothing reaches the phone when the app is closed.
- **Content:** the look-alikes table is still empty, so no profile shows look-alikes yet; 24 plants against a
  target of 30–50.
- **Plant.id credits card:** any failure shows the same "check your connection" message; no refresh button.
- **Plant photos** are hot-linked by URL; nothing uploads to the `plant-images` bucket.
- `review_sighting` accepts a citation id, but the app never sends one.
- `profiles.consent_accepted_at` is never written; consent is stored only on the phone.
- **The map, notifications, progress and expert/admin screens need internet.**
- The "is it a plant?" probability from Plant.id is received but not shown.
- If a sighting is queued while signed out, it waits until someone signs in.
- Password-reset emails to non-team addresses need custom SMTP configured in Supabase.
- Guests keep a recent-search list on the phone (not uploaded).

---

## Feature → source file map

Paths are relative to `app/src/main/java/my/ums/nunulo/` unless they start with `supabase/`.

| Feature | Main source files |
|---|---|
| App start, dependencies, navigation | `NunuLoApp.kt`, `AppContainer.kt`, `MainActivity.kt`, `ui/NunuLoNavHost.kt`, `ui/AppViewModel.kt` |
| Consent screen | `ui/onboarding/ConsentScreen.kt`, `data/repository/ConsentStore.kt` |
| Sign in / sign up / reset password | `ui/auth/SignInScreen.kt`, `ui/auth/SignInViewModel.kt`, `ui/auth/ResetPasswordScreen.kt`, `data/repository/AuthRepository.kt`, `data/remote/SupabaseModule.kt` |
| Home | `ui/home/HomeScreen.kt` |
| Offline library, search, plant profile | `ui/library/LibraryScreen.kt`, `ui/library/PlantProfileScreen.kt`, `ui/library/LibraryViewModels.kt`, `data/repository/LibraryRepository.kt`, `data/local/LibraryDao.kt`, `data/local/LibraryEntities.kt`, `data/local/NunuLoDatabase.kt` |
| Identify (Plant.id) | `ui/identify/IdentifyScreen.kt`, `ui/identify/IdentifyViewModel.kt`, `data/repository/IdentifyRepository.kt`, `data/repository/ImageEncoder.kt`, `ui/components/PhotoCapture.kt`, `data/repository/LocationProvider.kt`, `supabase/functions/identify/index.ts` |
| Log sighting and offline upload | `ui/sightings/LogSightingScreen.kt`, `data/repository/SightingRepository.kt`, `data/local/PendingSighting.kt`, `work/SightingUploadWorker.kt` |
| My sightings and retake | `ui/sightings/MySightingsScreen.kt`, `data/repository/SightingRepository.kt` |
| Notifications | `ui/sightings/NotificationsScreen.kt`, `data/repository/NotificationRepository.kt` |
| Map | `ui/map/MapScreen.kt`, `data/repository/MapRepository.kt`, `data/remote/SightingDtos.kt` (`PublicSighting`) |
| Badges and leaderboard | `ui/me/ProgressScreen.kt`, `data/repository/ProgressRepository.kt` |
| Me, sign out, delete account | `ui/me/MeScreen.kt`, `data/repository/AuthRepository.kt`, `supabase/functions/delete-account/index.ts` |
| Expert review | `ui/expert/ExpertQueueScreen.kt`, `ExpertReviewScreen.kt` (+ their ViewModels), `data/repository/ReviewRepository.kt` |
| Admin: library editing, roles, export | `ui/admin/AdminScreens.kt`, `data/repository/AdminRepository.kt` |
| Admin: Plant.id credits card | `ui/admin/AdminScreens.kt` (`AdminViewModel.load`, `AdminScreen`), `data/repository/AdminRepository.kt` (`plantIdUsage`), `data/remote/AdminDtos.kt` (`PlantIdUsage`), `supabase/functions/plant-id-usage/index.ts` |
| Server rules (quota, map, retake, progress, synonyms) | `supabase/migrations/iteration3_backend_hardening.sql`, `supabase/migrations/iteration3_photos_synonyms.sql` |
| Shared UI and theme | `ui/components/Components.kt`, `ui/theme/Theme.kt` |
