package my.ums.nunulo.ui.sightings

import my.ums.nunulo.data.repository.LOCATION_GPS_AT_CAPTURE
import my.ums.nunulo.data.repository.LocationFix
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.data.repository.locationSourceOf
import java.io.File

// Rules for the "Log a sighting" steps, with no Compose code so they can be unit-tested (LogSightingRulesTest).
// The Continue button is disabled with the reason shown, instead of failing after the tap (Nielsen heuristic 5).

/** The steps of logging a sighting, in order. [label] is the word shown in the step indicator. */
enum class LogStep(val label: String) {
    PHOTOS("Photos"), WHERE("Where"), KNOWLEDGE("Knowledge"), SEND("Send")
}

/** The four answers to "Where is it growing?". [value] is what the database stores. */
enum class Habitat(val value: String, val label: String) {
    FOREST("forest", "Forest"),
    ROADSIDE_FIELD("roadside_field", "Roadside or field"),
    RIVERBANK("riverbank", "Riverbank"),
    GARDEN_POT("garden_pot", "Garden or pot"),
}

/** Everything the user enters while logging a sighting. */
data class LogForm(
    /** The second, wider photo showing where the plant is growing. */
    val contextPhoto: File?,
    /** A [Habitat.value], or null until the user has chosen. */
    val habitat: String?,
    /** Show only a rough area on the public map. */
    val blur: Boolean,
    val localName: String,
    val district: String,
    /** The user tapped "I want to share a traditional use of this plant"; until then the use fields stay hidden. */
    val shareUse: Boolean = false,
    /** Where the user learned the use: [UseSource.SELF], [UseSource.OTHER], or null until they choose. */
    val useSource: UseSource? = null,
    /** The knowledge holder who shared the use (only when [useSource] is OTHER); naming them needs their consent. */
    val sourcePerson: String,
    val consent: Boolean,
    val claim: String,
)

/** Where the traditional use being shared comes from. */
enum class UseSource(val label: String) {
    SELF("From my own knowledge"),
    OTHER("Someone else shared it with me"),
}

/** The use text to send: nothing unless the user chose to share one. */
fun claimToSend(form: LogForm): String = if (form.shareUse) form.claim.trim() else ""

/** The knowledge holder to send: only when the use came from someone else. */
fun sourcePersonToSend(form: LogForm): String =
    if (form.shareUse && form.useSource == UseSource.OTHER) form.sourcePerson.trim() else ""

/**
 * Why the user cannot continue from [step], as a message to show, or null when they can.
 * The Send step checks every earlier step again, so nothing incomplete can be sent.
 */
fun blockReason(step: LogStep, form: LogForm): String? = when (step) {
    LogStep.PHOTOS -> if (form.contextPhoto == null) "Add a photo of the surroundings." else null
    LogStep.WHERE -> if (form.habitat == null) "Choose where it is growing." else null
    // Indigenous knowledge belongs to its community: a person is never named without having agreed to it.
    LogStep.KNOWLEDGE -> when {
        !form.shareUse -> null
        form.claim.isBlank() -> "Describe the traditional use, or tap \"Don't share a use\"."
        form.useSource == null -> "Choose where you learned this use."
        form.useSource == UseSource.OTHER && form.sourcePerson.isBlank() -> "Enter the name of the person who shared it."
        form.useSource == UseSource.OTHER && !form.consent -> "Tick the box to confirm they agreed to be named."
        else -> null
    }
    LogStep.SEND -> listOf(LogStep.PHOTOS, LogStep.WHERE, LogStep.KNOWLEDGE).firstNotNullOfOrNull { blockReason(it, form) }
}

/**
 * The local name to send to the experts, or null when there is none to suggest. A suggestion only makes sense for
 * a plant in the library, and only if it really differs from [libraryName] (not just in spaces or capitals).
 */
fun localNameToSuggest(typed: String, libraryName: String?): String? =
    typed.trim().takeIf { libraryName != null && it.isNotEmpty() && !it.equals(libraryName.trim(), ignoreCase = true) }

/**
 * Whether this sighting could appear on the map if an expert confirms it is growing wild. It needs a location
 * captured with a camera photo, and it must not be a plant the user says is in a garden or pot.
 * (The final decision is always the expert's; this only tells the user what to expect.)
 */
fun willBeMapped(source: PhotoSource, fix: LocationFix?, habitat: String?): Boolean =
    locationSourceOf(source, fix) == LOCATION_GPS_AT_CAPTURE && habitat != Habitat.GARDEN_POT.value
