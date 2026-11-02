# NunuLo security assessment (penetration test)

**Date:** 28 October 2026 · **Scope:** Android app (v1.0.0 source), Supabase project `zxqdmlgxrdqzgdhcjcsx`
(database, row-level security, RPC functions, storage, edge functions `identify`, `delete-account`,
`plant-id-usage`), and Supabase Auth settings. Tested by the project developer on their own system.

## Method

1. **Configuration review:** every RLS policy, table/column grant, SECURITY DEFINER function, trigger,
   storage bucket and policy, edge function, the Android manifest, build config and data handling code.
2. **Attack simulation in the database:** `supabase/tests/pentest.sql` runs 39 attacks as a signed-out
   user (anon), a citizen and an expert/admin. Each attack runs inside a sub-transaction that is always
   rolled back, so no real data is changed. The script prints *expected* vs *actual* for each case and
   can be re-run at any time (e.g. in the viva).
3. **Black-box probes against the live API** (REST, RPC, storage, edge functions, auth settings) using
   only the public key that ships inside the app, plus missing, malformed and unsigned (`alg: none`) tokens.
4. **Supabase security advisor** before and after the fixes.

## Findings and fixes

| # | Finding | Severity | Evidence (before) | Fix | After |
|---|---------|----------|-------------------|-----|-------|
| 1 | A citizen could submit a local plant name with `status = 'approved'`, so it would appear publicly **without expert review** | **High** | C9 → `approved` | Insert trigger forces `pending` | C9 → `pending` |
| 2 | A citizen could set the label on their own community claim (e.g. `needs_research`) | Medium | C10 → `needs_research` | Same trigger forces `unverified` | C10 → `unverified` |
| 3 | The Plant.id confidence on a sighting was whatever the phone sent, so an expert could be misled by a forged "99%" | Medium | C22 → `1.00` stored | `identify` now records Plant.id's suggestions server-side; the insert trigger keeps a confidence only if it matches one of the user's real identifications (last 24 h) | C22 → `null`; a real one is kept (99.12%) |
| 4 | A sighting (or a retake) could reference **another user's photo path** | Medium | C23 → inserted | Trigger and `resubmit_sighting` require the photo to be in the caller's own folder | C23, C26 → blocked |
| 5 | The **exact GPS point** (6 decimal places, ~10 cm) of unblurred sightings was readable by anyone without signing in; blurred sightings still exposed their place name | Medium (privacy) | anon `public_sightings` returned 6 decimals | Public map rounds unblurred points to 3 decimals (~100 m) and hides the place name of blurred ones; exact points remain visible only to experts/admins | A10 → 3 decimals |
| 6 | "Blur my location" was **off by default** | Medium (privacy by default) | code review | Default is now on | — |
| 7 | Leaderboard callable without signing in and returned every user's internal account id | Low | A7 → visible | Signed-in only; only your own id is returned | A7 blocked, C25 → 0 |
| 8 | Daily identification limit was a client-supplied parameter (table could be flooded) | Low | C20 → `999996` | Server caps the limit at 20 | C20 → `16` |
| 9 | No length limits on free text (a 5,000-character display name was accepted) | Low | C21 → changed | CHECK constraints on names, claims, feedback, place names, paths | C21 → blocked |
| 10 | API roles held `TRUNCATE` (bypasses row-level security; not reachable through the REST API, but unnecessary) | Low | grants | Revoked | C27 → blocked |
| 11 | App data (sign-in tokens, queued sightings) included in Android cloud backup / device transfer | Medium | `allowBackup="true"` | Backup disabled and data-extraction rules exclude everything | — |
| 12 | Password-reset links used the implicit flow: tokens in a `nunulo://` link could be read by any other app that registers the same scheme | Medium | `FlowType.IMPLICIT` | Switched to **PKCE**: the link carries a one-time code that only this install can exchange | — |
| 13 | A sighting queued offline by one account would be uploaded under **whoever signs in next** on that phone | Medium | code review | Queue rows store the owner; uploads only run for the matching account (Room migration 4→5 keeps existing queue) | — |
| 14 | Guests could call the role helpers `is_admin()` / `is_expert_or_admin()`, and anyone could call the two trigger functions (push and expert alert) through `/rest/v1/rpc` (security advisor, 30 Oct 2026) | Low | A8 → `false` (callable) | Revoked from guests; trigger functions revoked from everyone (triggers need no grant) | A8, A14, C45, C46 → blocked |
| 15 | `device_tokens`, added after fix 10, gave API roles `TRUNCATE` again | Low | grants | Revoked | — |
| 14 | App enforced 6-character passwords | Low | code review | App now requires 8 characters (set the same on the server, below) | — |

