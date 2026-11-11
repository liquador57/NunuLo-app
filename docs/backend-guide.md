# NunuLo backend guide (Supabase)

A plain-English tour of the server side of NunuLo, written so it can be explained to an examiner.
Everything here comes from the files in `supabase/` and, for the parts created before that folder existed,
from the live database itself (marked **base schema** below).

> **Where the code lives**
> - `supabase/migrations/*.sql`: database changes from Iteration 3 onwards (tables, functions, policies).
> - `supabase/functions/<name>/index.ts`: Edge Functions (small TypeScript programs running on Supabase's servers).
> - `supabase/tests/pentest.sql`: the penetration test script.
> - **Base schema**: the original tables, the role helpers, `review_sighting`, `add_points`, badges and the
>   sign-up trigger were created in the live project in Iterations 1–2, before the migrations folder was
>   started.
> - `supabase/schema.sql`: a snapshot of the **whole** live database (30 Oct 2026), base schema included:
>   tables, foreign keys, indexes, every function, triggers, policies, grants, storage buckets and badges.
>   Run it alone to rebuild the database on a new project; the migrations are the change history.

---

## 1. Overview

### What lives in Supabase

| Part | What NunuLo uses it for |
|---|---|
| **Auth** | Email + password accounts. A trigger on `auth.users` (`handle_new_user`, base schema) creates a `profiles` row for every new user with role `citizen` and the display name from sign-up (default "Citizen scientist"). The app uses the **PKCE** flow (`SupabaseModule.kt`). |
| **Postgres + row-level security (RLS)** | All data: the plant library, sightings, reviews, points, notifications, bookmarks. **RLS is switched on for all 17 tables in `public`.** Each table has policies that say which rows a user may see or change. |
| **Server functions (RPCs)** | PL/pgSQL functions marked `security definer`. They run with the database owner's rights, but each one checks who is calling first (`auth.uid()`, `is_admin()`, `is_expert_or_admin()`). All "important" actions (reviewing, awarding points, changing roles, deleting) go through them. |
| **Triggers** | Run automatically on insert: force safe starting values, give +10 points, notify experts, push notifications. |
| **Storage** | Two buckets: `sighting-photos` (**private**, 5 MB, JPEG/PNG/WebP) and `plant-images` (public, 5 MB, same types). |
| **Edge Functions** | `identify` (calls Plant.id), `plant-id-usage` (admin credit check), `send-push` (Firebase push), `delete-account` (PDPA account deletion). |

### Why the database enforces the rules, not the app

The Android app is in the user's hands. Anyone can take the public "anon" key from the APK and call the
Supabase API directly, skipping every check in the Kotlin code. So the rules that matter (who can review,
how many points you get, what role you have, what is public) are enforced **in the database**:

- **Points** are only changed by `add_points`, which is only called from triggers and other server functions.
  Users have no permission to update `reputation_points` or insert into `reputation_logs`.
- **Roles** live in `profiles.role`. Users may only update their own `display_name` and
  `consent_accepted_at` (column-level grants), so they cannot promote themselves. Only `set_user_role` changes roles.
- **Review state**: a new sighting is always forced to `pending` by a trigger, and only `review_sighting`
  (expert/admin only) can move it on.

The app still checks things too (to show friendly messages and hide buttons), but that is for usability,
not security.

---

## 2. Tables and who can access them

"Own" means `user_id` / `submitted_by` / `id` equals the signed-in user (`auth.uid()`).
"Expert" means expert **or** admin (`is_expert_or_admin()`). Anything not listed is **denied** by RLS.

### Plant library (public reading, experts curate)

| Table | Stores | Read | Write |
|---|---|---|---|
| `verified_plants` | Library entries: scientific/local/common name, family, category, part used, preparation, illness treated, warnings, photo URL + credit, `synonyms`, `ailment_tags`, `is_sensitive`, `is_sample` | Everyone, incl. signed out | Insert/update: expert. Delete: admin only (policies in `iteration4_roles.sql` ~L21–25), and in practice through `delete_plant` |
| `source_citations` | Literature sources (author, year, title, journal/DOI, notes) | Everyone | Insert/update: expert. Delete: admin (`iteration4_roles.sql` ~L27–31) |
| `plant_citations` | Link table plant ↔ citation, with page | Everyone | Expert, all operations (`iteration4_roles.sql` ~L34–36) |
| `look_alikes` | Plants that look similar, `is_toxic`, distinguishing feature | Everyone | Expert, all operations (`iteration4_roles.sql` ~L38–40) |

### Community data

| Table | Stores | Read | Write |
|---|---|---|---|
| `profiles` | One row per user: display name, `role` (citizen/expert/admin), `reputation_points`, consent time | Own row; experts see all | Update own row, but **only** `display_name` and `consent_accepted_at` (column grants). Display name 1–60 chars |
| `sightings` | A plant photo report: user, plant (optional), lat/long, place name, `blur_location`, photo path, Plant.id species + confidence, `status` (pending / confirmed / retake_requested / rejected) | Own; experts see all | Insert own only (then the trigger checks it, see §3). **No update or delete policy**: changes only through `review_sighting`, `resubmit_sighting`, `withdraw_sighting` |
| `expert_reviews` | Each review decision: sighting, expert, decision, confirmed plant, citation, feedback | Experts; and the owner of the sighting | No direct writes; only `review_sighting` inserts |
| `name_variants` | Local names shared by citizens: plant, local name, district, source person, consent, `status` (pending/approved/rejected) | Own; experts. The public sees approved names only through `public_name_variants()` | Insert own (status forced to `pending`). Review via `review_name_variant`, delete via `delete_community_item` |
| `community_claims` | Traditional-use claims: claim text, source person, consent, `label` | Own; experts | Insert own (label forced to `unverified`). Label via `label_claim`, delete via `delete_community_item` |
| `notifications` | Messages to a user (title, message, `is_read`, `pushed_at`) | Own | Update own (only `is_read`), delete own. No insert: only server functions create them |
| `reputation_logs` | History of point changes (delta, reason, action type) | Own | None (written by `add_points`) |
| `gamification_badges` | Badge definitions with `points_threshold` | Everyone | Admin |
| `user_badges` | Which badges a user has earned | Own | None (written by `award_badges`) |

### Private / technical

| Table | Stores | Read | Write |
|---|---|---|---|
| `identify_requests` | One row per Plant.id call (user, time, the suggestions returned). Used for the daily quota and to verify confidence | **Nobody** (RLS on, no policies) | Only `use_identify_quota` and the `identify` Edge Function (service role) |
| `device_tokens` | Firebase push token → user | Own | Delete own. Insert/update only via `register_device_token` (`iteration4_push.sql` ~L5–13) |
| `saved_items` | Bookmarks + personal note (one per user and plant, note ≤ 1000 chars, `updated_at` for sync) | Own | Own (insert/update/delete) |
| `search_history` | Library search terms (1–100 chars) | Own | Insert/delete own |

### Storage buckets

| Bucket | Public? | Policies |
|---|---|---|
| `sighting-photos` | **Private** | Upload only into your own folder (`<your user id>/...`). Read your own folder; experts read all. Delete your own files (`iteration3_backend_hardening.sql` ~L68). The app shows photos with **signed URLs valid for 30 minutes** (`SightingRepository.kt`). |
| `plant-images` | Public (library photos) | Upload/update/delete: admin only |

---

## 3. Server functions (RPCs) and triggers

### Helpers (base schema)

| Function | What it does |
|---|---|
| `is_admin()` / `is_expert_or_admin()` | Look up the caller's `profiles.role`. Return `false` when signed out. Used inside policies and RPCs. |
| `add_points(user, delta, reason, action)` | Adds `delta` to `reputation_points`, writes a `reputation_logs` row, then calls `award_badges`. Not called by the app directly. |
| `award_badges(user)` | Gives every badge whose `points_threshold` the user has reached (`on conflict do nothing`, so no duplicates). |

### Triggers (run automatically)

| Trigger | Table / when | What it does | Defined in |
|---|---|---|---|
| `on_auth_user_created` → `handle_new_user` | `auth.users`, after insert | Creates the profile row | base schema |
| `sightings_before_insert` → `before_sighting_insert` | `sightings`, before insert | (1) Max **10 sightings per user per 24 h**. (2) Photo path must start with the user's own id. (3) Ignores the phone's `api_confidence`; keeps `api_species` only if Plant.id really suggested it to this user in the last day, and copies the confidence from that server record (else species is set to null). (4) Forces `status = 'pending'` and the timestamps | `iteration3_security_hardening.sql` ~L30–59 |
| `sightings_after_insert` → `after_sighting_insert` | `sightings`, after insert | `add_points(+10, 'SIGHTING_SUBMITTED')` | base schema |
| `notify_experts_new_sighting` | `sightings`, after insert | Inserts a "New sighting waiting for review" notification for every expert/admin except the submitter | `iteration4_push.sql` ~L36–52 |
| `name_variants_before_insert`, `community_claims_before_insert` → `before_community_insert` | before insert | Forces a name's `status` to `pending` / a claim's `label` to `unverified`, and `created_at = now()` | `iteration3_security_hardening.sql` ~L5–22 |
| `push_new_notification` | `notifications`, after insert | Calls the `send-push` Edge Function with `{notification_id}` via `pg_net` (async HTTP) | `iteration4_push.sql` ~L56–69 |

### RPCs the app calls

| RPC | Who | Inputs | Checks / behaviour | App uses it for | Defined in |
|---|---|---|---|---|---|
| `review_sighting` | Expert/admin | sighting id, decision, confirmed plant id, feedback, citation id | Caller must be expert; locks the row (`for update`); **cannot review your own sighting**; sighting must be `pending`; decision must be confirmed / retake_requested / rejected; retake/reject **need a reason**; confirm needs a species. Inserts `expert_reviews`, updates the sighting. Confirm → **+50 points** and a notification; retake → notification with the reason; reject → **−10 points** (`SIGHTING_REJECTED`, takes back the submission points) and a notification with the reason | Review screen | base schema |
| `review_name_variant` | Expert/admin | id, `approved`/`rejected` | Not your own submission | Name review | base schema |
| `label_claim` | Expert/admin | id, label `unverified` / `needs_research` / `rejected` | Not your own submission | Claim review | base schema |
| `delete_community_item` | Expert/admin | kind `name`/`claim`, id | Unknown kind or missing id → error | Remove spam / withdrawn consent | `iteration4_must_fixes.sql` ~L31–46 |
| `resubmit_sighting` | Owner | sighting id, new photo path | New path must be in own folder; sighting must be yours and `retake_requested`; sets it back to `pending`; **returns the old photo path** so the app deletes the old file | Retake flow | `iteration3_security_hardening.sql` ~L61–75 |
| `withdraw_sighting` | Owner | sighting id | Only your own **pending** sighting; deletes its linked names and claims, takes back the 10 points (`SIGHTING_WITHDRAWN`), deletes the sighting, returns the photo path | "Withdraw" button | `iteration4_crud.sql` ~L38–52 |
| `use_identify_quota` | Signed in | limit (default 20) | Must be signed in; limit is clamped to **1–20** whatever the caller sends; counts your calls in the last 24 h; raises when used up; else records the call and returns how many are left | Called by the `identify` Edge Function | `iteration3_security_hardening.sql` ~L78–93 |
| `public_sightings` | Everyone | optional plant id | Only `confirmed` sightings of **non-sensitive** plants. Blurred: coordinates rounded to 1 decimal (~11 km), place name hidden. Unblurred: rounded to 3 decimals (~100 m) | Public map | `iteration3_security_hardening.sql` ~L97–110 |
| `public_name_variants` | Everyone | none | Approved names only; `source_person` shown **only if `consent_given`** | Library detail | `iteration4_library.sql` ~L17–25 |
| `my_progress` | Signed in | none | Your points, confirmed and total sighting counts | Badges screen | `iteration3_backend_hardening.sql` ~L72–82 |
| `leaderboard` | Signed in (not anon) | limit, clamped to 1–50 | Citizens only, ranked by **points**, then confirmed sightings. Returns user ids only for **your own row** | Leaderboard | `iteration4_must_fixes.sql` ~L4–14 |
| `set_user_role` | Admin | user id, role | Caller must be admin; **cannot change your own role**; new role must be `citizen` or `expert` (no new admins from the app); target must exist; **an admin's role cannot be changed** in the app | Admin user list | `iteration4_roles.sql` ~L6–18 (replaces the older version in `iteration4_must_fixes.sql` ~L17–28) |
| `delete_plant` | Admin | plant id | Refuses if the plant has sightings, claims or reviews ("mark it as a sample or sensitive instead") | Admin library edit | `iteration4_crud.sql` ~L7–18 |
| `delete_citation` | Admin | citation id | Refuses if a real (non-sample) plant would be left with **no** source | Admin sources | `iteration4_crud.sql` ~L20–35 |
| `export_confirmed_sightings` | Admin | none | Confirmed sightings with species; coordinates rounded to 1 decimal if blurred **or** sensitive | CSV export | base schema |
| `admin_analytics` | Admin | none | One JSON object: counts by status, review queue, review turnaround (avg/median hours to first review), AI-vs-expert agreement (matching scientific name or synonym), top 10 places, active contributors (30 days), reviews per expert, library gaps | Analytics screen | `iteration4_analytics.sql` |
| `register_device_token` / `unregister_device_token` | Signed in | FCM token (20–4096 chars) | Register: insert, or **reassign the token to whoever signed in last** (shared phones). Unregister: delete only your own | Push setup / sign-out | `iteration4_push.sql` ~L16–31 |

Every one of these has `set search_path = ''` (so a user cannot trick it with a look-alike table in another
schema) and `revoke execute ... from anon` where signing in is required. Only `public_sightings` and
`public_name_variants` are open to guests. The trigger functions and `add_points` / `award_badges` cannot be
called through the API at all (`iteration5_advisor_fixes.sql`).

---

## 4. Edge Functions

| Function | What it does | Checks | Defined in |
|---|---|---|---|
| `identify` | Receives a base64 photo (+ optional GPS) from the app, calls **Plant.id v3**, returns up to 5 suggestions, `is_plant` and remaining quota | POST only; calls `use_identify_quota` as the user (fails → HTTP **429**); image required and ≤ 8 MB of base64 (else 400); Plant.id error → 502 (status logged, key never logged). Saves the suggestions into the user's latest `identify_requests` row with the service role so the sighting trigger can verify them. **Demo mode**: with no `PLANT_ID_API_KEY` secret it returns fixed sample suggestions | `functions/identify/index.ts` |
| `plant-id-usage` | Shows admins how many Plant.id credits are left | Calls `is_admin` as the caller; not admin → 403. Returns only counts, never the key | `functions/plant-id-usage/index.ts` |
| `send-push` | Sends one notification row to the user's phones through **Firebase Cloud Messaging (HTTP v1)** | Needs `notification_id`. "Claims" the row by setting `pushed_at` only where it is still null, so each row is pushed **at most once** and calling it directly cannot send new text. Old rows were marked as pushed (`iteration4_push_backlog.sql`). Signs a Google JWT from the `FCM_SERVICE_ACCOUNT` secret; with no secret it does nothing. Deletes tokens FCM reports as unregistered | `functions/send-push/index.ts` |
| `delete-account` | Deletes the caller's account (PDPA right to erasure) | Must be signed in (401 otherwise). Deletes every photo in the user's folder (100 at a time), then deletes the auth user; related rows go with it through `ON DELETE CASCADE` | `functions/delete-account/index.ts` |

---

## 5. Security choices and trade-offs

| Choice | Why | Trade-off |
|---|---|---|
| **Plant.id key only on the server** (`identify` Edge Function, Supabase secret) | A key inside the APK can be extracted and abused | One extra network hop; costs are controlled by the 20/day quota |
| **Server-checked AI confidence** | The phone could otherwise claim "99.9% sure" for anything | Species must exactly match a Plant.id suggestion from the last 24 h, or it is dropped |
| **Blurred locations** | Protects collectors' spots and private land | Map is less precise: ~11 km for blurred, ~100 m for others. Experts/admins still see exact points to verify |
| **Sensitive species hidden** from the public map entirely | Rare or over-harvested plants should not get a treasure map | Public sees fewer points; the export still includes them, rounded |
| **PKCE auth flow** | A password-reset deep link (`nunulo://`) is useless to another app that intercepts it, because it lacks the verifier stored on this phone | Reset must be finished on the same device |
| **Private photo bucket + 30-minute signed URLs** | Photos can show people or homes; only the owner and experts can view them | URLs expire, so the app re-requests them |
| **Own-folder rule** for photos (policy + trigger + `resubmit_sighting`) | Stops a sighting pointing at someone else's photo | none worth noting |
| **Rate limits** (10 sightings/day, 20 identifies/day) | Limits spam and Plant.id cost | A very active genuine user may hit them |
| **Consent for source person** | The person who shared traditional knowledge is named publicly only if they agreed | Some names show without attribution |
| **Text length limits** (`iteration3_security_hardening.sql` ~L129–138) | A 5,000-character display name was accepted before | none |
| **No TRUNCATE for API roles** (~L141) | TRUNCATE ignores RLS | none |
| **Leaderboard hides other users' ids** and needs sign-in | Stops harvesting account ids | none |

### What `tests/pentest.sql` checks

It runs each attack as a signed-out user, a citizen, an expert or an admin (by faking the JWT claims inside
the SQL session), inside a sub-transaction that is **always rolled back**, so no real data changes. Each row
prints the expected result next to the actual one. Groups:

- **Anonymous (A1–A13)**: cannot read sightings, profiles, quota log, photos or unapproved names; cannot
  write the library; leaderboard blocked; public map has ≤ 3 decimals; source person hidden without consent.
- **Citizen (C1–C44)**: cannot make themselves admin or set their points; sees only their own profile,
  sightings, photos, bookmarks and tokens; a sighting inserted as "confirmed" comes back "pending"; names/claims
  forced to pending/unverified; cannot call `review_sighting`, `set_user_role`, export, analytics, delete
  functions; cannot write notifications, points logs or badges; quota capped below 20 even if it asks for a
  million; fake AI confidence becomes null; cannot use another user's photo path; cannot truncate.
- **Expert/admin misuse (E1–E3, X10–X20, R1–R8)**: cannot review their own sighting or a non-pending one;
  cannot withdraw others' sightings; cannot delete a plant in use or leave a plant without a source; cannot
  change own role or create new admins; experts can add plants, sources and look-alikes but cannot delete them
  or change roles.

---

## 5b. What version 2.0.0 added (iteration 6)

Five migration files, all in `supabase/migrations/`, applied in this order.

| File | What it adds |
|---|---|
| `iteration6_gate.sql` | `identify_requests.is_plant` and `outcome` (`identified`, `not_plant`, `unsure`), written by the `identify` function. |
| `iteration6_expert.sql` | Table `expert_profiles` (title, name, qualification, affiliation, specialty, evidence, status, demo flag, verification note). Functions `is_verified_expert()`, `expert_byline()`, `submit_expert_application`, `admin_enter_expert`, `decide_expert_application`, `sign_off_plant`, `public_plant_reviews`. Trigger `guard_plant_review`. The three review functions now require a verified expert. |
| `iteration6_map.sql` | Table `reference_localities` (published records). New `sightings` columns for capture evidence, and latitude/longitude may be empty. Functions `public_reference_localities`, `sighting_review_context`, `resubmit_sighting_photos`, `distance_m`. `review_sighting` takes `p_is_wild`. `public_sightings` returns wild sightings only, with `confirmed_by`. The export gains four columns. |
| `iteration6_review_byline.sql` | `my_sighting_reviews()`: the reviews of the caller's own sightings, with the reviewer's byline. |
| `iteration6_analytics_gate.sql` | `admin_analytics` also counts the gate outcomes (`identify_gate`). |

**How "expert" is decided.** `profiles.role = 'expert'` is not enough. `is_verified_expert()` also needs an
`expert_profiles` row with status `approved`. An admin approves it with `decide_expert_application` and must write
how the credentials were checked. Revoking the row stops the next review at once, even if the role was not changed.

**How a reviewer's name is shown.** Nothing reads `expert_profiles` for display. `expert_byline(user)` returns
"Title Name, Affiliation" for a real expert, or exactly "Demo expert (placeholder account)" when the demo flag is
set. Only other server functions may call it.

**How a sighting reaches the map.** (1) The app records how the photo was taken. (2) `before_sighting_insert`
removes the location when the photo came from the gallery or the location was not read with the photo. (3) The
expert sees both photos and `sighting_review_context` (how many published records the species has, the nearest one
and its distance). (4) `review_sighting(..., p_is_wild)` stores the decision. "Wild" is refused without a captured
location and a surroundings photo, gives +50 points and makes the sighting visible to `public_sightings`.
"Cultivated" confirms the species only: no pin, no points change.

**Published records.** The Edge Function `import-gbif` (admin-only) asks GBIF for preserved specimens in Sabah
with coordinates for each library plant, and upserts them into `reference_localities` by GBIF key, so running it
twice adds nothing. Its rules are in `functions/import-gbif/gbif.ts` with unit tests. The app copies the records
into Room during the library sync, so the map shows them offline.

**The identify gate.** `functions/identify/gate.ts` holds the two thresholds and the decision
(`PLANT_THRESHOLD = 0.5`, `MIN_CONFIDENCE = 0.2`), with unit tests in `gate.test.ts`. A refused photo returns no
suggestions to the app and stores none, so nothing downstream can use them.

## 6. Examiner might ask

- *"The examiners said anyone can upload a location, even from home. What changed?"* The location is no longer
  something the user gives. It is read with the camera photo, a gallery photo has none, and the map only shows
  sightings that an expert confirmed as wild after seeing the surroundings. The map's main layer is now published
  herbarium records, which do not depend on users at all.
- *"Why GBIF and not the localities in your cited papers?"* GBIF gives coordinates for individual specimens with a
  permanent link to each record. The papers give village or district names, which would have to be turned into
  points by hand. That is planned, and the table already has a `source_type` and a `precision` column for it.
- *"Why can an admin not confirm sightings any more?"* Because being in charge of the system is not botanical
  expertise. The admin's job is to check an expert's credentials; the expert's job is to judge the plant.


1. **What if a citizen calls `review_sighting` directly with the API?**
   The first line checks `is_expert_or_admin()` and raises "Only experts can review sightings", so nothing is
   written. Updating `sightings.status` directly also fails, because there is no update policy on that table
   (pentest C7, C11).

2. **What if an expert tries to confirm their own sighting to get +50 points?**
   `review_sighting` compares the sighting's owner with `auth.uid()` and raises "You cannot review your own
   sighting" (pentest E1). The same rule exists for names and claims.

3. **What if the daily identify quota is exceeded?**
   `use_identify_quota` raises "Daily identification limit reached (20)", the `identify` function returns HTTP
   429 and Plant.id is never called, so no credit is spent. The limit is a rolling 24 hours, and a caller who
   passes a bigger limit is clamped to 20 (pentest C20).

4. **What if an admin tries to demote the last admin?**
   This can't happen. `set_user_role` refuses to change any admin's role ("An admin's role cannot be changed in the app")
   and refuses to change your own role, so the number of admins can never drop through the app. An earlier
   version (`iteration4_must_fixes.sql`) only blocked demoting the *last* admin; the stricter rule replaced it.
   New admins can only be created by the project owner in the dashboard.

5. **What if someone sends a sighting with `status = 'confirmed'`?**
   The `before_sighting_insert` trigger overwrites it to `pending` (pentest C5). The same happens to a local name
   sent as "approved" or a claim sent with a label (C9, C10).

6. **What if the phone sends a fake Plant.id confidence?**
   The trigger throws away the sent confidence. It looks for the species in the suggestions that the `identify`
   function stored for this user in the last day. If found, it uses that real probability; if not, species
   and confidence become null (pentest C22).

7. **What if a user submits an 11th sighting in one day?**
   The trigger raises "Daily sighting limit reached (10 per day)" and the insert is cancelled, so no +10 points
   either (the points trigger runs only after a successful insert).

8. **Why `security definer` functions instead of plain RLS?**
   Some actions touch several tables the user must not write directly (review + sighting + points +
   notification). A definer function does it in one transaction with owner rights, after its own permission
   checks. `set search_path = ''` and fully-qualified names stop search-path hijacking.

9. **How do you stop the public seeing exact locations of rare plants?**
   The public map only reads through `public_sightings`, which excludes `is_sensitive` plants and rounds
   coordinates (1 decimal if blurred, 3 otherwise). The `sightings` table itself is readable only by the owner
   and experts.

10. **Why is the Plant.id key not in the app?**
    Anything in an APK can be decompiled. The key is a Supabase secret read only by the `identify` and
    `plant-id-usage` functions; errors are logged with the status code but never the key.

11. **Anyone can call the `send-push` URL. Is that a hole?**
    It only accepts a notification id. It sends the stored title and message, not anything from the caller,
    and only if `pushed_at` is still null, setting it in the same update. So calling it can't send new text or
    repeat a push. Old notifications were pre-marked as pushed.

12. **What if an admin deletes a plant that has sightings?**
    `delete_plant` refuses and suggests marking it sample or sensitive, so confirmed records and reviews are
    never orphaned. `delete_citation` similarly refuses if a real plant would be left with no source.

13. **What happens when a user deletes their account?**
    The `delete-account` function verifies the caller, removes all their photos from storage, then deletes the
    auth user. `ON DELETE CASCADE` removes their profile and linked rows (sightings, names, claims, points,
    notifications, tokens). This supports PDPA erasure requests.

14. **What if a sighting is withdrawn after it was submitted?**
    Only the owner can withdraw it, and only while it is `pending`. The 10 submission points are taken back
    and its names and claims are deleted. The photo path is returned so the app deletes the file too.

15. **What if two experts review the same sighting at the same time?**
    `review_sighting` locks the row with `select ... for update`. The second expert waits, then sees status
    is no longer `pending` and gets "Sighting is not pending", so points are never awarded twice.
