# NunuLo code guide

This guide explains how the app's code fits together, why it is written the way it is, and what happens when inputs
change. Use it to find any part of the code quickly and to prepare for code questions in the FYP2 evaluation.
The backend (database rules, server functions) is covered separately in [backend-guide.md](backend-guide.md).

---

## 1. The big picture

NunuLo uses **MVVM** (Model–View–ViewModel), the pattern Google recommends for Android apps:

```
 Screen (Compose)  ──calls──▶  ViewModel  ──calls──▶  Repository  ──▶  Room (phone)  /  Supabase (server)
      ▲                           │
      └──── observes StateFlow ───┘
```

| Layer | Folder | Job | Example |
|---|---|---|---|
| **View** | `ui/<feature>/…Screen.kt` | Draws the screen and forwards taps. Holds no business rules. | `LibraryScreen` |
| **ViewModel** | `ui/<feature>/…ViewModel.kt` | Holds the screen's state, survives rotation, calls repositories. | `LibraryViewModel` |
| **Repository** | `data/repository/` | The only place that talks to Room or Supabase. Screens never see SQL or HTTP. | `LibraryRepository` |
| **Local data** | `data/local/` | Room (SQLite) tables, so the library, sighting queue and bookmarks work offline. | `PlantEntity`, `LibraryDao` |
| **Remote data** | `data/remote/` | Shapes of rows sent to and received from Supabase (DTOs). | `PlantDto`, `NewSighting` |
| **Background** | `work/`, `push/` | Uploads queued sightings (WorkManager); receives push notifications (FCM). | `SightingUploadWorker` |

**Why MVVM?** Each layer can be changed or tested on its own. The rules that are pure Kotlin (matching,
filters, merge, validation) sit in small files with no Android code, so plain JUnit tests can check them
(`app/src/test/`).

**Data flow in one sentence:** a ViewModel exposes a `StateFlow`, the screen reads it with
`collectAsStateWithLifecycle()`, and Compose redraws whenever the value changes. Room queries return `Flow`, so when
the library is re-downloaded every screen showing plants updates by itself.

---

## 2. Where everything is

```
app/src/main/java/my/ums/nunulo/
  NunuLoApp.kt            App start: builds AppContainer, push channel, map user agent, resumes queued uploads
  AppContainer.kt         Creates every repository once (manual dependency injection)
  MainActivity.kt         Single activity: handles nunulo://auth links and tapped push notifications

  data/remote/
    SupabaseModule.kt     The one Supabase client (Auth with PKCE, Postgrest, Storage, Functions)
    LibraryDtos.kt        Plants, citations, look-alikes, approved local names
    SightingDtos.kt       Sightings, expert reviews, local names, claims, map points, export rows
    AccountDtos.kt        Profile, notifications, points/badges/leaderboard
    AdminDtos.kt          Admin analytics, Plant.id credit balance

  data/local/             Room database (offline)
    NunuLoDatabase.kt     Database definition, version, migrations
    LibraryEntities.kt    Offline copy of the cited library
    LibraryDao.kt         Library queries (search, synonym match, citations)
    PendingSighting.kt    Queue of sightings waiting to upload
    WorkspaceEntities.kt  Bookmarks + field notes, search history

  data/repository/        One repository per area, plus pure-Kotlin rule files
    LibraryRepository     Reads library from Room; refresh() downloads it from Supabase
    IdentifyRepository    Sends a photo to the "identify" Edge Function (Plant.id)
    SightingRepository    Offline queue, step-by-step upload, My sightings, retake, withdraw
    ReviewRepository      Expert decisions (all through server functions)
    WorkspaceRepository   Bookmarks/notes/search history with two-way sync
    AuthRepository        Sign in/up, reset password, profile, delete account
    AdminRepository       Library editing, sources, roles, export, analytics
    NotificationRepository, MapRepository, ProgressRepository
    LibraryRules.kt       Pure rules: name normalising, list parsing, upload steps, retry helper, field limits
    LibraryFilter.kt      Pure rules: library filter chips
    WorkspaceMerge.kt     Pure rules: bookmark merge
    ConsentStore, LocationProvider, ImageEncoder, Network   Small device helpers

  ui/
    NunuLoNavHost.kt      Map of all screens (routes), bottom tabs, badges, push permission
    AppViewModel.kt       App-wide state: who is signed in, badges, library sync status
    components/, theme/   Shared buttons/cards/photo capture, colours
                          theme/Theme.kt   colours, fonts (Fraunces, Inter), NunuShapes (leaf-tip), type
                          theme/Decor.kt   LeafCorner and LeafFringe drawings
                          theme/Motion.kt  every animation duration and curve, press and list-row effects
                          components/NameModePicker.kt  plant-name setting UI (LocalNameMode)
                          components/PhotoFocus.kt      crop alignment from a plant's photo focus
    onboarding/ auth/ home/ library/ identify/ map/ sightings/ expert/ admin/ me/
                          One folder per feature, each with its Screen(s) and ViewModel(s)

  work/SightingUploadWorker.kt   Background upload of queued sightings
  push/                          FCM service + device token registration
```

