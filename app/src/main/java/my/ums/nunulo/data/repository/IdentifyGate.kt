package my.ums.nunulo.data.repository

// How the app reads the identify gate's decision. The decision itself is made on the server
// (supabase/functions/identify/gate.ts); this file only turns the server's word into a Kotlin type.

/** What the server decided about a photo. */
enum class IdentifyKind {
    /** A plant, with at least one species suggestion. */
    IDENTIFIED,
    /** Not a plant: no species may be shown and nothing can be logged from the photo. */
    NOT_PLANT,
    /** A plant, but too unclear to name. An expert can still be asked. */
    UNSURE,
}

/**
 * Turns the reply's `outcome` text into an [IdentifyKind].
 *
 * It fails closed: a word this app version does not know, or "identified" with no candidates, becomes
 * [IdentifyKind.UNSURE], so the app never shows a species it was not clearly given. A reply with no outcome at
 * all comes from the older server version, which sent every suggestion, so it counts as identified when there
 * are candidates.
 */
fun identifyKindOf(outcome: String?, candidateCount: Int): IdentifyKind = when (outcome) {
    "not_plant" -> IdentifyKind.NOT_PLANT
    "identified", null -> if (candidateCount > 0) IdentifyKind.IDENTIFIED else IdentifyKind.UNSURE
    else -> IdentifyKind.UNSURE
}
