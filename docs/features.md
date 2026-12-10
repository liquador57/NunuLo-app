# NunuLo: feature catalogue

*Written from the source code and the live Supabase project (`zxqdmlgxrdqzgdhcjcsx`). First written on
27 October 2026 for version 1.1.0; updated on 11 November 2026 for **version 2.0.0** (minSdk 26, targetSdk 36).
It describes what the code does now, not what is planned.*

## Overview

NunuLo is an Android app (Kotlin and Jetpack Compose) for Sabah's traditional medicinal plants. It has two
halves. The first is a **cited field guide**: a library of plants, each linked to published sources, that is
copied onto the phone and works without internet. The second is **community science**: signed-in users
photograph a plant, get species suggestions from the Plant.id AI service, and log a "sighting" with GPS. A
credentialed expert then confirms, rejects or asks for better photos. The public map shows where each herb really
grows: published herbarium records, plus the sightings an expert confirmed as growing wild. Contributors earn
points and badges. The AI only *suggests* a species. Whether the app shows any
traditional use is decided by the cited library alone, and every plant screen says it is not medical advice.
The backend is Supabase: login, a Postgres database protected by row-level security, photo storage, and
small server functions ("edge functions").

---

## What version 2.0.0 changed (read this first)

Version 2.0.0 answers four points raised by the examiners in November 2026.

| Examiner's point | What the app does now |
|---|---|
| A real expert must confirm sightings | Only a **credentialed expert** can review. A user applies in the app with their qualification and affiliation (or an admin enters it for them), and an admin approves it with a note on how the credentials were checked. The database checks this on every review. **Admins can no longer confirm anything**: not sightings, not local names, not claims. |
| The map must show where herbs really grow | The map has two layers. **Published records** are herbarium specimens collected in Sabah, taken from GBIF (427 records for 21 of the 24 plants). **Confirmed sightings** are only those an expert judged to be growing **wild**. A herb in a garden or a pot can have its species confirmed, but it never gets a pin. |
| A photo that is not a plant must return no species | The server checks Plant.id's "is this a plant?" score first. A microphone, a face or a chair gets "This doesn't look like a plant" and no species. A plant too unclear to name gets "We couldn't identify this plant". |
| The interface must follow UI/UX principles | Every screen was rebuilt on shared components and Nielsen's ten heuristics. See `docs/ux-heuristics.md`. |

**Limits that must be stated honestly**

- **The library is not expert-reviewed yet.** Every entry is cited from published sources by the student. An entry
  only reads "Reviewed by ..." after a real expert signs it off in the app. Until then it reads
  "Cited · awaiting expert review".
- **The demo expert is a placeholder.** The one expert account today is a test account. Everywhere a reviewer's
  name appears, it is shown as exactly "Demo expert (placeholder account)". It must be replaced by a real expert
  before any result is called expert-confirmed.
- **Published records are GBIF herbarium specimens only.** Localities named in the cited papers are not on the map
  yet. Three plants (*Tinospora crispa*, *Carica papaya*, *Zingiber officinale*) have no Sabah specimen with
  coordinates in GBIF. GBIF treats *Physalis minima* as a synonym of *P. angulata*, so that plant's records are
  filed under the second name.
- **A gallery photo is never mapped.** The app cannot know where a gallery photo was taken, so such a sighting is
  stored with no location. It can still be identified and reviewed for its species.
- **The gate is not proof that the plant is real.** A plastic plant, or a photo of a picture of a plant, may still
  pass, because Plant.id sees a plant. The expert's review of the two photos is the second check.
- **Altitude is not used.** It is not recorded, shown or checked.

**New and changed features in 2.0.0**