Every file starts with a short comment saying what it is for.

---

## 3. Follow one feature end to end: "Scan a plant → log a sighting → expert confirms"

| Step | What happens | Code |
|---|---|---|
| 1 | User takes a photo. The camera writes to a file shared through a `FileProvider`. | `ui/components/PhotoCapture.kt` |
| 2 | `IdentifyViewModel` switches state to `Working` and calls the repository. | `ui/identify/IdentifyViewModel.kt` |
| 3 | The photo is shrunk to about 1280 px JPEG (saves mobile data), Base64-encoded, and sent to the `identify` Edge Function. The Plant.id key stays on the server. | `IdentifyRepository.identify`, `ImageEncoder` |
| 4 | Plant.id returns species suggestions. Each one is **matched against the cited library** (scientific name or synonym). Medicinal information is shown only when there is a match; otherwise the user sees "not documented, do not consume". | `LibraryRepository.findMatch`, `LibraryDao.findByScientificName` |
| 5 | User taps "Log a sighting". The form saves it to Room (`pending_sightings`), **not** straight to the server, so it works in the forest with no signal. | `LogSightingScreen`, `SightingRepository.queue` |
| 6 | WorkManager runs `SightingUploadWorker` once there is internet. It uploads in four steps (photo → sighting row → local name → claim) and records each finished step on the queued row. | `SightingRepository.uploadOne`, `remainingUploadSteps` |
| 7 | An expert opens the review queue, picks the library species and confirms. The decision goes through the server function `review_sighting`, which checks the caller is an expert, blocks self-review and awards points. | `ExpertReviewViewModel`, `ReviewRepository.reviewSighting` |
| 8 | The database writes a notification and sends a push. The badge on the bell updates within a minute or when the app is reopened. | `push/`, `AppViewModel.refreshBadges` |

---

## 4. Key design decisions and their trade-offs

| Decision | Why | Trade-off / alternative |
|---|---|---|
| **Room offline copy of the library** | Field use without signal; instant search. | Library can be out of date until the next sync. It is small (about 24 plants), so a full re-download (`replaceAll` in one transaction) is simpler than tracking changes. |
| **Sightings queued locally, uploaded by WorkManager** | Nothing is lost offline. WorkManager survives app close and reboot, waits for a network, and retries with back-off. | Upload is delayed. Needs the step tracking below to avoid duplicates. |
| **Upload progress saved per step** (`uploadedPath`, `serverSightingId`, `nameSaved`, `claimSaved`) | If the signal drops after the photo uploads, the retry skips the photo instead of making a duplicate sighting. | Four extra columns and a database migration (7→8). |
| **`Mutex` around upload and discard** | The background upload and the user's "Discard" can never run at once, so a half-uploaded sighting is never deleted locally. A coroutine `Mutex` is used because the code inside suspends on network calls. | Discard may wait a moment while an upload is running. |
| **Bookmarks: last write wins, per plant** | Simple, predictable rule that can be explained. Changes made offline carry a `pending` flag; deletions are kept as `deleted` rows until the server knows. | Two phones editing the same note offline: the later edit wins and the other is lost. |
| **Manual dependency injection** (`AppContainer`) | Small app; every dependency is visible in one 40-line file; no annotation processing. | With many more screens, Hilt/Koin would save boilerplate. |
| **Rules enforced in the database, not only the app** | A modified app cannot fake points, roles or reviews. The app hides buttons, but row-level security and server functions are the real guard. | Some logic lives in SQL, so you need [backend-guide.md](backend-guide.md) to see all of it. |
| **AI suggests, library decides** | Plant.id can be wrong; showing medicinal uses for an unsourced plant could harm someone. | Real plants that are not yet in the library get no medicinal info until an expert adds them. |
| **Insert DTOs have no default values** | kotlinx.serialization leaves out any field equal to its default. If `null` were the default, clearing a field would not send `null` and the old value would stay. | Every field must be written out when building the object. |
| **Sealed `IdentifyState`** | The compiler forces the screen to handle every state (Idle, Working, Result, Failed, Offline). | — |
| **`SharingStarted.WhileSubscribed(5000)`** | Keeps the Room query alive for 5 s, so rotating the screen doesn't restart it, but it stops when the screen is really gone. | — |

---

## 5. "What happens if…?" (inputs and parameters change)

