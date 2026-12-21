# FYP 2 audit progress

## 2026-12-18 freeze (app 2.1.0, branch main)

Freeze commit: 639098d "Raise daily sighting limit from 10 to 30"

| Item | Status | Evidence |
|---|---|---|
| Daily sighting limit 30 committed (schema.sql + iteration10 migration) | Done | commit 639098d; live trigger checked (`>= 30`) |
| Pending migrations iteration9, iteration9b, iteration10 | Already applied on live project zxqdmlgxrdqzgdhcjcsx (versions 20261217122424, 20261217122706, 20261217140457). Nothing to apply or drop. | list_migrations |
| Edge functions redeployed | Done: identify v8, import-gbif v3, delete-account v4, plant-id-usage v3, send-push v3 | deploy_edge_function results; verify_jwt kept as before |
| Android unit tests | 198 run, 0 failures | docs/evidence/2026-12-18-freeze/unit-tests-gradle.log, unit-tests-counts.txt |
| Edge function unit tests (gate, GBIF) | 16 run, 16 pass | docs/evidence/2026-12-18-freeze/edge-unit-tests-node.log |
| SQL security tests (pentest*.sql) | Done: all cases as expected, including M4/M4b | docs/evidence/2026-12-18-freeze/sql-tests-summary.md, raw/ |
| SQL functional test (functional_v2.sql, 100 steps) | Done: clean run 100 of 100 (S36 rewritten) | sql-tests-summary.md, raw/ |
| Supabase pausing before 5 Jan | Done: GitHub Actions keep-alive every 3 days (commit 0265ae5), test run succeeded. Check the Actions tab before 5 Jan | .github/workflows/supabase-keepalive.yml |

Settled: test citizen account created (delete before the viva); keep-alive runs through GitHub Actions.

Closed: first scheduled keep-alive run succeeded on 19 Dec 2026 (run 50466996774).

## Expert session (checked 2026-12-18)

- Invitations emailed 17 Dec from the student Gmail to Dr Andy, Dr Liew, Dr Walter and Dr Mandy. No reply seen there as of 18 Dec.
- Invitation to Dr Mandy resent from UMS Outlook on 18 Dec (poster attached, no consent form).
- Follow-up with consent form drafted: FYP/Consent/Expert-follow-up-email.md. Not sent.
- Still open: send follow-up, book the session, signed consent, reviews, library sign-off, expert UAT, turnaround.
- Update 18 Dec, evening: Dr Mandy agreed to meet online (Sun 20 Dec, time not yet chosen). Email with consent form and graphic guide sent by the student; awaiting reply. Her expert account (mandym@nunulo.app) is created and approved; sign-in not yet tested.

## Evidence collection (18 Dec, session "FYP2 Audit 3")

| Item | Status | Where |
|---|---|---|
| APK size and cold start | Done (emulator only) | docs/evidence/2026-12-18-perf/ |
| Screenshots 2.1.0 | Guest only (home, library, profile, scan, map, me, sign-in). Citizen, expert, admin and consent screens not taken | FYP/screenshots-v2.1.0/guest/ |
| Plant.id pilot | Photo pack and blank sheet ready; needs species labels and runs | FYP/Pilot/ |
| Non-plant gate tests | Blank sheet ready; needs 10 photos and runs | FYP/Pilot/ |
| UAT and SUS | Pack updated to 2.1.0 (old copy in UAT/old/); no sessions held, no consent signed | FYP/UAT/ |

Update, 18 Dec 21:25: Plant.id pilot run on the emulator (20 photos, citizen test account). 12 named, 7 'AI is not sure', 1 could not identify; all 20 passed the plant check. Only P08 has a verified label (UMS name sign: Artocarpus odoratissimus; Plant.id gave A. altilis, not in top five). 19 labels still to verify. Timings not recorded. Results: FYP/Pilot/pilot-results-filled.csv and Pilot/raw/.

Update, 18 Dec 21:32: non-plant gate tests run on the emulator (test citizen 3): 10 of 10 rejected as not a plant, no species shown, is_plant 0.0001 to 0.048. Results: FYP/Pilot/gate-results.csv.

Update, 18 Dec late: Sunday session plan rewritten (FYP/Consent/Sunday-session-checklist.md) with blank naming sheet FYP/Pilot/expert-names.csv. Open: whether Dr Mandy takes part in UAT.

## 2026-12-22 release 2.1.1

Fixes photos lost on a nearly full phone. Android unit tests: 203 run, 0 failures (the freeze had 198). Evidence: docs/evidence/2026-12-22-v2.1.1/. The 18 Dec freeze above stays as the record of that date.
