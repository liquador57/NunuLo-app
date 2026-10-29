package my.ums.nunulo.ui.admin

import java.util.Locale
import kotlin.math.roundToInt

// Plain text formatting for the admin Analytics tab. Kept free of Android and Compose code so it can be
// checked by fast JVM unit tests (AnalyticsFormatTest).

/** Shown when there is nothing to measure yet. */
private const val NO_VALUE = "—"

/**
 * A review turnaround in hours, as minutes (under 1 h), hours (under 2 days) or days.
 * Locale.US keeps the decimal point a "." whatever language the phone uses.
 */
fun formatHours(h: Double?): String = when {
    h == null -> NO_VALUE
    h < 1 -> "${(h * 60).roundToInt()} min"
    h < 48 -> String.format(Locale.US, "%.1f h", h)
    else -> String.format(Locale.US, "%.1f days", h / 24)
}

/** "67% (2 of 3)", or "—" when there is nothing to measure (avoids dividing by zero). */
fun formatPercent(matched: Int, total: Int): String =
    if (total == 0) NO_VALUE else "${(matched * 100.0 / total).roundToInt()}% ($matched of $total)"
