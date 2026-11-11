package my.ums.nunulo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// Labelled rows for menus (the Me screen) and the step indicator for multi-step flows. Rows show an icon and
// words, so nothing depends on remembering where a feature lives (Nielsen heuristic 6).

/** A small heading with a white card of [MenuRow]s under it. */
@Composable
fun MenuGroup(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.xs)) {
        Text(label, style = NunuType.small, color = NunuColors.TextSecondary)
        SectionCardPlain { content() }
    }
}

/**
 * One tappable row: icon, [title], optional [subtitle], optional [badge] (e.g. "2 new"), and a chevron.
 * [tint] colours the icon and title; use the danger colour for destructive rows.
 */
@Composable
fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    tint: Color = NunuColors.Text,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NunuSpace.m),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH)
            .clickable(onClick = onClick)
            .padding(horizontal = NunuSpace.l, vertical = NunuSpace.s),
    ) {
        Icon(icon, contentDescription = null, tint = if (tint == NunuColors.Text) NunuColors.Primary else tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = NunuType.body, color = tint)
            if (subtitle != null) Text(subtitle, style = NunuType.small, color = NunuColors.TextSecondary)
        }
        if (badge != null) Pill(badge, NunuColors.DangerSoft, NunuColors.Danger)
        if (showChevron) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NunuColors.TextSecondary)
        }
    }
}

/**
 * Shows where the user is in a multi-step flow: done steps get a tick, the [current] step (0-based) is filled,
 * later steps are outlined. Each chip has a number and a word, never colour alone.
 */
@Composable
fun StepIndicator(current: Int, labels: List<String>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        labels.forEachIndexed { index, label ->
            val (bg, fg) = when {
                index < current -> NunuColors.PrimarySoft to NunuColors.Primary
                index == current -> NunuColors.Primary to Color.White
                else -> NunuColors.Surface to NunuColors.TextSecondary
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs),
                modifier = Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                if (index < current) {
                    Icon(Icons.Filled.Check, contentDescription = "Done", tint = fg, modifier = Modifier.size(14.dp))
                    Text(label, style = NunuType.small, color = fg)
                } else {
                    Text("${index + 1} $label", style = NunuType.small, color = fg)
                }
            }
        }
    }
}
