# NunuLo 2.0.0 and Nielsen's ten usability heuristics

The examiners asked that the interface follow UI/UX principles. Version 2.0.0 rebuilt every screen against
Jakob Nielsen's ten usability heuristics (Nielsen, 1994). This file lists, for each heuristic, what was wrong in
version 1.2.0, what changed, and where to see it.

The users the design was aimed at, in order: the citizen scientist, the expert, the admin, then the guest. The
app is used outdoors with one hand, and some users are older. That is why text is at least 13 sp (body text 16 sp),
every tap target is at least 48 dp, main buttons are 56 dp high and sit low on the screen, and there is no dark mode
to test in sunlight.

## The rules every screen follows

These live in `ui/theme/Theme.kt` and `ui/components/`, so a screen cannot quietly break them.

| Rule | Where it is defined |
|---|---|
| Spacing steps of 4, 8, 12, 16, 24 dp | `NunuSpace` |
| Five text styles: title 24, heading 18, body 16, strong body 16, small 13 sp | `NunuType` |
| Main buttons 56 dp high; nothing tappable under 48 dp | `MAIN_BUTTON_HEIGHT`, `MIN_TOUCH` |
| One way to show loading, empty, error (with Retry) and content | `StateView`, `LoadState` |
| One confirmation before anything is lost, naming what is lost | `ConfirmDialog` |
| One "?" help sheet per screen that needs explaining | `HelpButton` |
| Status is always an icon plus words, never colour alone | `StatusChip`, `IconPill` |
| Photos are square, cropped to fill, and open full screen when tapped | `PhotoThumb`, `PhotoViewer` |
| Plain words for status and confidence | `sightingStatusText`, `confidenceWords` (unit-tested) |

## The ten heuristics

| # | Heuristic | Problem in 1.2.0 | Change in 2.0.0 | Where |
|---|---|---|---|---|
| 1 | Visibility of system status | A sighting only said "pending". Lists showed an empty screen while loading. The user did not know how many identifications were left. | Status chips say what is happening ("Waiting for an expert", "Confirmed · on the map"). Every list shows loading, empty or error through `StateView`. The Scan screen shows identifications left today. The log has a four-step progress line. The map chips show how many records and sightings are drawn. | My sightings, Sighting details, Scan, Log a sighting, Map |
| 2 | Match between the system and the real world | Database words reached the screen ("retake_requested"), and the result heading was "PLANT.ID SUGGESTIONS" with a bare percentage. | Plain words everywhere: "Retake needed", "Possible matches", "Very likely · 92% match", "Where is it growing?". A person who shares a plant name is called a "Knowledge holder", not an expert. | Scan result, My sightings, Plant profile |
| 3 | User control and freedom | Withdrawing a sighting or removing a bookmark happened on one tap. The plant form could be left by accident and lose typed text. | Every destructive action asks first and can be cancelled. The plant form asks "Leave without saving?" on Back. Library filters show as chips that can be removed one by one, with "Clear all". | Sighting details, Saved, Notifications, Plant edit, Library |
| 4 | Consistency and standards | Each screen had its own font sizes, paddings and dialogs. Experts and admins had the same bottom bar as citizens. | Shared tokens and components (table above). The bottom bar and Home follow the role: experts get a Review tab with a count; admins get Admin. | Whole app; `NavRules.kt` |
| 5 | Error prevention | A gallery photo could be logged as if it had a location. An expert could confirm any sighting onto the map. A non-plant photo still got a species. | The Scan screen says before the picker opens that a gallery photo cannot go on the map. "Confirm · wild" is disabled, with the reason, when there is no captured location or no surroundings photo. A non-plant photo gets no species and cannot be logged. Required fields in the plant form are marked. | Scan, Review sighting, Plant edit |
| 6 | Recognition rather than recall | The expert had to remember where a species normally grows. The map had no legend. | The review screen shows the published records near the sighting and the distance to the nearest one. The legend (square = herbarium record, pin = wild sighting) is always on the map card. The Send step repeats everything entered, with a shortcut to each step. | Review sighting, Map, Log a sighting |
| 7 | Flexibility and efficiency of use | Reasons for a retake had to be typed every time. Finding a plant on the map meant scrolling chips. | Quick-pick reasons ("Blurry photo", "Plant not in frame", ...). "See it on the map" on a plant profile opens the map already filtered. Recent searches. Tapping any photo opens it full screen with pinch-zoom. | Review sighting, Plant profile, Library |
| 8 | Aesthetic and minimalist design | The result listed five candidates as equals. The expert's review needed scrolling. The map lost a third of the screen to headers. | One best-match card; the rest folded under "Other possible matches". The review fits one screen, with details behind a "Details" chip. The map fills the screen and its controls float. The plant profile leads with Safety. | Scan result, Review sighting, Map, Plant profile |
| 9 | Help users recognise, diagnose and recover from errors | One red line under a form, for the first error only. Lists that failed to load just stayed empty. | Each field shows its own error underneath, in plain words, all at once. Failed lists show what went wrong and a Retry button. A server refusal is shown in the server's own sentence (for example "Only a credentialed expert can review sightings"). | Sign in, Reset password, Plant edit, Notifications, Progress |
| 10 | Help and documentation | No help in the app. | A "?" button on the screens that need it: how to take a good photo (Scan), what the two map layers mean and why planted herbs are not shown (Map), what the expert's four decisions do (Review). | Scan, Map, Review sighting |

