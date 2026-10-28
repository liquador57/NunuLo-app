# NunuLo test cases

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

### Unit tests

| Test class | Cases | Result |
|---|---|---|
| `LibraryRulesTest` (name matching, list parsing) | 4 | 4/4 pass |
| `ProfileRulesTest` (display-name validation) | 4 | 4/4 pass |
