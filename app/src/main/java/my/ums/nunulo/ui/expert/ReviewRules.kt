package my.ums.nunulo.ui.expert

import my.ums.nunulo.data.remote.ReviewContext
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LOCATION_GPS_AT_CAPTURE
import my.ums.nunulo.data.repository.LOCATION_REPORTED
import kotlin.math.roundToInt

// What an expert is warned about when reviewing a sighting, and when the "wild" confirmation is allowed.
// No Compose code, so the rules can be unit-tested (ReviewRulesTest).
//
// A flag NEVER rejects anything by itself. It points the expert at something to weigh: a confirmed wild plant
// far from every published record is a new locality, which is exactly the valuable result.

/** A sighting further than this from every published record of its species gets a flag (25 km). */
const val FAR_FROM_RECORDS_M = 25_000.0
/** A GPS fix less accurate than this gets a flag (100 m). */
const val POOR_GPS_M = 100.0

/** One warning beside a sighting. [short] is the chip text; [text] is the full sentence in the details sheet. */
enum class ReviewFlag(val short: String, val text: String) {
    FAR_FROM_RECORDS("Far from records", "More than 25 km from any published record"),
    NO_RECORDS("No published records", "No published record for this species"),
    GALLERY_PHOTO("Gallery photo", "Photo chosen from the gallery"),
    NO_LOCATION("No location", "No location"),
    REPORTED_LOCATION("Reported location", "Location reported by the photographer, not measured by GPS"),
    NO_SURROUNDINGS_PHOTO("No surroundings photo", "No surroundings photo"),
    POOR_GPS("GPS worse than 100 m", "GPS accuracy worse than 100 m"),
    MOCK_LOCATION("Fake GPS", "A fake-GPS app was active"),
    GARDEN_DECLARED("Garden or pot", "Reported as growing in a garden or pot"),
    NO_AI_CHECK("No AI check", "No AI check"),
}

/**
 * The flags for sighting [s]. [nearestDistanceM] is the distance to the nearest published record of the species
 * (null when there is none, or the sighting has no location); [recordCount] is how many records the species has,
 * or null when that is not known (no species chosen yet, or the records could not be loaded). Not knowing is
 * never shown as "no published records".
 */
fun reviewFlags(s: SightingRow, nearestDistanceM: Double?, recordCount: Int?): List<ReviewFlag> = buildList {
    if (recordCount == 0) add(ReviewFlag.NO_RECORDS)
    else if (nearestDistanceM != null && nearestDistanceM > FAR_FROM_RECORDS_M) add(ReviewFlag.FAR_FROM_RECORDS)
    if (s.photoSource == "gallery") add(ReviewFlag.GALLERY_PHOTO)
    if (s.locationSource == LOCATION_REPORTED) add(ReviewFlag.REPORTED_LOCATION)
    else if (s.locationSource != LOCATION_GPS_AT_CAPTURE) add(ReviewFlag.NO_LOCATION)
    if (s.contextImagePath == null) add(ReviewFlag.NO_SURROUNDINGS_PHOTO)
    if ((s.gpsAccuracyM ?: 0.0) > POOR_GPS_M) add(ReviewFlag.POOR_GPS)
    if (s.isMockLocation == true) add(ReviewFlag.MOCK_LOCATION)
    if (s.habitat == "garden_pot") add(ReviewFlag.GARDEN_DECLARED)
    if (s.apiSpecies == null) add(ReviewFlag.NO_AI_CHECK)
}

/**
 * The line drawn over the evidence map: how far the nearest published record is, or why there is none to show.
 * [context] is null while the records load, or after they [failed] to load.
 */
fun nearestRecordText(speciesChosen: Boolean, hasLocation: Boolean, context: ReviewContext?, failed: Boolean): String = when {
    !speciesChosen -> "Choose a species to compare with published records"
    context == null && failed -> "Could not load the published records"
    context == null -> "Loading published records…"
    context.recordCount == 0 -> ReviewFlag.NO_RECORDS.text
    !hasLocation || context.nearestDistanceM == null ->
        "${context.recordCount} published ${if (context.recordCount == 1) "record" else "records"} · sighting has no location"
    else -> "Nearest record ${formatDistance(context.nearestDistanceM)}" +
        (context.nearestLabel?.let { " · " + it.removePrefix("Herbarium specimen · ") } ?: "") +
        (context.nearestYear?.let { ", $it" } ?: "")
}

/**
 * "Confirm · wild" puts a pin on the map, so it needs the evidence: a location captured with the photo, and the
 * surroundings photo the judgment is made from. The server enforces the same rule in `review_sighting`.
 */
fun canConfirmWild(s: SightingRow): Boolean =
    s.locationSource == LOCATION_GPS_AT_CAPTURE && s.latitude != null && s.longitude != null && s.contextImagePath != null

/** A distance in words: metres below 1 km, one decimal up to 100 km, whole kilometres beyond. */
fun formatDistance(meters: Double): String = when {
    meters < 1_000 -> "${meters.roundToInt()} m"
    meters < 100_000 -> "${(meters / 100).roundToInt() / 10.0} km"
    else -> "${(meters / 1_000).roundToInt()} km"
}

/** The plain-language label for a stored habitat value ("garden_pot" becomes "Garden or pot"). */
fun habitatLabel(value: String?): String = when (value) {
    "forest" -> "Forest"
    "roadside_field" -> "Roadside or field"
    "riverbank" -> "Riverbank"
    "garden_pot" -> "Garden or pot"
    else -> "Not given"
}

/** The reasons an expert can pick with one tap when asking for a retake or rejecting. */
val QUICK_REASONS = listOf("Blurry photo", "Plant not in frame", "Wrong plant part", "Not a plant", "Surroundings unclear")