## Evidence

Screenshots of version 2.0.0, taken on the emulator as a guest (release build, 11 Nov 2026). The last five were
taken with the system font size at its largest (1.3), to check that nothing clips.

| Screenshot | Shows | Heuristics |
|---|---|---|
| `evidence/ux/home-guest.png` | Guest home: one main action, library status pill | 1, 8 |
| `evidence/ux/map-two-layers.png` | Full-screen map, 427 published records, layer switches with counts, legend | 1, 6, 8 |
| `evidence/ux/map-record-card.png` | A tapped herbarium record: specimen, year, place, "Open the record" | 6, 2 |
| `evidence/ux/library-large-font.png` | Library at the largest font: filters and rows still fit | 4 |
| `evidence/ux/profile-safety-first.png` | Plant profile leading with the review status and the Safety box | 8, 2 |
| `evidence/ux/map-filtered-from-profile.png` | "See it on the map" opened the map filtered to one plant | 7 |
| `evidence/ux/signin-field-errors.png` | Sign in: an error under each wrong field, show-password button | 9, 5 |

**Still to capture (needs a signed-in phone):** the same screens in version 1.2.0 (`releases/NunuLo-v1.2.0.apk`)
for a before/after pair, and the signed-in screens of 2.0.0: the Scan result, the four log steps, My sightings,
Sighting details, the expert's review screen and the admin Experts tab.

## How this will be evaluated

The earlier UAT and SUS answers were collected on a different interface and are not used as evidence. A fresh
round on version 2.0.0 is needed: task-based testing with each role, then the SUS questionnaire.

## Version 2.1.0: the UI revamp

The student asked for "more life" while keeping every 2.0.0 rule above. What changed, against the heuristics:

| Change | Heuristics | Where |
|---|---|---|
| Plant-name setting (English by default; traditional, scientific or Malay); a missing name shows the traditional one with a "local name" tag | 2 real-world match, 7 flexibility | Home, Me → Settings, Library; `PlantNames.kt` |
| One look: warm page, Fraunces titles, Inter text, leaf-tip shapes only on text cards, tiles and main buttons; plant photos and maps in plain frames | 4 consistency, 8 aesthetic | `Theme.kt`, `Decor.kt` |
| Photos never covered: overlay buttons only in top corners; crops centred on the plant (`image_focus_y`) | 8 aesthetic, 6 recognition | Plant profile, Identify, `PhotoFocus.kt` |
| Feedback on every touch: buttons press in, screens fade and rise, chips crossfade, status changes settle in | 1 visibility | `Motion.kt` |
| Identify waits with a pulsing leaf and then fills the confidence bar before the library verdict appears | 1 visibility | Identify |
| Step indicator as four labelled bars (done = tick, current = bold), never colour alone | 1 visibility, accessibility | Log a sighting |
| Buttons grow for a second line instead of cutting a label; every text style has a fixed line height | 4 consistency, accessibility | `Components.kt`, `Theme.kt` |

Checked on the emulator (release build 2.1.0): system font size 1.3 on Home, Library, Plant profile and the map
card (nothing clipped), and with all animations switched off (navigation and the photo viewer still work).

Screenshots in `evidence/ux/2.1.0/`: `home-admin.png`, `library-english-names.png`,
`plant-profile-square-photo.png`, `map-record-card.png`, `me-plant-names-setting.png`,
`log-sighting-where-habitat.png` (taken before the step labels lost their numbers; "3 Knowledge" showed as "3").

## Reference

Nielsen, J. (1994). Enhancing the explanatory power of usability heuristics. *Proceedings of the SIGCHI
Conference on Human Factors in Computing Systems (CHI '94)*, 152-158.
