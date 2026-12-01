package my.ums.nunulo.ui.library

import androidx.compose.foundation.layout.offset
import my.ums.nunulo.ui.theme.LeafCorner
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.Motion
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import my.ums.nunulo.ui.theme.rowEnter
import my.ums.nunulo.ui.theme.rememberListIntro
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.remember
import my.ums.nunulo.data.repository.parseCommonNames
import my.ums.nunulo.data.repository.shownName
import my.ums.nunulo.ui.components.photoAlignment
import my.ums.nunulo.ui.components.shown
import my.ums.nunulo.ui.components.NameModePicker
import my.ums.nunulo.ui.components.LocalSetNameMode
import my.ums.nunulo.ui.components.LocalNameMode
import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.theme.MIN_TOUCH
import androidx.compose.material3.InputChip
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.reviewPillText
import my.ums.nunulo.data.repository.AILMENT_GROUPS
import my.ums.nunulo.data.repository.CATEGORIES
import my.ums.nunulo.data.repository.LibraryFilter
import my.ums.nunulo.data.repository.PART_KEYWORDS
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.theme.NunuColors

// Library tab: search box, recent searches, filter chips and the list of plants from the offline (Room) library.
// State flow: LibraryViewModel StateFlows → collectAsStateWithLifecycle() → this LazyColumn. Typing and chip taps
// write straight back into the ViewModel's MutableStateFlows, which re-runs the search.

/** The searchable plant list. Works fully offline once the library has been synced once. */
@Composable
fun LibraryScreen(vm: LibraryViewModel, onOpenPlant: (Long) -> Unit) {
    val query by vm.query.collectAsStateWithLifecycle()
    val plants by vm.plants.collectAsStateWithLifecycle()
    val recent by vm.recentSearches.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()

    // Plants are listed A to Z by the name the setting shows (English by default).
    val nameMode = LocalNameMode.current
    val sorted = remember(plants, nameMode) {
        plants.sortedBy { shownName(it.localName, it.scientificName, it.commonName, nameMode).text.lowercase() }
    }
    val intro = rememberListIntro()
    // A pale leaf in the top corner; the list scrolls over it.
    Box(Modifier.fillMaxSize()) {
    LeafCorner(Modifier.align(Alignment.TopEnd).offset(x = 50.dp, y = (-30).dp).size(170.dp))
    // LazyColumn only composes the rows on screen, so a long library scrolls smoothly.
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Library") }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                placeholder = { Text("Search name, use or ailment") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = NunuShapes.pill,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isBlank() && recent.isNotEmpty()) {
            item {
                RecentSearchesRow(recent, onPick = { vm.query.value = it }, onClear = vm::clearSearches)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChipRow("Type", CATEGORIES, filter.category) { vm.filter.value = filter.copy(category = it) }
                ChipRow("Part used", PART_KEYWORDS, filter.part) { vm.filter.value = filter.copy(part = it) }
                ChipRow("Used for", AILMENT_GROUPS, filter.ailment) { vm.filter.value = filter.copy(ailment = it) }
            }
        }
        if (!filter.isEmpty) {
            item { ActiveFilters(filter, onChange = { vm.filter.value = it }) }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OfflineCountLine(plants.size, Modifier.weight(1f))
                NameModePicker(nameMode, LocalSetNameMode.current, compact = true)
            }
        }
        if (plants.isEmpty()) {
            item { EmptyMessage(query, filter, onClearFilters = { vm.filter.value = LibraryFilter() }) }
        }
        // Stable keys let Compose keep each row's state when the list is re-filtered.
        // contentType: plant rows are reused for each other, not for the header items above.
        itemsIndexed(sorted, key = { _, p -> p.id }, contentType = { _, _ -> "plant" }) { i, p ->
            Box(Modifier.rowEnter(i, intro)) { LibraryPlantRow(p, onOpenPlant) }
        }
    }
    }
}

@Composable
private fun RecentSearchesRow(recent: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        Text("Recent:", style = NunuType.small, color = NunuColors.TextSecondary)
        recent.forEach { r ->
            AssistChip(onClick = { onPick(r) }, label = { Text(r, style = NunuType.small) }, modifier = Modifier.heightIn(min = MIN_TOUCH))
        }
        TextButton(onClick = onClear) { Text("Clear", style = NunuType.small) }
    }
}

