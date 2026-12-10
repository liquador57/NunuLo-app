package my.ums.nunulo.ui.admin

import java.time.LocalDate

// The checks on the add / edit plant form. No Compose code, so they can be unit-tested (PlantFormRulesTest).
// Every wrong field is reported at once and each message is shown beside its own field, so the curator fixes
// the whole form in one pass instead of one error per tap on Save.

/** The fields of the plant form that can be wrong. */
enum class PlantField { LOCAL_NAME, SCIENTIFIC_NAME, WARNINGS, SOURCES, IMAGE_URL, IMAGE_CREDIT, IMAGE_FOCUS }

/**
 * The problems with the form, as field → message; empty when it can be saved.
 * [linkedSources] is how many published sources are ticked. A real entry must be traceable to at least one;
 * only an entry marked as a sample ([isSample]) may have none.
 */
fun plantFormErrors(
    localName: String,
    scientificName: String,
    warnings: String,
    isSample: Boolean,
    linkedSources: Int,
    imageUrl: String,
    imageCredit: String,
    imageFocus: String = "",
): Map<PlantField, String> = buildMap {
    if (localName.isBlank()) put(PlantField.LOCAL_NAME, "Enter the Kadazan-Dusun (local) name.")
    if (scientificName.isBlank()) put(PlantField.SCIENTIFIC_NAME, "Enter the scientific name.")
    if (warnings.isBlank()) {
        put(PlantField.WARNINGS, "Copy the warnings from the cited source, or write \"None recorded in source\".")
    }
    if (!isSample && linkedSources == 0) {
        put(PlantField.SOURCES, "Tick at least one published source, or tick \"Sample entry\" above.")
    }
    if (imageUrl.isNotBlank() && !imageUrl.trim().startsWith("https://")) {
        put(PlantField.IMAGE_URL, "The photo link must start with https://")
    } else if (imageUrl.isNotBlank() && imageCredit.isBlank()) {
        put(PlantField.IMAGE_CREDIT, "Add the photo credit (author, licence and source).")
    }
    if (imageFocus.isNotBlank() && parsePhotoFocus(imageFocus) == null) {
        put(PlantField.IMAGE_FOCUS, "Enter a number from 0 (top) to 1 (bottom), or leave it empty.")
    }
}

/** A source's publication year, or null when [text] is not a year from 1800 to [currentYear]. */
fun parseSourceYear(text: String, currentYear: Int = LocalDate.now().year): Int? =
    text.trim().toIntOrNull()?.takeIf { it in EARLIEST_SOURCE_YEAR..currentYear }

/** What is wrong with a new source typed into the plant form, or null when it can be added. */
fun newSourceError(author: String, title: String, year: String, currentYear: Int = LocalDate.now().year): String? = when {
    author.isBlank() || title.isBlank() -> "Enter at least the author and title of the source."
    parseSourceYear(year, currentYear) == null -> "Enter the year it was published, from $EARLIEST_SOURCE_YEAR to $currentYear."
    else -> null
}

/** The photo focus typed in the form, or null when it is blank, not a number, or outside 0–1. */
fun parsePhotoFocus(text: String): Float? = text.trim().toFloatOrNull()?.takeIf { it in 0f..1f }
