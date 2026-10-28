package my.ums.nunulo.ui.admin

import java.util.Locale
import kotlin.math.roundToInt

/** A review turnaround in hours, as minutes, hours or days. */
fun formatHours(h: Double?): String = when {
    h == null -> "—"
    h < 1 -> "${(h * 60).roundToInt()} min"
    h < 48 -> String.format(Locale.US, "%.1f h", h)
    else -> String.format(Locale.US, "%.1f days", h / 24)
}

/** "67% (2 of 3)", or "—" when there is nothing to measure. */
fun formatPercent(matched: Int, total: Int): String =
    if (total == 0) "—" else "${(matched * 100.0 / total).roundToInt()}% ($matched of $total)"
