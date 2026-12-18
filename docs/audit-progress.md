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

Still open: see a scheduled keep-alive run succeed (first due 19 Dec 2026).

## Expert session (checked 2026-12-18)

- Invitations emailed 17 Dec from the student Gmail to Dr Andy, Dr Liew, Dr Walter and Dr Mandy. No reply seen there as of 18 Dec.
- Invitation to Dr Mandy resent from UMS Outlook on 18 Dec (poster attached, no consent form).
- Follow-up with consent form drafted: FYP/Consent/Expert-follow-up-email.md. Not sent.
- Still open: send follow-up, book the session, signed consent, reviews, library sign-off, expert UAT, turnaround.
