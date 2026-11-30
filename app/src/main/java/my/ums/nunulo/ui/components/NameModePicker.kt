package my.ums.nunulo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.NameMode
import my.ums.nunulo.data.repository.ShownName
import my.ums.nunulo.data.repository.shownName
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.NunuType

// The plant-name setting in the UI. NunuLoNavHost provides the current NameMode to every screen through
// LocalNameMode (so no ViewModel needs to carry it) and the way to change it through LocalSetNameMode.
// The rules for which name is shown are in data/repository/PlantNames.kt.

/** The plant-name setting every screen reads. English unless the user picked another. */
val LocalNameMode = compositionLocalOf { NameMode.ENGLISH }

/** Saves a new plant-name setting (NameModeStore.set). */
val LocalSetNameMode = staticCompositionLocalOf<(NameMode) -> Unit> { {} }

/** This plant's name under the current setting. */
@Composable
fun PlantEntity.shown(): ShownName = shownName(localName, scientificName, commonName, LocalNameMode.current)

/**
 * A dropdown to choose how plant names are shown. [compact] is the small version for the Library toolbar.
 * Every choice is at least 48 dp tall.
 */
@Composable
fun NameModePicker(mode: NameMode, onPick: (NameMode) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.wrapContentSize(Alignment.TopStart)) {
        Surface(
            onClick = { open = true },
            shape = NunuShapes.pill,
            color = NunuColors.LeafSoft,
            contentColor = NunuColors.Deep,
            modifier = Modifier.heightIn(min = MIN_TOUCH),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(start = 14.dp, end = 8.dp),
            ) {
                Text(
                    if (compact) mode.label.substringBefore(" (") else mode.label,
                    style = if (compact) NunuType.small.copy(fontWeight = FontWeight.SemiBold) else NunuType.bodyStrong,
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Change how plant names are shown")
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            NameMode.entries.forEach { m ->
                DropdownMenuItem(
                    text = { Text(m.label, style = if (m == mode) NunuType.bodyStrong else NunuType.body) },
                    onClick = { onPick(m); open = false },
                    modifier = Modifier.heightIn(min = MIN_TOUCH),
                )
            }
        }
    }
}

/**
 * A plant name as chosen by the setting: italic when it is a scientific name, and followed by a small
 * "local name" tag when the chosen kind of name does not exist for this plant and its traditional name is shown.
 */
@Composable
fun PlantNameText(name: ShownName, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        Text(
            name.text,
            style = style,
            color = color,
            fontStyle = if (name.italic) FontStyle.Italic else FontStyle.Normal,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (name.isFallback) {
            Text(
                "local name",
                style = NunuType.small,
                color = NunuColors.TextSecondary,
                modifier = Modifier.background(NunuColors.Page, NunuShapes.pill).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
