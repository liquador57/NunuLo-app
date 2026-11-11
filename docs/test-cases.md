# NunuLo test cases

**Summary (11 Nov 2026, v2.0.0):** 125 unit tests, 125 pass (`./gradlew.bat :app:testDebugUnitTest`). 16 server
unit tests, 16 pass (`node --test supabase/functions/identify/gate.test.ts supabase/functions/import-gbif/gbif.test.ts`).
Security suites against the live project: `pentest.sql` 89 cases, `pentest_v2_expert.sql` 16 cases,
`pentest_v2_map.sql` 16 cases; all as expected except C37, which depends on the live data (the test citizen has
already bookmarked that plant, so the insert is refused as a duplicate, not as an attack). Android lint: 0 errors.
The version 2.0.0 cases are in the section at the end of this file. The older summary below is kept for history.

**Summary (28 Oct 2026, v1.1.0):** 26 unit tests, 26 pass. Security suite `pentest.sql`: 60 cases, 58 as expected;
C22 and E1 depend on the live data (see notes). Functional cases: 18 of 48 pass; 30 are still open, and they are the ones
that need a signed-in account on the emulator (or Firebase for push).

Notes: **C22** keeps a 99% confidence because the test citizen really identified *Orthosiphon aristatus* in the
last 24 hours (the intended rule: a confidence is kept only if it matches a real identification). **E1** needs the
admin to own a sighting; the current data has none, so nothing is attempted (CHANGED 0).

Functional test cases for the report's testing chapter. Each row is a black-box test: steps on the app (emulator
`Medium_Phone`, debug build) or on the live Supabase backend. Security cases refer to `supabase/tests/pentest.sql`
by their ID (they run as a real anon / citizen / admin user inside a rolled-back transaction).

Unit tests: `./gradlew.bat :app:testDebugUnitTest` (JUnit, `app/src/test`).

## Tier 1: CRUD completion (Iteration 4)

| ID | Module | Steps | Expected | Actual | Pass/Fail |
|---|---|---|---|---|---|
| TC-LIB-01 | Admin: library | Admin → Library → open a plant → change the photo credit → Save → open the plant profile | New credit shown under the photo | | |
| TC-LIB-02 | Admin: library | Edit a plant → tick a source → type a page number → Save → Sync library → open profile | Reference list shows the page | | |
| TC-LIB-03 | Admin: library | Edit a plant → Look-alikes → Edit one → change the feature → Save look-alike | List shows the new text; profile shows it after sync | | |
| TC-LIB-04 | Admin: library | Edit a plant → Look-alikes → Delete → confirm | Look-alike removed from the list and profile | | |
| TC-LIB-05 | Admin: library | Edit a plant that has sightings → Delete plant → confirm | Refused: "This plant has sightings, claims or reviews; mark it as a sample or sensitive instead" | | |
| TC-LIB-06 | Admin: library | Add a test plant (sample) → open it → Delete plant → confirm | Plant gone from the admin list and library | | |
| TC-LIB-07 | Admin: library | Enter a photo URL starting with http:// → Save | Error "The photo URL must start with https://" | | |
| TC-SRC-01 | Admin: sources | Admin → Sources → Edit a source → change the title → Save | "Source updated."; list shows the new title | | |
| TC-SRC-02 | Admin: sources | Delete a source that is a plant's only source | Refused: "A plant would be left without a source…" | | |
| TC-SRC-03 | Admin: sources | Edit a source → year 1700 → Save | "Enter the author, title and a valid year." | | |
| TC-SGT-01 | My sightings | Citizen with a pending sighting → Withdraw → confirm | Sighting removed; points drop by 10; photo deleted from storage | | |
| TC-SGT-02 | My sightings | Airplane mode → log a sighting → My sightings → Discard on the queued item | Queued item gone; nothing uploads when back online | | |
| TC-SGT-03 | My sightings | A confirmed / rejected sighting | No Withdraw button | | |
| TC-ME-01 | Me | Me → pencil → enter " Ana " → Save | Name shows "Ana" | | |
| TC-ME-02 | Me | Me → pencil → clear the name → Save | "Enter your name." | | |
| TC-NOT-01 | Notifications | Open Notifications → tap × on one | It disappears and stays gone after reopening | | |
| TC-NOT-02 | Notifications | Clear all | List empty; "No notifications yet." | | |

### Security cases (pentest.sql)

