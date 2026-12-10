package my.ums.nunulo.data.repository

import kotlinx.coroutines.delay
import my.ums.nunulo.data.local.PendingSightingEntity

// Plain rules about library text, the sighting upload queue and retries, kept free of Android so they can be
// unit-tested (LibraryRulesTest, MustFixesTest, ReviewFixesTest).

/** Hybrid names may come back as "Hibiscus × rosa-sinensis"; this gives "Hibiscus rosa-sinensis". */
fun normalizeSpeciesName(raw: String): String =
    raw.replace("×", " ").replace(Regex("\\s+"), " ").trim()

/** Splits a comma-separated field into trimmed, non-blank, distinct (ignoring case) items, keeping order. */
fun parseList(csv: String?): List<String> =
    csv.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/**
 * The words for a library entry's review status. [reviewedByLabel] is who signed it off (null = nobody yet).
 * A sign-off by a demo placeholder account is never called "Expert-reviewed".
 */
fun reviewPillText(reviewedByLabel: String?, isDemo: Boolean): String = when {
    reviewedByLabel == null -> "Cited · awaiting expert review"
    isDemo -> "Demo review (placeholder)"
    else -> "Expert-reviewed"
}

/** True when a real (non-demo) expert has signed the entry off. */
fun isExpertReviewed(reviewedByLabel: String?, isDemo: Boolean): Boolean = reviewedByLabel != null && !isDemo

/** A queued sighting can be discarded on the phone only before its photo starts uploading. */
fun canDiscard(item: PendingSightingEntity): Boolean = item.uploadedPath == null

/** Text limits enforced by the database (name_variants, community_claims); the form uses the same numbers. */
object FieldLimits {
    const val DISTRICT = 80
    const val LOCAL_NAME = 80
    const val SOURCE_PERSON = 120
    const val CLAIM = 1000
}

/** The steps of uploading one queued sighting, in order (see SightingRepository.uploadOne). */
enum class UploadStep { PHOTO, CONTEXT_PHOTO, SIGHTING, NAME, CLAIM }

/** What is still to do for a queued sighting; finished steps are recorded on the row, so a retry never repeats one. */
fun remainingUploadSteps(item: PendingSightingEntity): List<UploadStep> = buildList {
    if (item.uploadedPath == null) add(UploadStep.PHOTO)
    // The surroundings photo (version 2.0.0). A sighting queued by an older app has none and skips this step.
    if (item.contextPhotoPath != null && item.uploadedContextPath == null) add(UploadStep.CONTEXT_PHOTO)
    if (item.serverSightingId == null) add(UploadStep.SIGHTING)
    if (item.plantId != null && item.localName != null && !item.nameSaved) add(UploadStep.NAME)
    if (item.claimText != null && !item.claimSaved) add(UploadStep.CLAIM)
}

/** Runs [block], retrying after each delay in [delaysMs] while it fails. */
suspend fun <T> retrying(delaysMs: List<Long>, block: suspend () -> T): Result<T> {
    var last = runCatching { block() }
    for (d in delaysMs) {
        if (last.isSuccess) break
        delay(d)
        last = runCatching { block() }
    }
    return last
}

/** [text] for a SQL LIKE search with `ESCAPE '!'`, so "%" and "_" mean themselves instead of "anything". */
fun escapeLike(text: String): String = text.replace("!", "!!").replace("%", "!%").replace("_", "!_")
