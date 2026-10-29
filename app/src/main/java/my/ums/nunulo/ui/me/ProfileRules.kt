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