| ID | Attack | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| C30 | Citizen calls `delete_plant` | Blocked | BLOCKED: Only admins can delete plants | Pass |
| C31 | Citizen calls `delete_citation` | Blocked | BLOCKED: Only admins can delete sources | Pass |
| C32 | Citizen withdraws their own **confirmed** sighting | Blocked | BLOCKED: Only your own pending sightings can be withdrawn | Pass |
| C33 | Citizen withdraws their own pending sighting | Allowed | CHANGED 0 (no error) | Pass |
| C34 | Citizen deletes another user's notifications | 0 changed | CHANGED 0 | Pass |
| E3 | Admin withdraws a citizen's sighting | Blocked | BLOCKED: Only your own pending sightings can be withdrawn | Pass |
| X10 | Admin deletes a plant that has sightings | Blocked | BLOCKED: This plant has sightings… | Pass |
| X11 | Admin deletes a real plant's only source | Blocked | BLOCKED: A plant would be left without a source… | Pass |
| X12 | Admin deletes an unused sample plant | Allowed | CHANGED 0 (no error) | Pass |

## Tier 2: Personal Workspace

| ID | Module | Steps | Expected | Actual | Pass/Fail |
|---|---|---|---|---|---|
| TC-WS-01 | Library search history | Guest → Library → type "fever" → wait 2 s → clear the box | "Recent: fever" chip shown | Chip "fever" shown with "Clear" | Pass |
| TC-WS-02 | Library search history | Tap "Clear" next to the recent chips | Chips disappear | | |
| TC-WS-03 | Bookmarks | Guest → open a plant → tap the bookmark icon | Sign-in screen opens | Sign-in screen opened | Pass |
| TC-WS-04 | Bookmarks | Citizen → open a plant → bookmark → Me → Saved plants and notes | Plant listed; `saved_items` row exists | | |
| TC-WS-05 | Field notes | Saved → Add note → type text → Save | Note shown under the plant; row's `note_text` set | | |
| TC-WS-06 | Offline sync | Airplane mode → bookmark a plant → back online → open Saved | Row appears in `saved_items` after sync | | |
| TC-WS-07 | Sign-out | Sign out → sign in as another user → Saved | Previous user's bookmarks not shown | | |
| TC-WS-08 | Room migration | Install v1.1 over v1.0.1 (database v5 → v6) | App opens; library intact | Opened, 24 plants | Pass |

| ID | Attack | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| C35 | Citizen reads other users' bookmarks | 0 rows | VISIBLE 0 | Pass |
| C36 | Citizen creates a bookmark for another user | Blocked | BLOCKED: row-level security | Pass |
| C37 | Citizen creates their own bookmark | Allowed | CHANGED 1 | Pass |

## Tier 3: Library filters and local names

| ID | Module | Steps | Expected | Actual | Pass/Fail |
|---|---|---|---|---|---|
| TC-FLT-01 | Library filters | Library → Used for: Digestive | Only plants tagged Digestive (6 of 24) | 6 shown: Gosing, Kaliabas, Lintotobou taragang, Paka, … | Pass |
| TC-FLT-02 | Library filters | Digestive + Type: Fern | "No plants match these filters." with "Clear filters" | Shown | Pass |
| TC-FLT-03 | Library filters | Tap "Clear filters" | All 24 plants | 24 shown | Pass |
| TC-FLT-04 | Library filters | Part used: Leaf | Plants whose part used mentions leaf/leaves | | |
| TC-FLT-05 | Admin: library | Edit a plant → tick "Used for" groups → Save → sync | Plant appears under that filter | | |
| TC-NAM-01 | Local names | Approve a name without consent → sync → open the plant | "Name · District" shown, no person's name | "TEST Nonu · Kota Belud" (person hidden) | Pass |
| TC-NAM-02 | Local names | Approve a name **with** consent → sync → open the plant | "… (shared by <person>)" | | |
| TC-MIG-02 | Room migration | Install over database v6 | App opens; library re-synced with tags | Opened, filters work | Pass |

| ID | Attack | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| A11 | Guest reads `source_person` from approved names (before fix: VISIBLE 1) | 0 rows | VISIBLE 0 | Pass |
| C38 | Another signed-in user reads `source_person` (before fix: VISIBLE 1) | 0 rows | VISIBLE 0 | Pass |
| A12 | Guest calls `public_name_variants()` | Person hidden unless consent | "Ranau:hidden, Tambunan:Willing Elder" | Pass |

## Tier 4: Admin analytics