## What held up (no change needed)

- Row-level security is enabled on all 16 tables. Anonymous users see no sightings, profiles, quotas,
  photos or pending names (A1–A6, A9). Write attempts on the library are rejected (A3, A4, C19).
- Citizens cannot change their role or points (C1, C2: column-level grants), see other users' data
  (C3, C4, C15), mark their own sighting confirmed (C5, forced to `pending`), act as another user (C6),
  forge notifications, points or badges (C16–C18), or call expert/admin functions (C11–C13).
- Experts cannot review their own sightings; reviews only apply to `pending` sightings (E2).
- Storage: sighting photos are private, uploads are restricted to your own folder (C14), 5 MB and
  image types only. Unauthenticated list/download returns nothing.
- Edge functions reject missing, malformed and unsigned (`alg: none`) tokens; `plant-id-usage` is
  admin-only; the Plant.id key never leaves the server and is not in the APK.
- The OpenAPI schema is not exposed to the public key. Email confirmation is required for sign-up.
- Photos are re-encoded before upload, which strips EXIF metadata (including the phone's GPS tag).
- All SECURITY DEFINER functions pin `search_path = ''` (prevents search-path hijacking).

## Retest of 2 November 2026

The full results are in `verification/07-pentest-2026-11-02.md` in the FYP folder. Fixed and retested the same day
(`iteration5_pentest_fixes.sql`, `iteration5_move_pg_net.sql`): local names and claims are capped at 10 per user per
24 hours, a rejected sighting loses its +10 points, and `pg_net` moved out of the public schema.

## Accepted / remaining items

| Item | Why it remains | Action |
|------|----------------|--------|
| **Leaked-password protection is off** | Supabase offers the HaveIBeenPwned check only on the paid Pro plan; the project is on the free plan | Accepted risk (Low). Passwords still need the minimum length set in Auth |
| `nunulo://auth/reset` must be an allowed redirect | Dashboard-only setting | **You:** Authentication → URL Configuration → add `nunulo://auth/**` |
| Advisor: `is_admin` / `is_expert_or_admin` callable by anon | No guest policy uses them any more | **Fixed 30 Oct 2026** (finding 14) |
| Advisor: signed-in users can execute SECURITY DEFINER RPCs | Intentional API; each function checks the caller's role and ownership itself (tested C11–C13, C26, E2) | Accepted |
| Advisor: `identify_requests` has RLS but no policies | Intentional: only server code may read or write it | Accepted |
| Release build is not minified/obfuscated | Obfuscation is not a security control here (no secrets in the APK); enabling R8 needs keep rules for Ktor/serialization | Optional |
| Session tokens stored in normal app storage | Android app sandbox protects it; backup now disabled. Encrypted storage would add defence in depth | Optional |
| No certificate pinning | Standard Android TLS validation is used; pinning adds operational risk for a student project | Optional |
| Test data: sightings 6 and 7 are confirmed but have no species; one orphan photo from testing in storage | Data clean-up, not a vulnerability | Clean up before the viva |

## Questions a lecturer may ask, and the answers

- *"Can a user cheat the points system?"* No. Points and badges are written only by database
  triggers/functions; direct writes are blocked (C2, C17, C18). Daily caps: 10 sightings, 20 IDs.
- *"Can the AI confidence be faked?"* Not any more (finding 3): the database only accepts the value
  Plant.id actually returned to that user.
- *"What stops someone finding where rare plants grow?"* Sensitive species never appear on the public map
  or in exports at full precision; blurring is on by default; public points are limited to ~100 m.
- *"Where is the API key?"* Only in Supabase secrets, used by the `identify` edge function.
- *"How does a user exercise PDPA rights?"* In-app account deletion removes the account, photos and
  (by cascade) all personal rows.
- *"How did you test security?"* This report plus `supabase/tests/pentest.sql` (repeatable, non-destructive).