| Feature | Who | Screen | Backend |
|---|---|---|---|
| Non-plant gate: "not a plant", "couldn't identify" and "identified" outcomes | Citizen | `IdentifyScreen` | Edge function `identify` (`gate.ts`), `identify_requests.is_plant`, `outcome` |
| Identifications left today | Citizen | `IdentifyScreen` | `use_identify_quota` |
| Result as one best-match card ("Very likely · 92% match"), other matches folded away, actions fixed at the bottom | Citizen | `IdentifyScreen` | none |
| Sighting log in four steps: Photos, Where, Knowledge, Send | Citizen | `LogSightingScreen` | `sightings` capture columns |
| Second photo of the surroundings, and "where is it growing?" (forest, roadside or field, riverbank, garden or pot) | Citizen | `LogSightingScreen` | `sightings.context_image_path`, `habitat` |
| Capture evidence: camera or gallery, location read with the photo, GPS accuracy, fake-GPS flag | Citizen | automatic | `sightings.photo_source`, `location_source`, `gps_accuracy_m`, `is_mock_location`, `captured_at` |
| Sighting details screen, with "Confirmed by ..." and Withdraw | Citizen | `SightingDetailScreen` | RPC `my_sighting_reviews` |
| Apply to be an expert | Citizen | `ExpertApplyScreen` | `expert_profiles`, RPC `submit_expert_application` |
| Approve, decline or enter an expert, with a verification note | Admin | Admin → Experts | RPCs `decide_expert_application`, `admin_enter_expert` |
| Review screen with evidence first: two photos, a map of nearby published records, warning flags, then **Confirm · wild**, **Confirm · cultivated**, **Ask for retake**, **Reject** | Expert | `ExpertReviewScreen` | RPCs `sighting_review_context`, `review_sighting` |
| Sign off a library entry | Expert | `PlantEditScreen` | RPC `sign_off_plant`; any later edit clears the sign-off |
| Two-layer map, "Open the record" on gbif.org, "See it on the map" from a plant profile | Everyone | `MapScreen`, `PlantProfileScreen` | `reference_localities`, RPCs `public_reference_localities`, `public_sightings` |
| Fetch herbarium records | Admin | Admin → Library | Edge function `import-gbif` |
| "Photos the AI refused" card | Admin | Admin → Analytics | RPC `admin_analytics` (`identify_gate`) |
| Role-based home and bottom bar (experts get a Review tab with a badge) | Signed in | `HomeScreen`, `NunuLoNavHost` | none |

**Points in 2.0.0:** +10 when a sighting is sent, +50 when an expert confirms it **as growing wild**, 0 for a
confirmed cultivated plant (no penalty), −10 when a sighting is rejected.

The tables below were written for versions 1.1.0 and 1.2.0. Rows that 2.0.0 changed have been rewritten.

---

## Features by user role

Roles are stored in the database (`profiles.role`). The app never lets users pick their own role. New
accounts are always **citizens**. An admin can make a citizen an **expert** only after approving that person's
expert application, and can move an expert back to citizen. Nobody can change their own role, and admin roles
cannot be changed in the app. A **guest** is anyone
who has not signed in.

### Everyone (guest and up)

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| First-launch safety notice and consent | Shown once per phone. The user must tick "not medical advice" and "I will ask permission and credit knowledge holders" before continuing. | `ConsentScreen` | None (stored on the phone only) | Works fully offline |
| Home | Greeting, an offline-status pill ("Library available offline · N plants"), a large "Identify a plant" card, and shortcuts to the library and the map | `HomeScreen` | None | Works; the pill says when it is showing saved data |
| Plant library and search | Lists every plant. The search box matches local name, scientific name, Malay/English name and "used for" text. Each row is marked "Cited" or "Sample entry". | `LibraryScreen` | Copied from `verified_plants`, `look_alikes`, `source_citations`, `plant_citations` into Room (SQLite) | **Fully offline** after one sync. The sync runs on every app start and from Me → "Sync library now". It replaces the whole copy in one transaction, so a half-finished sync cannot happen. |
| Plant profile | Photo with credit (author/licence), local, scientific and common names, family, category, part used, preparation, "used for", a red **Safety** box (warnings plus "Not medical advice"), look-alikes (toxic ones flagged), and a full reference list | `PlantProfileScreen` | Same Room copy; photos hot-linked from Wikimedia Commons | Text works offline. Photos only show if the phone has cached them before. |
| Map | OpenStreetMap of Sabah, filling the screen. Two layers, each with a switch: **Published records** (blue squares: GBIF herbarium specimens) and **Confirmed sightings** (green pins: only sightings an expert confirmed as wild). One plant filter. Tapping a square shows the specimen, year and place, with "Open the record" (gbif.org). Tapping a pin shows the place, date and "Confirmed by ...". Blurred sightings show as a shaded circle about 11 km across. | `MapScreen`, `MapViewModel` | Room `reference_localities` (from RPC `public_reference_localities`); RPC `public_sightings` (wild only; sensitive species left out; blurred points rounded) | Published records show offline after one sync. Sightings need internet; an "offline" notice says so. |
| Sign up / sign in / forgot password | Email and password accounts. Sign-up takes a display name. "Forgot password" emails a link that opens the app (`nunulo://auth`) on a "Choose a new password" screen. | `SignInScreen`, `ResetPasswordScreen` | Supabase Auth; trigger `handle_new_user` creates the `profiles` row | Needs internet |