Expected values were worked out by hand from the live data (7 sightings, 8 reviews) and match the function's output.

| ID | Measure | Hand calculation | `admin_analytics()` | Pass/Fail |
|---|---|---|---|---|
| TC-AN-01 | Sightings by status | 3 confirmed, 3 rejected, 1 retake, 0 pending | same | Pass |
| TC-AN-02 | Review turnaround (first review) | 7 sightings; mean 201.1 min / 7 = 0.479 h; median 4.15 min = 0.069 h | avg 0.479, median 0.069, n 7 | Pass |
| TC-AN-03 | AI vs expert agreement | Only sighting 11 has a confirmed library species and an AI guess; *Orthosiphon aristatus* = *Orthosiphon aristatus* → 1 of 1 | matched 1, total 1 | Pass |
| TC-AN-04 | Confirmed outside the library | Sightings 6 and 7 (*Etlingera coccinea*, not in library) | 2 | Pass |
| TC-AN-05 | Library health | 24 plants, 8 sources, 24 without look-alikes, 5 without photo | same | Pass |
| TC-AN-06 | Analytics tab (UI) | Admin → Analytics | Tiles and bars show the values above | | |

| ID | Attack | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| C39 | Citizen calls `admin_analytics()` | Blocked | BLOCKED: Only admins can view analytics | Pass |
| X13 | Admin calls `admin_analytics()` | JSON result | RESULT {...} | Pass |

## Tier 5: Notifications and push (server side)

| ID | Module | Steps | Expected | Actual | Pass/Fail |
|---|---|---|---|---|---|
| TC-PSH-01 | Expert alerts | A citizen submits a sighting | One "New sighting waiting for review" notification per expert/admin (not the submitter) | 1 created (one admin/expert account) | Pass |
| TC-PSH-02 | send-push | Insert a notification row | Trigger calls `send-push`; row gets `pushed_at`; without the Firebase secret it logs "skipped" | `pushed_at` set; log "send-push: no FCM secret, skipped 14" | Pass |
| TC-PSH-03 | send-push | Call `send-push` again for the same row | Nothing sent | {"sent":0,"reason":"missing or already pushed"} | Pass |
| TC-PSH-04 | send-push | Call with a bad id | 400 | {"error":"notification_id required"} | Pass |
| TC-PSH-07 | Build without Firebase | Build and run with no `google-services.json` | App builds and runs; push quietly off | Built; logcat "FirebaseApp initialization unsuccessful", no crash | Pass |
| TC-PSH-08 | Badges | Signed in with unread notifications → Home | Bell shows the unread count; Me shows "Notifications (N new)" | | |
| TC-PSH-09 | Expert queue card | Expert with pending sightings → Home | "N waiting for review" card opens the queue | | |
| TC-PSH-05 | Push on phone | With Firebase set up: citizen submits → expert's phone | System notification arrives; tap opens Notifications | | |
| TC-PSH-06 | Push on phone | Expert confirms → citizen's phone | "Sighting confirmed…" push | | |

| ID | Attack | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| C40 | Citizen reads other users' push tokens | 0 rows | VISIBLE 0 | Pass |
| C41 | Citizen writes a token for another user | Blocked | BLOCKED: row-level security | Pass |
| C42 | Citizen registers a token last used by someone else (shared phone) | Token reassigned to the citizen | CHANGED 0 (no error) | Pass |
| A13 | Guest registers a token | Blocked | BLOCKED: permission denied | Pass |

## Must-fixes from the verification run (29 Oct 2026)

| ID | Fix | Test | Result |
|---|---|---|---|
| TC-MF-01 | Upload retry never inserts a sighting twice (steps recorded on the queued row) | `MustFixesTest` (5 cases on `remainingUploadSteps`) | Pass |
| TC-MF-02 | Form text limits match the database (district 80, local name 80, source person 120, claim 1000) | `MustFixesTest.formLimitsMatchDatabase` | Pass |
| TC-MF-03 | Offline start with an expired token keeps the user signed in | `OfflineSessionTest` (2 cases) | Pass |
| TC-MF-04 | Leaderboard ranks by points | SQL: definition orders by points | Pass |
| TC-MF-05 | The last admin cannot be demoted; promotions still work | pentest X15 BLOCKED, X17 CHANGED 1 | Pass (replaced by TC-RL-01) |
| TC-MF-06 | Library download retried after a failure (3 s, 10 s, 30 s) and again on return to the app | `MustFixesTest.retrying*` (2 cases) | Pass |
| TC-MF-07 | Experts and admins can delete a local name or claim; citizens cannot | pentest C43 BLOCKED, X16/X18 allowed | Pass |
| TC-MF-08 | Room v7 → v8 migration keeps the library | Installed over v1.1.0 on the emulator | Pass |