| If… | Then… | Where |
|---|---|---|
| The phone is offline when scanning | Identify returns `Offline`; the screen offers the library search instead. | `IdentifyRepository` (`isOnline`), `IdentifyScreen` |
| The user goes over 20 identifications a day | The server refuses; the app shows "You have used today's identifications…". | `identify` Edge Function, `QuotaException` |
| Plant.id returns "Hibiscus × rosa-sinensis" | `normalizeSpeciesName` removes the × so it still matches "Hibiscus rosa-sinensis". | `LibraryRules.kt` (unit-tested) |
| Plant.id returns an old scientific name | It matches if that name is listed in the plant's `synonyms`. | `LibraryDao.findByScientificName` |
| The signal drops halfway through an upload | The finished steps are saved; WorkManager retries later and continues from the next step. | `remainingUploadSteps` (unit-tested) |
| The user taps Discard while the photo is uploading | Discard returns false and the user is told to withdraw it instead, because the server may already have it. | `SightingRepository.discardPending`, `canDiscard` |
| A local name is longer than 80 characters | The text box stops at 80 (`FieldLimits`, the same number the database checks), so a queued upload can't fail later. | `LibraryRules.FieldLimits`, `LogSightingScreen` |
| A source person is named but consent isn't ticked | Saving is refused; knowledge holders must agree to be named. | `LogSightingViewModel` |
| The app starts offline with an expired login | The user stays signed in (`RefreshFailure` → `offlineSession`), so offline sightings still work. | `AppViewModel` (unit-tested) |
| Another account signs in on the same phone | The previous account's bookmarks are wiped before syncing, never uploaded into the new account. | `WorkspaceRepository.syncLocked`, `workspaceBelongsTo` |
| An admin deletes a plant someone bookmarked | The upload fails with a foreign-key error (23503); the bookmark is dropped instead of retrying forever. | `isMissingPlantError` (unit-tested) |
| The first library download fails at start-up | It retries after 3 s, 10 s and 30 s, then again when the app is reopened. | `AppViewModel.refreshLibrary`, `retrying` |
| A citizen calls an expert function directly | The database refuses; the app shows the database's message. | `review_sighting` (server), `dbMessage` |
| A display name is blank or over 40 characters | Rejected with a message before any network call. | `ProfileRules.kt` (unit-tested) |

---

## 6. Kotlin and Compose syntax you will be asked about

| Syntax | Meaning here |
|---|---|
| `Result<T>` + `runCatching { }` | Repositories never throw to the UI. They return success or failure, and the ViewModel decides what message to show. |
| `suspend fun` / `viewModelScope.launch` | Network and database work runs without freezing the screen; the coroutine is cancelled automatically when the screen's ViewModel is cleared. |
| `MutableStateFlow` private, `StateFlow` public | Only the ViewModel can change state; the screen can only read it. |
| `flatMapLatest` | In library search, each new search text starts a new Room query and cancels the old one, so results never arrive out of order. |
| `debounce(1500)` | A search is saved to history only after 1.5 s without typing, not on every keystroke. |
| `combine(a, b)` | Produces a new value whenever either input changes (e.g. search results + filter chips). |
| `remember { }` / `rememberSaveable` | Keeps a value across redraws (and, for saveable, across rotation). |
| `LaunchedEffect(key)` | Runs a side effect when the screen appears, and again when `key` changes. |
| `AndroidView` | Embeds the classic osmdroid `MapView` inside Compose; its `update` lambda redraws markers when sightings change. |
| `data class` + `copy()` | Immutable rows; `copy(uploadedPath = path)` makes an updated copy for the upload steps. |
| `sealed interface` | A fixed set of states the compiler can check exhaustively. |
| `@Serializable` / `@SerialName("plant_id")` | Converts Kotlin objects to and from Supabase JSON; `SerialName` maps camelCase to the database's snake_case column. |
| `@Entity`, `@Dao`, `@Query` | Room: a table, the object holding its queries, and SQL checked at compile time. |

---

## 7. How to change things safely

- **Add a screen:** create `ui/<feature>/XScreen.kt` and `XViewModel.kt`, add a route in `Routes` and a `composable(...)`
  entry in `NunuLoGraph` (in `NunuLoNavHost.kt`), and pass it the repositories it needs from `AppContainer`.
- **Add a column to a Supabase table:** add the field to the DTO in `data/remote/` with the right `@SerialName`. If the
  app stores it offline, also add it to the Room entity, bump the version in `NunuLoDatabase.kt` and write a `Migration`.
  Otherwise existing users lose their offline data.
- **Change a rule** (points, roles, review): change it in the database (`supabase/migrations/`), not only in the app.
- **Run the tests:** `./gradlew.bat :app:testDebugUnitTest` (42 unit tests). Security tests: `supabase/tests/pentest.sql`.

