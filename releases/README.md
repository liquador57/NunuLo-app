# NunuLo APKs

Signed release builds of the NunuLo Android app (install on Android 8.0 or newer).

| File | Git tag | Contents |
|---|---|---|
| `NunuLo-v1.0.0.apk` | `v1.0.0` | Iterations 1–3: offline cited library, Plant.id identification, sightings, expert review, map, badges, export |
| `NunuLo-v1.0.1.apk` | `v1.0.1` | Security fixes after the penetration test |
| `NunuLo-v1.1.0.apk` | `v1.1.0` | Iteration 4: full CRUD, Personal Workspace, library filters and local names, admin analytics, push notifications |
| `NunuLo-v1.1.1.apk` | `v1.1.1` | Fixes from the verification run: no duplicate sightings on retry, stays signed in offline, leaderboard by points, last-admin guard, library download retries, delete for local names and claims |
| `NunuLo-v1.1.2.apk` | `v1.1.2` | Sign-up confirmation emails return to the app (nunulo://auth) |
| `NunuLo-v1.1.3.apk` | `v1.1.3` | Role rules: only admins move other users between citizen and expert (never their own role or another admin's); experts add and edit plants, sources and look-alikes but cannot delete them or change roles |
| `NunuLo-v1.2.0.apk` | `v1.2.0` | Readability release: same behaviour, simpler and commented code, code guide and backend guide |
| `NunuLo-v2.0.0.apk` | `v2.0.0` | The examiners' four points: a photo that is not a plant returns no species; only a credentialed expert reviews (admins cannot); the map shows published herbarium records and expert-confirmed wild sightings; every screen rebuilt on Nielsen's heuristics |
| `NunuLo-v2.1.0.apk` | `v2.1.0` | UI revamp: rainforest look with leaf-tip shapes, bundled Fraunces and Inter fonts, plant-name setting (English by default; traditional, scientific or Malay), crops centred on the plant, subtle interaction animations; faster, smaller app; reported locations; optional traditional-use step |

Each newer version installs over the older one (same signing key).
