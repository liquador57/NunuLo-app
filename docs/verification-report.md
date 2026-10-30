# NunuLo verification report

- **Date:** 27 October 2026
- **Tester:** app-verifier agent
- **Build:** `./gradlew.bat :app:assembleDebug` **passed** (exit 0, no errors)
- **Device:** Android emulator `Medium_Phone` (emulator-5554), debug build already installed, signed in as the test admin/expert account "Dr Botani (test expert)"
- **Backend:** Supabase project `zxqdmlgxrdqzgdhcjcsx` (read-only SQL, advisors, edge-function list, edge logs)
- **Checklist:** `docs/features.md`
- **Screenshots:** saved as `v_*.png` in the session scratchpad
  (`C:\Users\USER\AppData\Local\Temp\claude\C--Users-USER-Documents-Claude-FYP\fbec56fd-230d-457e-8733-e54f4b4ce9ec\scratchpad\`)

## Scope limits (read first)

- **Only the admin/expert account was used.** I did not sign out or sign in. Signing out would have left the
  emulator signed out unless I typed account passwords into the app, which I chose not to do. So the guest and
  citizen roles, sign-up, sign-in, sign-out and the password-reset screen were **not tested** on the device.
- **No Plant.id identification was spent.** The emulator has no plant photo (`/sdcard/DCIM`, `Pictures`,
  `Download` are empty), so online identification was not tested. The offline path was tested instead. The edge logs
  show no `identify` call during this session.
- There were no pending citizen sightings, local names or unlabelled claims, so the expert confirm / retake / reject
  actions, the name approval and the claim labelling could not be tried in the UI.

## Results

### Backend

| Check | Result | Evidence |
|---|---|---|
| RLS on every public table | Pass | `pg_class.relrowsecurity` true on all 16 public tables |
| Library has plants | Pass | 24 plants in `verified_plants`, 0 sample, 0 sensitive |
| Every non-sample plant has at least one citation | Pass | 0 uncited non-sample plants |
| Photo credit wherever there is a photo | Pass | 19 plants with `primary_image_url`, 0 without `image_credit` |
| `public_sightings` hides sensitive species and rounds blurred points | Pass | Function body: `where s.status='confirmed' and not p.is_sensitive`, `round(lat,1)` when `blur_location` |
| RPCs exist: `use_identify_quota`, `resubmit_sighting`, `my_progress`, `export_confirmed_sightings`, `set_user_role`, `is_admin` | Pass | all found in `pg_proc` (plus `review_sighting`, `leaderboard`, `public_sightings`) |
| `export_confirmed_sightings` is admin-only | Pass | Called from SQL editor (not admin): `ERROR: Only admins can export data` |
| `review_sighting` rules (role, self-review, pending only, reason, species required) | Pass (code read) | Function body checked; not exercised in UI |
| Edge functions `identify`, `delete-account`, `plant-id-usage` deployed and active | Pass | `identify` v4, `delete-account` v2, `plant-id-usage` v1, all ACTIVE, `verify_jwt: true` |
| `plant-id-usage` called from the app | Pass | Edge logs: three `POST 200 /functions/v1/plant-id-usage` today |
| Security advisors | Warnings (see below) | `get_advisors security` |
| Performance advisors | Info/Warn only | `get_advisors performance` |

**Security advisor findings**
- WARN: `anon` can execute SECURITY DEFINER functions `is_admin`, `is_expert_or_admin`, `leaderboard`,
  `public_sightings`. The last two are meant to be public (map and leaderboard); `is_admin`/`is_expert_or_admin`
  only return false for anon, so low risk.
- WARN: `authenticated` can execute 12 SECURITY DEFINER functions (all the app RPCs). Each one that needs a role
  checks it inside (e.g. export raised "Only admins can export data"), so this is expected.
- WARN: Leaked password protection (HaveIBeenPwned) is disabled in Supabase Auth.
- INFO: `identify_requests` has RLS on but no policies (only the server function writes it, so this is fine).

**Performance advisor findings**
- INFO: 5 unused indexes (`plant_citations_citation_id_idx`, `name_variants_sighting_id_idx`,
  `community_claims_sighting_id_idx`, `expert_reviews_citation_id_idx`, `user_badges_badge_id_idx`). Expected on a
  small test database.
- WARN: multiple permissive SELECT policies (admin + read) on `gamification_badges`, `look_alikes`,
  `plant_citations`, `source_citations`, `verified_plants`. Small cost only.

### On the emulator (admin/expert account)

| Feature | Result | Evidence |
|---|---|---|
| Home screen | Pass | `v_home_offline`: greeting, "Library available offline · 24 plants", Identify card, library and map shortcuts |
| Library list and "Cited" labels | Pass | `v_library`: "Works offline · 24 plants shown", each row "… · Cited" |
| Search by use ("fever") | Pass | `v_search_fever`: 2 plants (Paka, Piasau) |
| Search by scientific name ("morinda") and Malay name ("mengkudu") | Pass | both return Bingkudu |
| Search with no match ("zzzz") | Pass (minor issue) | `v_search_none`: "0 plants shown", no empty-state message (bug 4) |
| Plant profile: photo, credit, names, family, category, part used, preparation, used for, Safety box with "Not medical advice", sources | Pass | `v_profile_top`, `v_profile_bottom` (Bingkudu) |
| Plant profile: look-alikes | Not tested | `look_alikes` table is empty, so no profile shows any |
| Offline library and profile | Pass | Wi-Fi and data turned off: library lists 24 plants, profile text and cached photo show (`v_profile_offline`) |
| Sync library now | Pass | Tapped online, "24 plants saved on this phone." remains, no error (`v_sync`) |
| Map with confirmed sightings, pin tap, plant link | Pass | `v_map`, `v_map_tap`: 1 pin near Kota Kinabalu, popup "Misai kucing · confirmed 2026-10-27 · View plant profile" |
| Map blurred circle | Not tested | the only blurred confirmed sighting (id 6) has no plant id, so it is not on the map (bug 1) |
| Map offline notice | Pass | `v_map_offline`: "You are offline. The map needs internet…" |
| Scan screen | Pass | `v_scan`: Take a photo / Choose from gallery / offline note |
| Identify online (Plant.id) | Not tested | no plant photo on the emulator; no credits spent |
| Identify offline fallback | Pass | Offline, camera photo → "You are offline" with "Save sighting without ID (+10 pts)", "Find it in the library", "Try again" (`v_identify_offline`) |
| Location permission prompt | Pass | Android prompt appeared on "Take a photo"; "Only this time" chosen; GPS shown on the log screen |
| Log a sighting form | Pass | `v_log_sighting`: GPS 5.7171°, 116.4022°, blur switch, district, "Who shared this knowledge?", consent tick, "Unverified claim" field |
| Consent required when a person is named | Pass | Named a person without ticking: "Tick the box to confirm the person agreed to share this." (`v_consent_required`) |
| Offline queue ("saved on your phone first") | Pass | After submit while offline: "1 waiting to upload" (`v_submitted_offline`) |
| Automatic upload when back online | Pass | Network restored → row `sightings.id = 12` appeared: status pending, `blur_location = true`, photo path set, location "TEST-verifier-sighting" |
| +10 points on submission and "First Sighting" badge | Pass | Me shows Points 10; Progress shows "First Sighting · Earned 2026-10-27", "0 confirmed of 1 sighting" (`v_progress_after`) |
| My sightings (online) | Pass | Test sighting listed as "Not identified yet · Waiting for an expert · Pending" |
| My sightings (offline, nothing cached) | Pass (minor issue) | Shows the queue plus "Could not load your sightings. Check your internet connection." (bug 5) |
| Expert queue hides own submission | Pass | `v_queue_selffilter`: "0 sightings…", "You cannot review your own submissions." while own sighting 12 was pending |
| Expert queue tabs and counts | Pass | Sightings / Local names / Claims, all 0 (the one claim is already labelled `needs_research`, so 0 is correct) |
| Expert confirm / retake / reject, local name approval, claim labels | Not tested | nothing pending from another user |
| Notifications (admin) | Pass | "No notifications yet." (none exist for this account) |
| Badges and leaderboard | Pass | `v_progress_admin`: 4 badges with thresholds; Top contributors "Aisyah (test citizen) · 3 confirmed · 210 pts" |
| Admin: Plant.id credits card | Pass | "96 credits left of 100 · 4 used" on Library, User roles and Export tabs (`v_admin_library`, `v_admin_roles`, `v_admin_export`) |
| Admin: library list and edit form | Pass | `v_plant_edit`, `v_plant_edit_bottom`, `v_plant_edit_end`: all fields, sensitive/sample ticks, linked sources, add source, add look-alike, Save/Cancel. Cancelled without saving. |
| Admin: add-plant validation | Pass | Empty form → "Enter the Kadazan-Dusun (local) name." (`v_addplant_validation`). Nothing saved. |
| Admin: user roles list | Pass | `v_admin_roles`: both profiles with points and Citizen/Expert/Admin buttons. Roles not changed. |
| Admin: export CSV | Pass (data issue) | Share sheet opened with `nunulo_confirmed_sightings_2026-10-27.csv`; file has the right columns and no names/emails, but only 1 row; app says "Exported 1 confirmed sighting." (bug 1) |
| Admin: export JSON | Not tested | CSV path tested only |
| Me screen | Pass | Name, role Admin, points, links, Sign out, Delete account, Offline library, "Not medical advice", version |
| Delete-account dialog | Pass | Opened: "Delete your account?… It cannot be undone." with Cancel / Delete everything. **Cancel** pressed. |
| App stability | Pass | No entries in the crash log buffer; app stayed in the foreground throughout |

### Not tested (guest and citizen)

| Feature | Reason |
|---|---|
| First-launch consent screen | Already accepted on this emulator; would need a reinstall or data wipe |
| Sign up, sign in, sign out, forgot password / reset screen | Would need signing out and typing passwords; not done |
| Guest view of library/map, guest blocked from Scan | Needs sign-out |
| Citizen: retake photo / `resubmit_sighting` | No citizen sighting in "retake requested"; citizen not signed in |
| Citizen notifications | Citizen not signed in (7 notification rows exist in the database) |
| Daily caps (20 identifications, 10 sightings) | Not exercised, to avoid spending credits and creating data |

## Bugs (ranked)

1. **Two confirmed sightings have no species, so they are missing from the map and the export (Medium, data).**
   `sightings` 6 (Tambunan, blurred) and 7 (Ranau) are `status = confirmed` with `plant_id = null`; their
   `expert_reviews` rows also have `confirmed_plant_id = null`. They were confirmed before `review_sighting` began
   requiring a species. Effect: the leaderboard says Aisyah has **3 confirmed**, but the map says
   "1 expert-confirmed sighting" and the export says "Exported 1 confirmed sighting." It also means no blurred
   circle can be shown on the map.
   *Steps:* open Map → "1 expert-confirmed sighting"; Admin → Export → Export CSV → 1 row; Me → Badges → "3 confirmed".
   *Fix idea:* set the species on sightings 6 and 7 (or set them back to pending so an expert re-confirms them).
   *Resolved 30 Oct 2026:* no species could be set honestly (Plant.id said *Etlingera coccinea*, which is not in
   the library, and the expert never chose one), so both were deleted as early test data. Their reviews,
   notifications, linked claim and points were removed too (Aisyah 220 → 100 points, still 2 badges). The map,
   the export and the leaderboard now all show 1 confirmed sighting.
2. **Leaked password protection is off in Supabase Auth (Low, security config).** Reported by the security advisor.
   *30 Oct 2026:* accepted risk; the feature needs the paid Supabase Pro plan.
3. **SECURITY DEFINER functions callable by `anon` (Low).** `is_admin` and `is_expert_or_admin` do not need to be
   public. The rest are intended or check roles inside.
   *Fixed 30 Oct 2026* in `iteration5_advisor_fixes.sql` (pentest A8, A14 now blocked).
4. **Library search shows no message when nothing matches (Low, UX).** Searching "zzzz" leaves an empty list with only
   "Works offline · 0 plants shown".
5. **My sightings offline with no cache shows a connection error (Low, UX).** Offline on an account that has never
   loaded the list, the screen shows "1 waiting to upload" and also "Could not load your sightings". The queued item
   itself is not listed. This is consistent with the design (the cache is only the last downloaded list).

## Test data created

- **Sighting `id = 12`**, location "TEST-verifier-sighting", by the admin test account (offline path, no species).
  **Deleted** after testing (`delete from sightings where id = 12`).
- **Left behind (could not be undone with read-only access):**
  - Photo `e634f4fb-…/sighting_1793110570326.jpg` in the private `sighting-photos` bucket.
  - The admin test account now has **10 points**, a `reputation_logs` row and the **First Sighting** badge.
- No roles, plants, citations or accounts were changed. The share sheet was closed without sharing.
- Wi-Fi and mobile data were turned off for the offline tests and turned back on afterwards.