### Citizen (signed in)

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| Identify a plant | Take a photo or choose one from the gallery. The photo is shrunk to about 1280 px and sent to the server, which asks Plant.id. The server's gate decides the outcome: **not a plant** (no species shown, nothing can be logged), **couldn't identify** (it is a plant but too unclear; it can still be sent to an expert), or **identified**. An identified result shows one best-match card with a word and a percentage ("Very likely · 92% match"), other candidates under "Other possible matches", and the library answer: "In the Sabah library", or "Not a documented medicinal plant… Do not eat or use this plant." The screen says how many identifications are left today. | `IdentifyScreen` / `IdentifyViewModel` | Edge function `identify` (`gate.ts`: plant score below 0.5 = not a plant; best match below 0.2 = unsure) → Plant.id v3; RPC `use_identify_quota` (20 per user per rolling 24 h) | Offline, the app keeps the photo and offers "Save sighting without ID", "Find it in the library" or "Try again" |
| Demo mode | If the server has no Plant.id key, `identify` returns a fixed example answer and the app shows a "Demo result" banner | `IdentifyScreen` | `identify` | n/a |
| Log a sighting | Four steps with a progress line. **Photos:** the plant photo and a second, wider photo of the surroundings. **Where:** the location read when the camera photo was taken (a gallery photo has none), where it is growing (forest, roadside or field, riverbank, garden or pot), an optional place name and a "hide my exact spot" switch. **Knowledge:** an optional local name, who shared it (with a consent tick), and an optional use the user heard, marked unverified. **Send:** a summary that says plainly whether this sighting can go on the map, with a shortcut back to each step. | `LogSightingScreen`, `LogSightingRules` | On upload: storage bucket `sighting-photos`, tables `sightings`, `name_variants`, `community_claims`. Triggers cap 10 sightings, 10 local names and 10 claims per day, and award +10 points. | **Saved on the phone first** (Room table `pending_sightings`, photos copied to app storage). WorkManager uploads it when the phone is online and retries with back-off. A photo is never uploaded twice. |
| My sightings and Sighting details | Cards with a square photo, a status chip in plain words ("Waiting for an expert", "Confirmed · on the map", "Confirmed · cultivated, not mapped", "Retake needed", "Not accepted") and the expert's note. "N waiting to upload" for queued items. **Retake photos** takes both photos again. Tapping a card opens **Sighting details**: both photos, the decision, "Confirmed by ...", everything that was sent, and **Withdraw** for a pending sighting. | `MySightingsScreen`, `SightingDetailScreen` | `sightings`, RPCs `my_sighting_reviews`, `resubmit_sighting_photos`, `withdraw_sighting`, signed photo URLs | Shows the last downloaded list (saved as a JSON file on the phone) with an "offline" note. Photos, retake and withdraw need internet. |
| Notifications | In-app list of messages written by the database when an expert decides on a sighting ("Sighting confirmed… +50 points", "Retake requested", "Sighting not accepted"). Opening the list marks all as read. | `NotificationsScreen` | `notifications` (written inside `review_sighting`) | Needs internet |
| Badges and leaderboard | Points total, confirmed/total sightings, a progress bar to the next badge, the 4 badges (First Sighting 10, Kinabalu Scout 100, Herbal Scholar 300, Field Expert 600) shown as earned or locked, and the top 10 citizens by confirmed sightings | `ProgressScreen` | RPCs `my_progress`, `leaderboard`; tables `gamification_badges`, `user_badges` | Needs internet |
| Me / profile | Name, role, points; links to the screens above; sign out (also wipes the cached sightings list); offline library count with "Sync library now" | `MeScreen` | `profiles` | Profile shows from the last load; a note appears if it could not load |
| Delete my account and data | Confirmation dialog, then the server deletes every photo in the user's folder and the account. The database removes their sightings, names, claims, points, badges and notifications through cascading deletes. | `MeScreen` | Edge function `delete-account` | Needs internet; shows an error if it fails |

