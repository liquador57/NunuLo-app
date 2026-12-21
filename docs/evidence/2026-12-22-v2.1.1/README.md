# Version 2.1.1 (22 Dec 2026)

Changes to the app since the 18 Dec freeze:

- Photos are kept in a private drafts folder instead of the cache, so a nearly full phone no longer loses them
  before a sighting is sent (commit 5dc12c1).
- The expert review queue shows the sighting photos and loads them in parallel (commits fc2f36c and 5fc9a29).

| Figure | Number | Source |
|---|---|---|
| App version | 2.1.1 (versionCode 11) | app/build.gradle.kts |
| Android unit tests | 203 run, 0 failures, 0 errors, 0 skipped | unit-tests-counts.txt |

The 5 tests added since the freeze (198 to 203) are in DraftPhotosTest. The edge function, SQL and functional tests
were not run again. For those, use `../2026-12-18-freeze/NUMBERS.md`.

Emulator check: with the phone offline and a sighting filled in from camera photos, Android's storage clean-up was
forced (`pm trim-caches`) before Send. The sighting saved. The gallery and retake paths use the same folder but were
not checked this way.
