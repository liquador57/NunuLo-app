# NunuLo: closing the FYP app gaps (design)

*28 October 2026. Deadline: end of Thursday 29 October. Scope agreed with the developer in chat.*

## Why
The FYP guideline (Cohort 2022 briefing, slide 9) asks a mobile product project for at least 8 modules with
real CRUD (login/register/forgot password don't count), at least 8 tables, and one "WOW factor". FYP 2 also
needs unit-testing results and an evaluation "according to professional practices". A gap analysis against
the guideline and the supervisor's example report found these app gaps. The report will be rewritten from
the finished app, so the app is the source of truth.

## Decisions
- Build in five tiers, in order. Each tier ends with a build, passing tests and an emulator check, so the app
  is demo-ready whichever tier is last finished. If time runs short, Tier 5 is cut first.
- Supabase stays the backend. Firebase is added **only** for push (FCM). No Crashlytics, no migration.
- Testing: JUnit unit tests for the logic, `supabase/tests/pentest.sql` cases for every new RPC/policy, and
  `docs/test-cases.md` (per-module test-case table for the report).
- Out of scope: inventing botanical content (look-alike data, extra plants). The developer supplies sourced
  data; loading it is a separate task. Setting the Plant.id key is the developer's dashboard step.

## Tier 1: CRUD completion
- **Plant form** gains the missing fields: photo URL, photo credit, synonyms, ailment tags (Tier 3), and a page
  number per linked citation.
- **Delete plant** via RPC `delete_plant(p_id)`: admin only; refuses if any sighting, claim or review references
  the plant ("This plant has sightings; mark it sample/sensitive instead"); otherwise deletes (citations links,
  look-alikes, saved items and name variants cascade).
- **Sources tab** (admin): list, edit, delete citations. Delete via RPC `delete_citation(c_id)`: refuses if a
  non-sample plant would be left with no citation.
- **Look-alikes**: list on the plant form with edit and delete (direct table writes; admin RLS already allows).
- **Withdraw sighting** (citizen) via RPC `withdraw_sighting(s_id)`: own sighting, status `pending` only;
  reverses the +10 points with a `reputation_logs` entry, deletes the row (reviews cascade; linked names and
  claims are deleted too). The app then deletes the photo from storage.
- **Edit display name** on Me (1–40 chars, trimmed), updating `profiles.display_name` (RLS allows own row).
- **Notifications**: delete one, clear all (new owner-only DELETE policy).

## Tier 2: Personal Workspace
- Room tables `saved_items` (remote id nullable, plant id, note, updated_at, pending flag, deleted flag) and
  `search_history` (query, created_at, uploaded flag).
- Bookmark toggle on the plant profile; "Saved" screen (from Me and Home) listing saved plants with an
  editable field note. Works offline; a sync step (on app start, after sign-in, and via the existing WorkManager
  pattern) pushes pending changes and pulls the server copy. Conflicts: latest `updated_at` wins.
- Search history: a query is recorded when the user submits/settles a search (not on every keystroke), shown
  as recent-search chips in the library, clearable. Uploaded best-effort when signed in.
- Guests: bookmark and history prompt to sign in. Sign-out wipes the local workspace copy.

## Tier 3: Library filters and local names
- New column `verified_plants.ailment_tags text` (comma-separated groups: Skin & wounds, Digestive,
  Pain & fever, Respiratory, Women's health, General health). Filled for the existing plants from their
  "used for" text by a migration; editable in the plant form.
- Library filter chips: **category** (exact), **part used** (keyword: leaf, root, stem, bark, shoot, fruit,
  flower, rhizome, whole plant), **ailment group** (tag). Filters combine with the text search (AND).
  Filtering is a pure function so it can be unit-tested.
- **Approved local names** shown on the profile with district. Served by a `security definer` RPC
  `public_name_variants()` returning plant_id, local_name, district, and source_person **only when
  consent_given**. Synced into a Room table with the library so it works offline. The public select on
  `name_variants` for approved rows is replaced so `source_person` no longer leaks.

## Tier 4: Admin analytics
- RPC `admin_analytics()` (admin only) returning one JSON object:
  sightings by status; pending queue size (sightings, names, claims); review turnaround (average and median
  hours from sighting creation to first review); AI agreement (% of confirmed sightings where `api_species`
  matches the confirmed plant's scientific name or a synonym, ignoring case and author names); sightings by
  district (top 10); contributors active in 30 days; reviews per expert; library health (plants, citations,
  plants with no look-alikes, plants with no photo).
- New Admin tab "Analytics": stat tiles plus simple horizontal bars drawn in Compose (no chart library).
- These numbers feed Objective 3 (verification efficiency, dataset accuracy) in the report.

## Tier 5: Notifications and FCM push
- Unread count on the notifications bell (Home and Me); experts/admins see "N waiting for review" on Home.
- Table `device_tokens(user_id, token unique, updated_at)`, owner-only RLS. The app gets the FCM token after
  sign-in and on token refresh, upserts it, deletes it on sign-out. Android 13+ notification permission is
  requested after sign-in.
- New sighting → a trigger writes a "New sighting waiting for review" notification for each expert/admin
  (excluding the submitter).
- Edge function `send-push`, called by a database webhook on `notifications` insert: looks up the user's
  tokens and sends via FCM HTTP v1 using the `FCM_SERVICE_ACCOUNT` secret; removes tokens FCM reports as
  unregistered. With no secret set it returns 200 and does nothing.
- Developer steps: create the Firebase project, add Android app `my.ums.nunulo`, put `google-services.json`
  in `app/` (kept out of Git), add the service-account JSON as the Supabase secret. Without the file the app
  must still build (the Google Services plugin is applied only when the file exists).

## Testing
- Unit tests (JUnit, `app/src/test`): plant name/synonym matching, library filtering, ailment-tag parsing,
  display-name validation, workspace conflict rule, analytics formatting helpers.
- `pentest.sql`: citizen cannot delete plants/citations, cannot withdraw another user's or a reviewed
  sighting, cannot read analytics, cannot read another user's tokens or saved items; `public_name_variants`
  hides source_person without consent; `delete_plant` refuses a plant with sightings.
- `docs/test-cases.md`: per-module table (ID, module, steps, expected, actual, pass/fail), updated each tier.
- After each tier: `assembleDebug`, `testDebugUnitTest`, pentest script, emulator walk-through of the new
  screens. README and `docs/features.md` updated at the end.