### Expert

From 2.0.0 only a credentialed expert reviews. An admin can open the queue but sees it read-only.

Experts also open **Me → Library: add plants and sources**, a "Library curation" screen with only the Library and Sources tabs. They can add and edit plants, sources, citation links and look-alikes. Deleting a whole plant or source, user roles, analytics, export and the Plant.id credits card stay admin-only.

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| Review queue | Three tabs with counts: **Sightings** (pending), **Local names** (pending), **Claims** (unlabelled). The expert's own submissions are filtered out, and the database also refuses them. | `ExpertQueueScreen` | `sightings`, `name_variants`, `community_claims` | Needs internet; shows an error message |
| Review one sighting | Fits one screen. Both photos side by side (tap to enlarge), a map with the sighting and the published records of the chosen species ("Nearest record 3.2 km"), and warning flags as chips: far from records (over 25 km), no published records, gallery photo, no location, no surroundings photo, GPS worse than 100 m, fake GPS, reported as garden or pot, no AI check. A flag never rejects anything by itself. The expert picks the species, then **Confirm · wild** (+50 points, goes on the map), **Confirm · cultivated** (species confirmed, no pin, no points change), **Ask for retake** or **Reject**. Retake and reject need a reason, with quick-pick reasons. | `ExpertReviewScreen`, `ReviewRules` | RPCs `sighting_review_context`, `review_sighting` (credentialed experts only, blocks self-review, requires pending status, refuses "wild" without a captured location and a surroundings photo, writes `expert_reviews`, awards points and badges, writes the notification) | Needs internet |
| Approve local names | Approve or reject a submitted local name. The card shows the district, who shared it and whether consent was recorded. | `ExpertQueueScreen` | RPC `review_name_variant` | Needs internet |
| Label claims | Mark a traditional-use claim "Needs research" or "Reject". Claims are never published as advice. | `ExpertQueueScreen` | RPC `label_claim` | Needs internet |

### Admin

