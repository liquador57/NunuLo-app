# NunuLo: trust fixes after the progress presentation (design)

10 November 2026. Covers all four examiner issues in **one version, 2.0.0**, built from one plan.

**Scope update (same day, the student's decision).** The student wants a finished app to show the supervisor, not
staged releases. So:
- Parts A, B, C and the UI redesign ship together. There are no 1.3.0, 1.4.0 or 1.5.0 releases.
- The UI is redesigned while building. There is no separate audit document or mockup round first; the choices are
  written up against Nielsen's heuristics afterwards (section 11).
- **Published records are GBIF only** in this version. Localities from the cited papers come later.
- **Gallery photos are never mapped.** Only a photo taken with the in-app camera can become a map point.
- Documents are updated once, at the end.
- No real expert exists yet, so the demo uses a **test expert clearly labelled as a placeholder** (4.7).
- Where this note and a later section disagree, this note wins; the sections below have been edited to match.

## 1. What the examiner asked for

| # | Examiner's point | Root cause in v1.2.0 |
|---|---|---|
| 1 | A real expert must confirm sightings, not the student or the student's grandfather. | "Expert" is only a role flag an admin flips (`set_user_role`). No credentials are stored. The admin (the student) can also confirm sightings, because `review_sighting` allows `is_expert_or_admin()`. |
| 2 | The map must show real locations of herbs. "The user can upload a location anywhere, even at their home." | `public_sightings` maps every confirmed sighting. Nothing separates wild from planted. A gallery photo gets the phone's *current* position, not where the photo was taken. There is no reference data. |
| 3 | A photo that is not a plant must return no species. A microphone returned a plant. | Plant.id's "is this a plant?" score reaches the app but is never used (`IdentifyRepository.kt`). On 5 Nov 2026, requests 73 and 74 were shown to the user with top confidences of 4.4% and 2.5%. |

## 2. Decisions already made with the student

- The expert reviews sightings in the app, signs off the plant library, and their credentials are shown. The
  expert does not evaluate the app.
- Elders stay **knowledge holders**: credited for local names and uses, never confirming species.
- The map shows **published records** (cited papers and GBIF herbarium specimens) plus **expert-confirmed wild
  sightings**. Approximate locations from papers are acceptable.
- Planted herbs: the expert **confirms the species but marks it cultivated**. No map pin, no points penalty, no
  +50 bonus.
- **No altitude checks at all.** Altitude is not recorded, shown or used. Coordinates are the location evidence.
- Build order inside the one version: non-plant gate, UI foundation, expert, map, then the pass over the
  remaining screens.

## 3. Part A: no species for a non-plant photo

### 3.1 Server gate (`supabase/functions/identify`)

The gate lives on the server, so an old or modified app cannot skip it. A small pure function decides the outcome:

| Check, in order | Outcome | What the server returns |
|---|---|---|
| Plant.id says it is not a plant (`is_plant.binary` is false; if that field is missing, `is_plant.probability` < 0.5) | `not_plant` | no suggestions |
| The best suggestion is below `MIN_CONFIDENCE` (start at 0.20; tune on the test set in 3.4) | `unsure` | no suggestions |
| Otherwise | `identified` | up to 5 suggestions, as today |

- Both thresholds are named constants at the top of the function.
- `identify_requests` gets two columns, `is_plant numeric` and `outcome text`. For `not_plant` and `unsure` the
  stored suggestions are empty, so the existing `before_sighting_insert` trigger cannot attach an AI species to a
  sighting made from that photo.
- If Plant.id returns no `is_plant` value at all, only the confidence check applies.
- The request still counts against the daily quota, because the Plant.id credit was spent.
- Demo mode (no key) is unchanged.

### 3.2 App

- `IdentifyOutcome` carries the outcome. `IdentifyState` gains `NotPlant` and `Unsure`.
- **Not a plant:** "This doesn't look like a plant", photo tips (fill the frame with leaves or flowers, good
  light, one plant), and **Try again**. There is no way to log a sighting from this screen.
- **Unsure:** "We couldn't identify this plant", the same tips, **Try again**, **Search the library**, and
  **Send to an expert without an ID** (the same path the offline screen already uses). It is a plant, so an
  expert may still name it.
- The existing "Low confidence" warning stays for results between 20% and 50%.

### 3.3 Limits to state honestly

- A plastic plant, a drawing or a photo of a plant on a screen may still pass.
- "Save sighting without ID" (offline) skips the AI. The expert's screen will label it "No AI check".

### 3.4 Testing

- Deno unit tests for the gate function (boundaries at each threshold, missing fields).
- JUnit tests for the ViewModel's mapping of each outcome to a state.
- A fixed photo set, recorded in `docs/test-cases.md`: 10 non-plant photos (microphone, face, chair, phone, food,
  wall, pet, car, page of text, hand) and 10 plant photos. Expected: 10 of 10 non-plants give no species; the 10
  plants are not blocked. `MIN_CONFIDENCE` is adjusted only from these results.

## 4. Part B: a credentialed expert

### 4.1 Credentials become data

New table `expert_profiles` (one row per applicant):

| Column | Meaning |
|---|---|
| `user_id` (PK, FK `profiles`) | the applicant |
| `title`, `full_name` | e.g. "Dr", shown publicly once approved |
| `qualification`, `affiliation`, `specialty` | shown publicly once approved |
| `evidence` | staff page link or other proof, seen by admins only |
| `status` | `pending`, `approved`, `rejected`, `revoked` |
| `decided_by`, `decided_at`, `verification_note` | which admin decided and **how** they checked |

Flow (either route ends in the same approved profile):
1. **Me → Apply to review as an expert**: the expert fills in the form for the fields above. Or, with the
   expert's agreement, an admin enters the same details for them from **Admin → Expert applications → Add**;
   the row records that an admin entered it.
2. **Admin → Expert applications** (new tab): approve or reject through `decide_expert_application`. The admin
   must write how the credentials were checked. Approving sets the role to `expert`.
3. `set_user_role` refuses to make someone an expert without an approved profile. Moving an expert back to
   citizen marks the profile `revoked`.

The admin's check happens outside the app (staff page, institutional email). The app records that it happened
and by whom; it does not verify a qualification by itself.

### 4.2 Only the expert confirms

- New function `is_verified_expert()`: role is `expert` **and** the expert profile is `approved`.
- `review_sighting`, `review_name_variant` and `label_claim` switch from `is_expert_or_admin()` to
  `is_verified_expert()`. **Admins can no longer confirm anything.** This is the examiner's exact point.
- Admins and experts can still edit the library. Only a verified expert can sign an entry off (4.4).

### 4.3 "Confirmed by"

`public_sightings` also returns the confirming expert's title, name and affiliation. They are shown on the map
point, in My sightings, and in the "Sighting confirmed" notification.

### 4.4 Library sign-off

- `verified_plants` gets `reviewed_by`, `reviewed_at`, `review_note`.
- RPC `sign_off_plant(p_plant_id, p_note)`, verified experts only.
- A trigger clears the sign-off whenever the entry's content changes afterwards.
- Library rows and plant profiles show **Expert-reviewed** or **Cited · awaiting expert review**. The profile
  shows "Reviewed by Dr X (affiliation), date". The values sync into Room with the rest of the library.
- Library curation gets an "Awaiting review" filter and a **Sign off** button with a confirmation ("I have
  checked the names, uses, warnings and sources of this entry").
- Until an expert has signed entries off, the report must still not call the library expert-reviewed.

### 4.5 Elders

No new role. Where a named person is shown for a local name or a use, the label reads "Knowledge holder".

### 4.7 The placeholder expert for the demo

- `expert_profiles` has an `is_demo` flag. A demo profile is created by the admin entry route with the flag on.
- Wherever credentials are shown, a demo expert reads **"Demo expert (placeholder account)"**, never a person's
  name or an institution.
- When a real expert joins, the admin revokes the demo profile. Nothing in the app or the report may present a
  demo confirmation or sign-off as a real expert's.

### 4.6 Existing data

- The one current `expert` account has no credentials, so the migration moves it to citizen.
- **Start clean** (the student's choice): all 12 test sightings are deleted (3 confirmed, 4 rejected, 5 pending),
  with their photos in storage, their `expert_reviews`, notifications and points-log rows. The test accounts'
  points go back to 0 and their badges are removed. The accounts themselves stay.
- This cannot be undone. It runs as its own step, after Part C is deployed, and only once the student confirms
  it at that moment. A CSV of the 12 rows is saved first as a record.
- From then on every sighting on the map was logged under the new capture rules and confirmed by a credentialed
  expert.

## 5. Part C: a map of real locations

No software can prove a plant is wild. The design therefore makes the map rest on published records, captures
what evidence a phone can give, and puts the wild-or-planted judgment on the expert, on record.

### 5.1 Published records (new layer)

New table `reference_localities`:

| Column | Meaning |
|---|---|
| `plant_id` | library plant |
| `source_type` | `literature` or `gbif` |
| `citation_id`, `page` | for literature: the existing source and page |
| `gbif_key`, `institution`, `catalog_number`, `basis_of_record`, `event_year`, `licence` | for GBIF records |
| `locality_text` | the place as the source wrote it |
| `latitude`, `longitude` | the point |
| `precision` | `exact`, `village` or `district` |

- **Literature (deferred, not in 2.0.0):** the table keeps `source_type`, `citation_id`, `page` and `precision`
  so paper localities can be added later without a schema change, but 2.0.0 has no screen for entering them and
  imports none. When added: each plant gets a "Published localities" list; adding one means choosing
  the source, the page, the place as written, the precision, and placing the pin. Nothing is entered that the
  source does not say. Village and district records are drawn as an approximate circle, not a pin.
- Six of the eight cited sources are studies of one named place (Tikolod in Tambunan, Kuyongon, Kudat, Sembirai
  in Kota Belud, the Crocker Range, Sebatik Island), so most literature records will be at village or district
  precision. A study records that a plant was **used** at that place, which is not the same as growing wild
  there. These points are therefore labelled "Recorded in a published study", and only herbarium specimens are
  labelled as collected at the spot.
- **GBIF:** an admin-only Edge Function `import-gbif` resolves each scientific name (and its listed synonyms)
  to a GBIF taxon, then fetches occurrences with: country Malaysia, a Sabah bounding box (latitude 4.0 to 7.6,
  longitude 115.3 to 119.4), coordinates present,
  no geospatial issue, and `basisOfRecord = PRESERVED_SPECIMEN`. Records are upserted by `gbif_key`.
  Herbarium specimens only, because other GBIF records are citizen observations that would bring the same doubt
  back in.
- Counts checked on 10 Nov 2026 (specimens / all records): Melastoma malabathricum 83/147, Ficus septica 61/93,
  Blechnum orientale 40/57, Urena lobata 30/35, Piper betle 28/28. Crops have almost none: Zingiber officinale
  0/1, Curcuma longa 1/2, Carica papaya 0/13, Tinospora crispa 0/0. About 427 specimen records in total.
- Each GBIF point shows "Herbarium specimen · institution, catalogue number · year · via GBIF" and links to the
  record. GBIF is added to the Sources tab; the report cites it under GBIF's citation rules.
- Sensitive species: reference records are hidden, the same as sightings.
- Reference records sync into Room with the library, so this layer works offline.

### 5.2 Where and how the photo was taken

New columns on `sightings` (and on the phone's `pending_sightings`):

| Column | Values |
|---|---|
| `photo_source` | `camera` or `gallery` |
| `location_source` | `gps_at_capture` or `none` |
| `gps_accuracy_m`, `captured_at` | from the GPS fix |
| `is_mock_location` | true when Android reports a fake-GPS app |
| `habitat` | the user's own answer (5.3) |
| `context_image_path` | the surroundings photo (5.3) |

- **Camera:** the GPS fix is read when the photo is taken, with its accuracy.
- **Gallery:** `location_source` is always `none`. The photo can still be identified and sent for an expert to
  name, but it can never be mapped, and the app says so before the user sends it. The phone's current position
  is **never** attached to a gallery photo.
- A camera photo taken with location off or with no GPS fix is also `none`.
- `latitude` and `longitude` become nullable for the `none` case.
- A sighting queued by the old app has no surroundings photo and no capture details. It still uploads, and the
  expert can confirm its species or ask for a retake, but it cannot be confirmed as wild.
- A mock location is flagged for the expert, not blocked.
- These values come from the phone, so a modified app could fake them. They are evidence for the expert, not
  proof. The spec and the report say so.

### 5.3 What the user adds when logging

- **Surroundings photo (required):** a second, wider photo showing where the plant is growing. This is what lets
  the expert judge wild or planted from the photo. Stored in the same private bucket.
- **Where is it growing?** Forest · Roadside or field · Riverbank · Garden or pot. Choosing "Garden or pot"
  shows: "Planted herbs are not shown on the map. You can still send it so an expert can confirm the species."

### 5.4 The expert's decision

`review_sighting` gains `p_is_wild`. The decisions become:

| Decision | Result | Points | On the map |
|---|---|---|---|
| Confirm, wild | `confirmed`, `is_wild = true` | +50 | yes, if it has a location |
| Confirm, cultivated | `confirmed`, `is_wild = false` | none added, none removed | never |
| Ask for retake | as today | none | no |
| Reject | as today | −10 | no |

A sighting with `location_source = none`, or without a surroundings photo, can only be confirmed as "species
only" (stored as cultivated/not mapped): there is nothing to map or no evidence to judge. A retake replaces both
photos.

The review screen adds, from a new RPC `sighting_review_context`:
- the surroundings photo beside the plant photo;
- a mini-map with the sighting and the nearest published records;
- "Nearest published record: 3.2 km (herbarium, 1987)" or "No published record for this species";
- the user's habitat answer;
- warning flags: more than 25 km from any published record, gallery photo, no location, no surroundings photo,
  GPS accuracy worse than 100 m, mock location, "Garden or pot" declared, no AI check.

Flags never reject anything automatically. A confirmed wild plant far from every record is a new locality, which
is the valuable result.

`public_sightings` returns only rows that are confirmed, wild, located and not sensitive.

My sightings shows "Confirmed · cultivated, not mapped" for the cultivated case, and the notification explains
why there is no pin. Both kinds of confirmation count as a confirmed sighting on the progress screen.

### 5.5 The public map

- Two layers with their own chips: **Published records** and **Confirmed sightings**. Different marker shapes
  and a legend. Marker styling is fixed in the UI spec.
- Tapping a published record shows its citation or herbarium details. Tapping a sighting shows "Confirmed by
  Dr X, affiliation · date".
- The research export gains `is_wild`, `location_source`, `gps_accuracy_m` and the reviewer.

### 5.6 Considered and not built

- **Altitude, in any form** (ruled out by the student on 10 Nov 2026). A range rule would need a sourced
  altitude range for each of the 24 plants, would rarely fire for widespread lowland species, and phone
  altitude is often tens of metres off.
- Land-use lookup ("this point is in a residential area").
- Requiring two users to agree.
- Detecting edited photo metadata.

## 6. Security and tests

- All new tables have row-level security. Applicants read and edit only their own pending application; admins
  read all; the public reads approved names through functions only. `evidence` never leaves admin screens.
- New `pentest.sql` cases: an admin cannot review a sighting; an expert without an approved profile cannot; a
  citizen cannot approve their own application; `set_user_role` cannot create an uncredentialed expert;
  `public_sightings` leaves out cultivated and unlocated rows; reference records of sensitive plants are hidden;
  only a verified expert can sign off a plant; an edit clears the sign-off.
- JUnit: outcome mapping, flag rules, distance formatting, provenance mapping for camera and gallery.
- Manual cases added to `docs/test-cases.md` for each flow, run on a signed-in device.

## 7. Documents and housekeeping

- Migrations `iteration6_gate.sql`, `iteration6_expert.sql`, `iteration6_map.sql`; `supabase/schema.sql`
  re-snapshotted after each.
- `docs/features.md`, `docs/CODE-GUIDE.md` and `docs/backend-guide.md` are updated once, at the end. New code
  keeps the v1.2.0 commenting style.
- One release: 2.0.0 (`versionCode` 9).

## 8. Risks

| Risk | Handling |
|---|---|
| No expert recruited in time | Start now. Parts A to C can be built and tested with a test expert account, but the examiner's point is only answered once a real person reviews real sightings. |
| The expert uses an iPhone | The app is Android only. Lend a phone, or sit with them for a review session. |
| Android hides photo location from gallery picks | The gallery path needs the media-location permission and the original file. If a phone still gives no location, the photo is simply unmappable, which is the safe result. |
| GBIF name matching | Match through GBIF's taxon lookup, including listed synonyms, not by text. |
| Few wild records for crop plants | Expected and shown honestly: those plants' maps will mostly hold published records. |

## 9. Not app code, still needed

- A request letter to the prospective expert and a one-page guide to reviewing in the app. **The student asked to
  be reminded of these.**
- Later, after 2.0.0: localities from the cited papers. Seven of the eight PDFs are in `FYP/Sources/`
  (Tanbuda et al. 2025 still has to be saved by hand).

## 10. Order of work

There is no calendar. The work runs straight through in the order of the plan, and the app is shown to the
supervisor when 2.0.0 is finished. After that: approach a real expert with the finished app, replace the
placeholder, run a fresh UAT and SUS round, and update the report.

## 11. UI redesign (issue 4)

The yardstick is Nielsen's ten heuristics. The NunuLo colours and name stay. Priority is citizen, expert and
admin tasks, then guest. The app is designed for outdoor one-handed use and for older users. No dark mode.

### 11.1 Rules every screen follows

| Rule | Heuristic it serves |
|---|---|
| Body text at least 16 sp, small text at least 13 sp; main buttons at least 56 dp tall, every tap target at least 48 dp. | Outdoor and older users; H7 |
| Every screen that loads data shows one of four states through one shared component: loading, content, empty (with what to do next), error (plain words and a Retry). | H1 visibility, H9 recovery |
| Status is never colour alone: every chip has an icon and words. | H1, accessibility |
| Words the user knows: "Possible matches", not "Plant.id suggestions"; "Waiting for an expert", not "pending". | H2 real-world match |
| Every destructive action asks first, in one shared dialog that names what will be lost. Back never loses typed text without asking. | H3 control, H5 prevention |
| One header, one button style per importance level, one card style, one spacing scale (4, 8, 12, 16, 24 dp). | H4 consistency |
| Buttons are disabled with the reason shown, instead of failing after the tap. | H5 prevention |
| Lists and menus show labelled rows with icons; nothing depends on remembering where a feature lives. | H6 recognition |
| Each role lands on its own tasks (11.2), and the expert has quick-pick reasons. | H7 efficiency |
| One main action per screen; secondary information is collapsed or moved down. | H8 minimalist |
| Each main screen has a "?" that opens a short help sheet, and first use of Identify and Log sighting shows one tip. | H10 help |
| All interface text is English. The Home greeting is "Welcome," (not "Selamat datang,"). Plant local names stay as they are. | H4 consistency |
| A photo thumbnail is a square, centre-cropped to fill the frame (no bars). Tapping it opens a full-screen viewer that shows the whole, uncropped photo (pinch to zoom, swipe between the plant and surroundings photos). | H1, H3; the student's mockup feedback |
| Buttons do not advertise points: "Log this sighting", "Send sighting", "Send to an expert without an ID". | H8 minimalist |
| Mockups approved by the student are the reference for layout (two rounds, 10 November 2026). | — |

### 11.2 Navigation by role

| Role | Bottom bar | Home shows first |
|---|---|---|
| Guest | Home, Library, Scan, Map, Me | Identify card, sign-in prompt |
| Citizen | Home, Library, Scan, Map, Me | Identify card, then "My sightings" summary (waiting, needs a retake, confirmed) |
| Expert | Home, Library, Review, Map, Me | "N sightings waiting for you", then "N library entries awaiting review" |
| Admin | Home, Library, Manage, Map, Me | "N expert applications", Plant.id credits, library health |

Scan stays on the expert's and admin's Home as a card. Me becomes grouped rows (My activity, Account, About)
instead of a stack of buttons.

### 11.3 Flows that change shape

- **Log a sighting** becomes three short steps with a step indicator: Photos (plant, then surroundings), Where
  (location, where it is growing, blur), Knowledge (optional local name and heard use), then a summary before
  sending.
- **Expert review** shows the evidence first and keeps the four decisions in a bar fixed at the bottom. The whole
  screen fits a 360 × 760 dp phone without scrolling: two square photos side by side, a map that takes the
  remaining height (with the nearest-record line on it and a button to enlarge it), flags as short chips with a
  "Details" chip for the full wording, the AI guess and species picker in one card, then the decision bar.
- **Sighting details** is a new screen opened from a My sightings card: both photos (square, tappable), species,
  status, the expert's decision and note, and every detail the user entered (time taken, camera or gallery,
  place, location and its accuracy, where it was growing, the AI guess, any local name or heard use).
- **Map** fills the whole screen above the bottom bar. The plant filter and the two layer chips float at the
  top, the help button floats at the right, and the selected record or sighting opens as a card over the bottom
  of the map with the legend inside it.
- **Identify result** ("Possible matches") shows the photo as a full-width square (the screen's content width,
  centre-cropped, tappable), then the best match as a card with plain confidence words, other matches collapsed under
  "Other possible matches".

### 11.4 Evidence for the report

`docs/ux-heuristics.md`, written when the screens are done: for each heuristic, the problem in v1.2.0, the
change made, and the screen, with before and after screenshots. The earlier UAT/SUS data is not usable, so the
redesign is evaluated with a fresh round after 2.0.0, not a before-and-after comparison.