@Composable
private fun OfflineCountLine(count: Int, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Icon(Icons.Filled.CheckCircle, null, tint = NunuColors.Success, modifier = Modifier.size(16.dp))
        Text(
            "Works offline · $count ${if (count == 1) "plant" else "plants"} shown",
            style = NunuType.small, color = NunuColors.Success, fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * Explains an empty list. Three causes: filters exclude everything, the search text matches nothing, or the
 * library was never downloaded (blank search and no filters but still empty).
 */
@Composable
private fun EmptyMessage(query: String, filter: LibraryFilter, onClearFilters: () -> Unit) {
    if (!filter.isEmpty) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No plants match these filters.", color = NunuColors.TextSecondary)
            OutlinedButton(onClick = onClearFilters) { Text("Clear filters") }
        }
    } else {
        Text(
            if (query.isBlank()) "The library has not been downloaded yet. Connect to the internet once."
            else "No plants match \"$query\".",
            color = NunuColors.TextSecondary,
        )
    }
}

@Composable
private fun LibraryPlantRow(p: PlantEntity, onOpenPlant: (Long) -> Unit) {
    val name = p.shown()
    PlantRow(
        title = p.localName,
        // Under "Scientific" the second line gives the everyday name instead (English, else the traditional one).
        scientificName = if (name.italic) parseCommonNames(p.commonName).english ?: p.localName else p.scientificName,
        meta = if (p.isSample) "Sample entry" else reviewPillText(p.reviewedByLabel, p.reviewIsDemo),
        imageUrl = p.imageUrl,
        imageAlignment = photoAlignment(p.imageFocusY),
        name = name,
        onClick = { onOpenPlant(p.id) },
    )
}

/** One horizontal row of filter chips. Tapping the selected chip again clears that filter (sends null). */
@Composable
private fun ChipRow(label: String, options: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        Text(label, style = NunuType.small, color = NunuColors.TextSecondary, modifier = Modifier.width(72.dp))
        options.forEach { o ->
            val on = o == selected
            // Selecting a chip crossfades its colours (Motion.CHIP) instead of switching instantly.
            val fill by animateColorAsState(if (on) NunuColors.LeafSoft else NunuColors.Surface, tween(Motion.CHIP), label = "chip")
            val ink by animateColorAsState(if (on) NunuColors.Deep else NunuColors.Text, tween(Motion.CHIP), label = "chipText")
            FilterChip(
                selected = on,
                onClick = { onSelect(if (on) null else o) },
                label = { Text(o, style = NunuType.small) },
                shape = NunuShapes.pill,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = fill, selectedContainerColor = fill,
                    labelColor = ink, selectedLabelColor = ink, selectedLeadingIconColor = ink,
                ),
                modifier = Modifier.heightIn(min = MIN_TOUCH),
            )
        }
    }
}

/**
 * The filters that are on, each as a chip with an "x" to remove it, and one "Clear all". The user can always see
 * why the list is short and undo it in one tap (Nielsen heuristics 1 and 3).
 */
@Composable
private fun ActiveFilters(filter: LibraryFilter, onChange: (LibraryFilter) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        Text("Showing:", style = NunuType.small, color = NunuColors.TextSecondary)
        filter.category?.let { RemovableChip(it) { onChange(filter.copy(category = null)) } }
        filter.part?.let { RemovableChip(it) { onChange(filter.copy(part = null)) } }
        filter.ailment?.let { RemovableChip(it) { onChange(filter.copy(ailment = null)) } }
        TextButton(onClick = { onChange(LibraryFilter()) }) { Text("Clear all", style = NunuType.small) }
    }
}

@Composable
private fun RemovableChip(text: String, onRemove: () -> Unit) {
    InputChip(
        selected = true, onClick = onRemove, label = { Text(text, style = NunuType.small) },
        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove filter $text", modifier = Modifier.size(18.dp)) },
        modifier = Modifier.heightIn(min = MIN_TOUCH),
    )
}