| Feature | What it does | Screen | Backend | Offline behaviour |
|---|---|---|---|---|
| **Plant.id credits card (new)** | A card at the top of the Admin screen, visible on every tab. It reads "N credits left of M · K used" and adds "· key is blocked" if Plant.id says the key cannot spend credits. If no key is set it says "No Plant.id key set; identification runs in demo mode". If the key gave no balance it says so. On any failure it says "Could not check Plant.id credits. Check your connection." The Plant.id key never leaves the server; only the counts come back. | `AdminScreen` (`AdminViewModel.load`) | Edge function `plant-id-usage`: checks `is_admin()` (403 otherwise), then calls Plant.id `GET /api/v3/usage_info` and returns `configured`, `remaining`, `used`, `limit`, `can_use`. Repository: `AdminRepository.plantIdUsage()`, DTO `PlantIdUsage`. | Shows the failure message |
| Library editing | List of plants → **Add a plant** / tap to edit. The form covers the local name, scientific name, Malay/English name, family, category (Herb/Shrub/Tree/Climber/Fern), part used, preparation, used for, warnings, a "Sensitive species" tick, a "Sample entry" tick, linking existing sources, adding a new source (author, year, title, journal/DOI), and adding one look-alike (name, how to tell apart, toxic tick). | `AdminScreen` (Library tab), `PlantEditScreen` | `verified_plants`, `source_citations`, `plant_citations`, `look_alikes` (row-level security: experts and admins add and edit; only admins delete plants and sources) | Needs internet |
| User roles and Experts | **Experts** tab: applications waiting, with Approve / Decline (a note on how the credentials were checked is required), and "Add an expert" for someone who cannot apply themselves, with a "Demo placeholder account" switch. **User roles** tab: every profile with points. Expert can only be chosen for a user whose application is approved. | `AdminScreen` (Experts and User roles tabs) | RPCs `decide_expert_application`, `admin_enter_expert`, `set_user_role` (admin-only; refuses your own account, admin targets, and expert without an approved application) | Needs internet |
| Research export | Exports expert-confirmed sightings as CSV or JSON and opens the Android share sheet. Columns: id, scientific and local name, lat/long, is_blurred, place, AI confidence, **is_wild, location_source, gps_accuracy_m, confirmed_by** and date. No contributor names or emails. Blurred and sensitive-species points are rounded to 0.1° (about 11 km). | `AdminScreen` (Export tab) | RPC `export_confirmed_sightings` (admin-only) | Needs internet |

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
  when confirmed as growing wild, 0 when confirmed as cultivated). Users may update only `display_name` and `consent_accepted_at` on their own profile, not
  their role or points.
- **Expert decisions are checked by the database.** `review_sighting` checks that the caller is an approved,
  credentialed expert (an admin is refused), blocks self-review, accepts only pending sightings, requires a reason
  for retake or reject, and refuses "wild" for a sighting with no captured location or no surroundings photo.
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

## New in version 2.1.0 (UI revamp)

- **Plant-name setting.** English by default; Traditional (cited), Scientific or Malay on request. On Home (under
  My sightings, for citizens and guests), in Me → Settings (every role) and as a dropdown in the Library. Names
  follow it in the library list (sorted by the shown name), plant profile, identify result, map, My sightings and
  sighting details. A plant without that kind of name shows its traditional name with a "local name" tag; no
  name is ever invented. Rules: `data/repository/PlantNames.kt` (unit-tested); setting: `NameModeStore`.
- **Rainforest look.** Warm paper page, green Home header ending in a fringe of leaves, Fraunces titles and Inter
  text (bundled, so offline too), leaf-tip shapes on cards, tiles and main buttons. Anything that frames a plant
  photo or a map stays a plain rounded rectangle; nothing is drawn over a plant.
- **Photo focus.** Library photos carry where the plant sits (`image_focus_y`), so square crops keep the plant in
  view. Admins can edit it in the plant form. Needs `iteration7_image_focus.sql` applied.
- **Motion.** Only on interaction, 80–250 ms (the identify confidence bar 350 ms), no bounce: buttons press in,
  screens fade and rise, tabs crossfade, photos grow from where they were tapped, the first list rows fade in,
  chips and status chips crossfade, the map card slides up. A pulsing leaf replaces the spinner while
  identifying. The phone's "remove animations" setting switches it all off. All values: `ui/theme/Motion.kt`.

## Known limitations and unfinished parts

- **Push needs Firebase set up** (`google-services.json` in `app/` and the `FCM_SERVICE_ACCOUNT` secret). Without
  it, notifications still appear in the app and badges work, but nothing reaches the phone when the app is closed.
- **Content:** the look-alikes table is still empty, so no profile shows look-alikes yet; 24 plants against a
  target of 30–50.
- **Plant.id credits card:** any failure shows the same "check your connection" message; no refresh button.
- **Plant photos** are hot-linked by URL; nothing uploads to the `plant-images` bucket.
- `review_sighting` accepts a citation id, but the app never sends one.
- `profiles.consent_accepted_at` is never written; consent is stored only on the phone.
- **Notifications, progress and the expert/admin screens need internet.** On the map, published records show
  offline; confirmed sightings need internet.
- Since 2.0.0 the "is it a plant?" probability decides whether any species is shown (see the gate above).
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