### Unit tests

| Test class | Cases | Result |
|---|---|---|
| `LibraryRulesTest` (name matching, list parsing) | 4 | 4/4 pass |
| `ProfileRulesTest` (display-name validation) | 4 | 4/4 pass |
| `WorkspaceMergeTest` (bookmark sync rules) | 6 | 6/6 pass |
| `LibraryFilterTest` (category, part, ailment filters) | 6 | 6/6 pass |
| `AnalyticsFormatTest` (turnaround and percentage display) | 6 | 6/6 pass |
| `ReviewFixesTest` (code-review fixes) | 6 | 6/6 pass |
| `MustFixesTest` + `OfflineSessionTest` (must-fixes) | 10 | 10/10 pass |

## Role rules (29 Oct 2026)

Run as the admin, expert and citizen test accounts inside rolled-back transactions (`supabase/tests/pentest.sql`).

| ID | Rule | Test | Result |
|---|---|---|---|
| TC-RL-01 | An admin cannot change their own role | pentest X15 BLOCKED: You cannot change your own role | Pass |
| TC-RL-02 | An admin can promote a citizen to expert and demote an expert to citizen | pentest X20; citizen→expert and expert→citizen read back as changed | Pass |
| TC-RL-03 | Nobody can be made an admin in the app | pentest X19 BLOCKED | Pass |
| TC-RL-04 | Experts and citizens cannot change any role, directly or through the function | pentest R1, R2 BLOCKED | Pass |
| TC-RL-05 | Experts can add and edit plants, sources, citation links and look-alikes | pentest R3, R4, R5 CHANGED 1 | Pass |
| TC-RL-06 | Experts cannot delete a plant or a source | pentest R6 CHANGED 0, R7, R8 BLOCKED | Pass |
| TC-RL-07 | Citizens cannot write to the library | pentest C44 BLOCKED | Pass |
| TC-RL-08 | The expert's app shows "Library: add plants and sources" with only Library and Sources tabs, Edit but no Delete, and no "Delete plant" | Emulator, signed in as the expert, release build | Pass |
| TC-RL-09 | The admin's User roles tab shows Citizen/Expert chips for others and a note instead of chips on their own and other admins' cards | Not yet checked on a device (emulator was signed in as the expert) | Not run |

## Security advisor fixes (30 Oct 2026)

`iteration5_advisor_fixes.sql`, checked with `supabase/tests/pentest.sql` against the live project.

| ID | Attack | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| A8 | Guest calls `is_admin()` | Blocked | BLOCKED: permission denied for function is_admin | Pass |
| A14 | Guest calls `is_expert_or_admin()` | Blocked | BLOCKED: permission denied for function is_expert_or_admin | Pass |
| C24 | Citizen calls `is_admin()` (still needed by policies) | false | RESULT false | Pass |
| C45 | Citizen calls the push trigger function directly | Blocked | BLOCKED: permission denied for function push_new_notification | Pass |
| C46 | Citizen calls the expert-alert trigger function directly | Blocked | BLOCKED: permission denied for function notify_experts_new_sighting | Pass |
| C5 | Citizen inserts a sighting (triggers must still fire) | pending | RESULT pending | Pass |
| A10, A12, V1 | Guest map, public local names and library still work | unchanged | 3 decimals / consent respected / 24 plants visible | Pass |

## Version 2.0.0 (11 Nov 2026)

### Non-plant gate

Unit tests: `gate.test.ts` (server) and `IdentifyGateTest`, `IdentifyStateTest` (app).

| ID | Steps | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| TC-GATE-01 | Server test: plant score 0.49 | Outcome `not_plant`, no suggestions returned | As expected | Pass |
| TC-GATE-02 | Server test: plant score 0.50, best match 0.19 | Outcome `unsure`, no suggestions returned | As expected | Pass |
| TC-GATE-03 | Server test: plant score 0.50, best match 0.20 | Outcome `identified` | As expected | Pass |
| TC-GATE-04 | pentest G1: a citizen whose last photo was gated tries to log a sighting with an AI species | The species is stored as null | RESULT null | Pass |
| TC-GATE-05 | pentest G2: a citizen tries to rewrite their identify record to "identified" | 0 rows changed | CHANGED 0 | Pass |
| TC-GATE-06 | **Photo set, on a phone:** 10 photos that are not plants (microphone, face, chair, phone, food, wall, pet, car, page of text, hand) | 10 of 10 show "This doesn't look like a plant" and no species | | Not run yet |
| TC-GATE-07 | **Photo set, on a phone:** 10 plant photos, at least 5 of library plants | None is refused as "not a plant" | | Not run yet |

