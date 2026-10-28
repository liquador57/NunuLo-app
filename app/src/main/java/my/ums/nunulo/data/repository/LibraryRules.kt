package my.ums.nunulo.data.repository

/** Plain rules about library text, kept free of Android so they can be unit-tested. */

/** Hybrid names may come back as "Hibiscus × rosa-sinensis"; this gives "Hibiscus rosa-sinensis". */
fun normalizeSpeciesName(raw: String): String =
    raw.replace("×", " ").replace(Regex("\\s+"), " ").trim()

/** Splits a comma-separated field into trimmed, non-blank, distinct (ignoring case) items, keeping order. */
fun parseList(csv: String?): List<String> =
    csv.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** A queued sighting can be discarded on the phone only before its photo starts uploading. */
fun canDiscard(item: my.ums.nunulo.data.local.PendingSightingEntity): Boolean = item.uploadedPath == null
