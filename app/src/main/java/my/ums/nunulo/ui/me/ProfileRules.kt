package my.ums.nunulo.ui.me

/** The error to show for a display name, or null if it can be saved (trimmed, 1–40 characters). */
fun validateDisplayName(raw: String): String? {
    val name = raw.trim()
    return when {
        name.isEmpty() -> "Enter your name."
        name.length > 40 -> "Use 40 characters or fewer."
        else -> null
    }
}
