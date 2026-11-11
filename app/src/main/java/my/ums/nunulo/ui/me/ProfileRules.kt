package my.ums.nunulo.ui.me

// Plain profile rules with no Android code, so they can be unit-tested on the JVM (see ProfileRulesTest).
// Used by AppViewModel before a display-name change is sent to Supabase.

/** Longest display name allowed (after trimming). */
private const val MAX_DISPLAY_NAME_LENGTH = 40

/** The error to show for a display name, or null if it can be saved (trimmed, 1–40 characters). */
fun validateDisplayName(raw: String): String? {
    val name = raw.trim()
    return when {
        name.isEmpty() -> "Enter your name."
        name.length > MAX_DISPLAY_NAME_LENGTH -> "Use 40 characters or fewer."
        else -> null
    }
}

/** One or two capital letters for the profile circle: first letters of the first and last word of [name]. */
fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when (words.size) {
        0 -> "?"
        1 -> words[0].take(1).uppercase()
        else -> (words.first().take(1) + words.last().take(1)).uppercase()
    }
}
