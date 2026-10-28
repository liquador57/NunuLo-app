package my.ums.nunulo.ui.library

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import my.ums.nunulo.data.repository.LibraryFilter
import my.ums.nunulo.data.repository.PART_KEYWORDS
import my.ums.nunulo.data.repository.CATEGORIES
import my.ums.nunulo.data.repository.AILMENT_GROUPS
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.theme.NunuColors

@Composable
fun LibraryScreen(vm: LibraryViewModel, onOpenPlant: (Long) -> Unit) {
    val query by vm.query.collectAsStateWithLifecycle()
    val plants by vm.plants.collectAsStateWithLifecycle()
    val recent by vm.recentSearches.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()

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
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isBlank() && recent.isNotEmpty()) item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                Text("Recent:", color = NunuColors.TextSecondary, fontSize = 12.sp)
                recent.forEach { r ->
                    androidx.compose.material3.AssistChip(onClick = { vm.query.value = r }, label = { Text(r, fontSize = 12.sp) })
                }
                androidx.compose.material3.TextButton(onClick = vm::clearSearches) { Text("Clear", fontSize = 12.sp) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChipRow("Type", CATEGORIES, filter.category) { vm.filter.value = filter.copy(category = it) }
                ChipRow("Part used", PART_KEYWORDS, filter.part) { vm.filter.value = filter.copy(part = it) }
                ChipRow("Used for", AILMENT_GROUPS, filter.ailment) { vm.filter.value = filter.copy(ailment = it) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.CheckCircle, null, tint = NunuColors.Success, modifier = Modifier.size(14.dp))
                Text("Works offline · ${plants.size} ${if (plants.size == 1) "plant" else "plants"} shown", color = NunuColors.Success, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (plants.isEmpty() && !filter.isEmpty) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No plants match these filters.", color = NunuColors.TextSecondary)
                    androidx.compose.material3.OutlinedButton(onClick = { vm.filter.value = LibraryFilter() }) { Text("Clear filters") }
                }
            }
        } else if (plants.isEmpty()) {
            item {
                Text(
                    if (query.isBlank()) "The library has not been downloaded yet. Connect to the internet once."
                    else "No plants match \"$query\".",
                    color = NunuColors.TextSecondary,
                )
            }
        }
        items(plants, key = { it.id }) { p ->
            PlantRow(
                title = p.localName,
                scientificName = p.scientificName,
                meta = listOfNotNull(p.family, if (p.isSample) "Sample entry" else "Cited").joinToString(" · "),
                imageUrl = p.imageUrl,
                onClick = { onOpenPlant(p.id) },
            )
        }
    }
}

@Composable
private fun ChipRow(label: String, options: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        Text(label, color = NunuColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(64.dp))
        options.forEach { o ->
            androidx.compose.material3.FilterChip(
                selected = o == selected,
                onClick = { onSelect(if (o == selected) null else o) },
                label = { Text(o, fontSize = 12.sp) },
            )
        }
    }
}
