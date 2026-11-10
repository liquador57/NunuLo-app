package my.ums.nunulo.ui.components

// Plain-word rules shared by every screen (Nielsen heuristic 2: speak the user's language). They are ordinary
// functions with no Compose code, so they can be unit-tested (UiRulesTest).

/**
 * The words shown for a sighting's status. [status] is the database value; [isWild] is the expert's decision
 * for a confirmed sighting (null for sightings confirmed before version 2.0.0, or not yet reviewed).
 */
fun sightingStatusText(status: String, isWild: Boolean?): String = when (status) {
    "pending" -> "Waiting for an expert"
    "confirmed" -> when (isWild) {
        true -> "Confirmed · on the map"
        false -> "Confirmed · cultivated, not mapped"
        null -> "Confirmed"
    }
    "retake_requested" -> "Retake needed"
    "rejected" -> "Not accepted"
    else -> status
}

/** From this confidence the best match reads "Very likely". */
const val VERY_LIKELY_FROM = 0.8
/** From this confidence the best match reads "Likely"; below it, "Possible". */
const val LIKELY_FROM = 0.5

/** Turns an AI confidence (0 to 1) into a word, shown beside the percentage. */
fun confidenceWords(probability: Double): String = when {
    probability >= VERY_LIKELY_FROM -> "Very likely"
    probability >= LIKELY_FROM -> "Likely"
    else -> "Possible"
}