---

## 8. What changed in v1.2.0 (readability release)

v1.2.0 does exactly what v1.1.3 did; only the code is easier to read:
- Data classes grouped by feature (`LibraryDtos`, `SightingDtos`, `AccountDtos`, `AdminDtos`) instead of by project
  iteration, and one repository per file.
- Long screens split into small named composables (e.g. `IdentifyScreen` has one function per state;
  `PlantEditScreen` has one per form section; `NunuLoNavHost` is split into badges, push permission, bottom bar and
  graph).
- `ExpertScreens.kt` split into the queue and review screens and their ViewModels.
- Inline package paths replaced by imports; magic numbers given names (same values); repeated code turned into small
  helpers.
- A header comment on every file and "why" comments on the non-obvious parts.
- No database, server call, screen text or rule was changed. The same 42 unit tests pass.

## 9. What changed in v2.0.0

The pattern is the same (screen → ViewModel → repository → Room or Supabase). What is new:

**Rules as plain functions, each with a unit test.** Decisions that an examiner may ask about are not buried in
screens. They are small files with no Compose code:

| File | Decides | Test |
|---|---|---|
| `data/repository/IdentifyGate.kt` | What the app shows for the server's outcome (not a plant, unsure, identified) | `IdentifyGateTest` |
| `data/repository/CaptureRules.kt` | Whether a photo's location counts (camera photo with a fix read at capture) | `CaptureRulesTest` |
| `ui/sightings/LogSightingRules.kt` | What blocks each of the four log steps; whether the sighting can be mapped | `LogSightingRulesTest` |
| `ui/expert/ReviewRules.kt` | The expert's warning flags; when "Confirm · wild" is allowed; distance wording | `ReviewRulesTest` |
| `ui/expert/ExpertRules.kt` | The expert application form; the reviewer byline | `ExpertRulesTest` |
| `ui/NavRules.kt` | Which bottom-bar tabs each role gets | `NavRulesTest` |
| `ui/components/UiRules.kt` | Status and confidence in plain words | `UiRulesTest` |
| `ui/auth/SignInViewModel.kt` (`signInErrors`) | Which sign-in fields are wrong | `SignInRulesTest` |
| `ui/admin/PlantFormRules.kt` | Which plant-form fields are wrong | `PlantFormRulesTest` |

The same rule is always enforced again on the server. The app's copy only gives the user a clear message early.

**Shared interface parts** are in `ui/components/`: `StateView` (loading, empty, error, content), `Dialogs.kt`
(`ConfirmDialog`, `HelpButton`), `PhotoViews.kt` (`PhotoThumb`, `PhotoViewer`), `MenuRows.kt`, `Fields.kt`
(`FormField`, `PasswordField`), and the tokens in `ui/theme/Theme.kt` (`NunuSpace`, `NunuType`, `MIN_TOUCH`).
`docs/ux-heuristics.md` explains why each exists.

**New screens:** `ui/expert/ExpertApplyScreen.kt`, `ui/admin/AdminExpertsTab.kt`,
`ui/sightings/SightingDetailScreen.kt`, `ui/map/EvidenceMap.kt` (the small map on the review screen), and
`ui/map/MapViewModel.kt` (moved out of `MapScreen.kt`).

**Follow the new flow end to end:** `IdentifyScreen` (photo, gate outcome) → `LogSightingScreen` (four steps,
`SightingDraft` carries how the photo was taken) → `SightingRepository.queue` (Room first) → `SightingUploadWorker`
→ `ExpertQueueScreen` → `ExpertReviewScreen` (`ReviewRepository.reviewContext`, `reviewSighting(..., isWild)`) →
`MapScreen` (wild only) and `SightingDetailScreen` ("Confirmed by ...").

**"What happens if…?" for 2.0.0**

- *…the photo is a microphone?* The server returns `not_plant` with no suggestions; `identifyKindOf` maps it to the
  "doesn't look like a plant" state, which has no button to log a sighting.
- *…the user picks a gallery photo of a wild plant?* It is identified and can be sent, but `locationSourceOf`
  returns "none", the Send step says it cannot be mapped, the server drops any coordinates, and the expert's
  "Confirm · wild" button is disabled with the reason.
- *…an admin opens the review queue?* It is read-only with "Only a credentialed expert can review". If they called
  the function anyway, the database would refuse.
- *…an expert edits a plant they signed off?* The app asks first; saving clears the sign-off (a database trigger),
  and the entry goes back to "Cited · awaiting expert review".
- *…the phone is offline on the map?* Published records come from Room and still draw; a note says confirmed
  sightings need the internet.