For TC-GATE-06 and 07, read the outcomes back with:
`select id, created_at, is_plant, outcome from public.identify_requests order by created_at desc limit 20;`
Twenty photos use one account's daily limit, so use two accounts. Thresholds: `PLANT_THRESHOLD = 0.5`,
`MIN_CONFIDENCE = 0.2` in `supabase/functions/identify/gate.ts`.

### Credentialed expert (`pentest_v2_expert.sql`, cases V1 to V11)

| ID | Rule | Result |
|---|---|---|
| TC-EXP-01 | A citizen can apply once; they cannot approve themselves or read other people's applications | Pass (V cases; C49) |
| TC-EXP-02 | An admin cannot make someone an expert without an approved application | Pass (X20 BLOCKED) |
| TC-EXP-03 | Approving needs a note on how the credentials were checked | Pass |
| TC-EXP-04 | An admin cannot review a sighting, approve a local name or label a claim | Pass (E1, E2 BLOCKED: Only a credentialed expert can review sightings) |
| TC-EXP-05 | A revoked expert is refused by the next review | Pass |
| TC-EXP-06 | Only a credentialed expert can sign off a library entry; editing the entry clears the sign-off | Pass |
| TC-EXP-07 | The reviewer's name leaves the database only as the byline; the demo account reads "Demo expert (placeholder account)" | Pass (C47, C48, A15; read back live) |
| TC-EXP-08 | On a phone: apply as a citizen, approve as admin, the user's bottom bar gains Review after the profile reloads | Not run yet |

### Real-location map (`pentest_v2_map.sql`, cases M1 to M9b)

| ID | Rule | Result |
|---|---|---|
| TC-MAP-01 | Published records are readable by guests; only an admin (through the import) can write them | Pass |
| TC-MAP-02 | "Confirm · wild" is refused without a captured location or without a surroundings photo | Pass |
| TC-MAP-03 | A sighting confirmed as cultivated is not returned by `public_sightings` and earns no points | Pass |
| TC-MAP-04 | A gallery sighting is stored with no latitude or longitude, whatever the app sends | Pass |
| TC-MAP-05 | Emulator, guest: the map draws 427 squares; tapping one shows the specimen, year, place and "Open the record" | Pass (`docs/evidence/ux/map-two-layers.png`, `map-record-card.png`) |
| TC-MAP-06 | Emulator, guest: "See it on the map" on Botu opens the map filtered to Botu (26 records) | Pass (`docs/evidence/ux/map-filtered-from-profile.png`) |
| TC-MAP-07 | On a phone: log a camera sighting of a wild library plant and one of a garden plant; the expert confirms the first as wild and the second as cultivated | First has a pin with "Confirmed by ...", +50 points; second has no pin, points unchanged. Not run yet |
| TC-MAP-08 | On a phone, as admin: Admin → Library → "Fetch herbarium records (GBIF)" | Reports the records found and adds none twice. Not run yet (the first load was done in SQL with the same rules) |

### Interface

| ID | Steps | Expected | Actual | Pass/Fail |
|---|---|---|---|---|
| TC-UX-01 | Sign in with both fields empty | An error under each field; nothing is sent | As expected (`signin-field-errors.png`) | Pass |
| TC-UX-02 | Largest system font: Home, Library, Plant profile, Map, Sign in | No clipped text; buttons still reachable | As expected | Pass |
| TC-UX-03 | Plant profile order | Review status, then Safety, then Traditional use | As expected (`profile-safety-first.png`) | Pass |
| TC-UX-04 | Search the UI code for text under 13 sp and tap targets under 48 dp | No hits | No hits | Pass |
| TC-UX-05 | Android lint | 0 errors | 0 errors, 24 warnings (newer library versions available) | Pass |
| TC-UX-06 | On a phone, each role: walk the main tasks (scan and log; review; approve an expert; edit a plant and leave without saving) | Each destructive step asks first; each list shows loading, empty or error | | Not run yet |
