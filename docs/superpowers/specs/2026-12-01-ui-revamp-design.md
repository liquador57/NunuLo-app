# NunuLo 2.1.0 UI revamp: design

Approved by the student on 1 December 2026 through mock screens and chat. Mock canvas (nine screens):
https://claude.ai/artifact/UHrMvUTvejESJzRfthFfAc. It builds on the 2.0.0 rules in
`2026-11-10-examiner-trust-design.md` §11 (Nielsen's heuristics, body 16 sp, small text ≥ 13 sp, main buttons 56 dp,
tap targets ≥ 48 dp, status = icon plus words, no dark mode, older and one-handed outdoor users). Those rules stay.

## 1. Look ("rainforest")

- Page colour changes to a warm paper `#F7F4EC`; NunuLo green `#1F5A3A` stays the primary. New tokens: deep green
  `#123D27`, leaf soft `#E6F0DF`, sand `#F3E6CC`, sun accent `#E8B04A` (one accent, used for the Identify icon tile).
- Headings use **Fraunces** (serif, 500/700); everything else uses **Inter** (400/500/600). Both are SIL Open Font
  Licence fonts, bundled in the app so they work offline.
- Light botanical decoration: faint leaf and fern shapes in page corners (never behind text that needs contrast),
  and the Home header ends in a fringe of hanging leaves.

## 2. Shapes ("leaf-tip", not over-done)

| Element | Shape |
|---|---|
| Text cards, Home tiles, decorative icon tiles, habitat tiles, map info card | Leaf: two opposite corners round (24–36 dp), two tight (6–8 dp). Neighbouring tiles may mirror. |
| Main action buttons | Pill with one tight bottom-left corner (28/28/28/6 dp). |
| Anything framing a plant photo or a map | Plain rounded rectangle (16 dp) or a full square. Never a leaf mask, never a cut corner. |
| Chips, tags, photo labels, search fields, dropdowns, active tab | Plain pills. |

## 3. Plant photos

- Never covered: no sheets, brackets or chips over the plant. Overlay buttons (back, enlarge, save) sit in the top
  corners only.
- Big photos (Identify result, Plant profile, Sighting details) are full-width squares at the top of the screen,
  tappable to open full screen.
- Crops are centred on the plant: library photos carry a vertical focus value; user photos stay centre-cropped
  (the user framed them).

## 4. Plant-name setting

- Default **English**. Options: English, Traditional (cited), Scientific, Malay.
- Sources: Traditional = `localName`; Scientific = `scientificName`; English and Malay are read from `commonName`,
  written as `name, other (Malay); name, other (English)`. "Malaysia" counts as Malay; other labels (e.g. "Sabah")
  are ignored. The first name in a group is used, first letter upper-cased.
- If the chosen name does not exist (8 of 24 plants have no English name), show the traditional name with a small
  "local name" marker. Never invent a name.
- The setting is on Home under My sightings (citizens; guests under the sign-in card) and in Me for every role.
  It applies to citizen-facing plant names: Library list (sorted by the shown name), Plant profile title, Identify
  result, Map filter and record card, My sightings, Sighting details. Expert and admin tools keep
  traditional + scientific names. The profile always lists all names under the title.

## 5. Motion

Movement only when the user interacts; nothing loops or sways on its own, no parallax, no springs or overshoot.
The only idle motion is a gently pulsing leaf while identifying.

| Moment | Motion | Time |
|---|---|---|
| Press button / card / tile | scale 0.98 and back | 80 ms |
| Open screen | fade + 12 dp upward slide | 200 ms |
| Back | reverse | 160 ms |
| Switch bottom tab | crossfade only | 120 ms |
| Open photo full screen | grows from the photo's position (scale + fade), reverse on close | 250 ms |
| Lists | first 5 rows fade in, 25 ms stagger, 180 ms each; later rows appear at once | — |
| Identify result | confidence bar fills from 0 the instant the result arrives; library chip fades in after | 350 ms + 120 ms |
| Chips, filters, name switch | colour / text crossfade | 120 ms |
| Status change | crossfade, check icon scales 0.85 → 1, no bounce | 200 ms |
| Map info card | slides up from the bottom | 200 ms |

Easing: Material 3 emphasized-decelerate for arrivals, emphasized-accelerate for exits, standard for small state
changes. Exits are always faster than entrances. The phone's "remove animations" accessibility setting is obeyed.
