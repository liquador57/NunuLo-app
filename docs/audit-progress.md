# FYP 2 audit progress

## 2026-12-18 freeze (app 2.1.0, branch v2.0.0)

Freeze commit: 639098d "Raise daily sighting limit from 10 to 30"

| Item | Status | Evidence |
|---|---|---|
| Daily sighting limit 30 committed (schema.sql + iteration10 migration) | Done | commit 639098d; live trigger checked (`>= 30`) |
| Pending migrations iteration9, iteration9b, iteration10 | Already applied on live project zxqdmlgxrdqzgdhcjcsx (versions 20261217122424, 20261217122706, 20261217140457). Nothing to apply or drop. | list_migrations |
| Edge functions redeployed | Done: identify v8, import-gbif v3, delete-account v4, plant-id-usage v3, send-push v3 | deploy_edge_function results; verify_jwt kept as before |
| Android unit tests | 198 run, 0 failures | docs/evidence/2026-12-18-freeze/unit-tests-gradle.log |
| Edge function unit tests (gate, GBIF) | 16 run, 16 pass | docs/evidence/2026-12-18-freeze/edge-unit-tests-node.log |
| SQL security tests (pentest*.sql) | OPEN: needs a test citizen account; none exists (only admin and expert test accounts) | - |
| SQL functional test (functional_v2.sql, 100 steps) | OPEN: same reason | - |
| Supabase pausing before 5 Jan | OPEN: project is ACTIVE_HEALTHY now; keep-alive or paid plan needs a decision | - |

Open decisions, from the student:
1. Create a test citizen account on the NunuLo project so the SQL tests can run (creating accounts needs approval).
2. Keep-alive: scheduled ping, or upgrade the plan.
