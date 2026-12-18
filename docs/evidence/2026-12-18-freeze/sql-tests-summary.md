# SQL tests on the live NunuLo project, 18 Dec 2026

Run as postgres through the database tool. Every case runs inside a sub-transaction that is rolled back.
Test citizen: citizen-test@nunulo.test (created 18 Dec 2026). Admin: admin@nunulo.test. Expert: the student's own expert account.

## Functional (supabase/tests/functional_v2.sql): 100 steps, 97 pass, 3 fail
- S33 and L12: expected value was a stale placeholder (3c6ff016). The app returned the correct value (citizen id/TEST.jpg). Expectation fixed in the repo file.
- S36 (daily limit): failed as written. Its 12 inserts run in one statement, and the trigger counts at statement start, so the limit is never reached. Not an app fault. The probe below confirms the live limit.

## Limit probe (live)
Inserting one sighting at a time for one citizen, in a rolled-back block, stops at "Daily sighting limit reached (30 per day)". Live limit is 30.

## Penetration tests
- pentest.sql: every attack returned its expected outcome. Notes: A10 and A12 returned null (no public data to check); C20 returned 19 (capped below 20).
- pentest_v2_expert.sql: 16 of 16 as expected (an earlier note here said 17; the file has 16 cases).
- pentest_v2_map.sql: 14 of 16 as expected. M4 and M4b found no pending sighting without a surroundings photo, so they tested nothing. Re-run once such a sighting exists.

## Open
- M4 and M4b: closed, see the last section.
- Functional re-run: done, see the last sections.

## Re-run of functional_v2.sql after the expectation fix (18 Dec 2026, same session)
99 of 100 steps pass. The only failure is S36 (daily limit), which cannot test the limit as written; see above. S33 and L12 now pass.

## S36 rewritten and run on its own (18 Dec 2026)
S36 now calls pg_temp.limit_probe(), which inserts one sighting per statement. Live result: "ERROR Daily sighting limit reached (30 per day)". Step passes.
Combined with the earlier full run (99 of 100, S36 the only failure): 100 of 100 steps are now accounted for. The full file has not been re-run as one piece since the S36 change.

## Clean run of functional_v2.sql (18 Dec 2026, final)
All 100 steps pass in one run on the live project, with S36 rewritten. Output: 100 rows, ok = true for every row. Test citizen account: citizen-test@nunulo.test.

## M4 and M4b (18 Dec 2026)
Both cases now create their own data: a setup step removes the surroundings photo from one pending sighting, inside the rolled-back block.
- M4: BLOCKED, "This sighting cannot be confirmed as wild: it has no captured location or no surroundings photo". As expected.
- M4b: CHANGED 1 (species-only confirmation allowed). As expected.
With the earlier 14 cases, all 16 cases of pentest_v2_map.sql have matched expectations (M4 and M4b run on their own). Live data checked afterwards: unchanged.

## Raw outputs
The result rows of each run are in raw/*.json, copied from the tool log of the session that ran them. Security cases: 86 + 16 + 16 = 118. In pentest-v2-map.json, M4 and M4b are the old empty runs; their real results are in pentest-v2-map-m4-rerun.json. functional-run1 and run2 are the earlier runs with the test-file faults; functional-final is the clean one.
