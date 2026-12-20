# Frozen numbers, app 2.1.0 (18 Dec 2026)

Take every figure from this list. Each comes from the file named beside it, in this folder.

| Figure | Number | Source |
|---|---|---|
| Android unit tests | 198 run, 0 failures, 0 errors, 0 skipped | unit-tests-counts.txt |
| Edge function unit tests | 16 run, 16 passed | edge-unit-tests-node.log |
| Functional test steps | 100 of 100 passed | raw/functional-final.json |
| SQL security cases | 118 (86 + 16 + 16), none failed | raw/pentest*.json |
| of which had data to check | 116 (A10 and A12 returned null) | raw/pentest.json |
| Daily sighting limit | 30 per day | raw/s36-limit-probe.json |
| Edge functions deployed | 5 | deploy-state.txt |

Notes
- M4 and M4b count from raw/pentest-v2-map-m4-rerun.json, not from their empty first run in raw/pentest-v2-map.json.
- functional-run1.json and functional-run2.json are earlier runs with faults in the test file. Do not quote them.
