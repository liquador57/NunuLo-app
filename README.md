# NunuLo (Android)

A cited, offline field guide to Sabah's medicinal plants, with community sightings checked by experts.
Final Year Project, Universiti Malaysia Sabah.

## Stack
- Kotlin, Jetpack Compose, MVVM (Android Studio, AGP 9.1, Gradle 9.3)
- Room (SQLite): offline copy of the verified library
- Supabase: Auth, Postgres database (with row-level security), photo storage
- Retrofit: Plant.id v3 identification API
- Google Play Services Location: GPS for sightings

## Setup
1. Open this folder in Android Studio.
2. `local.properties` (not in Git) holds:
   - `SUPABASE_URL`, `SUPABASE_KEY` (the publishable client key)
   - `PLANT_ID_API_KEY` (paste your own key from https://plant.id). If blank, identification runs in **demo mode** with a fixed example result.
3. Run on a phone or an emulator with at least 4 GB RAM.

## Project layout
```
app/src/main/java/my/ums/nunulo/
  AppContainer.kt          shared objects (Supabase, Room, repositories)
  data/remote/             Supabase DTOs, Plant.id Retrofit service
  data/local/              Room entities, DAO, database
  data/repository/         Library sync + matching, auth, identification, location, consent
  ui/                      Compose screens + ViewModels (onboarding, auth, home, library, identify, me)
```

## Backend (Supabase project "NunuLo", region ap-southeast-1)
- Library tables: `verified_plants`, `source_citations`, `plant_citations`, `look_alikes` (public read, admin write)
- Community: `sightings`, `name_variants`, `community_claims`, `expert_reviews`
- Gamification: `profiles.reputation_points`, `reputation_logs`, `gamification_badges`, `user_badges`
- Workspace: `saved_items`, `search_history`, `notifications`
- Server functions: `review_sighting`, `resubmit_sighting`, `review_name_variant`, `label_claim`, `set_user_role`,
  `public_sightings` (blurred map data), `export_confirmed_sightings` (admin), `leaderboard`
- Storage buckets: `sighting-photos` (private, per-user folders), `plant-images` (public)
- Points rules live in the database: +10 when a sighting is submitted (max 10 per day), +50 when an expert confirms it.

The 5 plants currently in the library are **sample rows** (`is_sample = true`). Replace them with cited entries.

## Iterations
1. **Done:** consent, sign-in with roles from the database, offline library + search, plant profile with warnings, look-alikes and citations, camera/gallery + GPS, Plant.id, library matching and "not documented" result.
2. Next: submitting sightings (with the offline queue), name variants and claims, expert queue and review, retake/reject with reasons, notifications, admin library editing.
3. Later: map, badges and leaderboard screens, CSV/JSON export, polish.
