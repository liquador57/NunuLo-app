package my.ums.nunulo.ui.admin

import my.ums.nunulo.ui.theme.NunuType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// The Sources tab of the admin screen: the list of published sources (citations) behind library
// entries, and the dialog for editing one. New sources are added from the plant edit form.

/**
 * Admin → Sources: every published source, with edit, and delete for admins only
 * (experts can curate sources but the database also refuses deletes from them).
 */
fun LazyListScope.sourcesTab(vm: AdminViewModel, onEdit: (CitationDto) -> Unit, onDelete: (CitationDto) -> Unit) {
    if (vm.citations.isEmpty()) {
        item { Text("No sources yet. Add them from a plant's edit screen.", color = NunuColors.TextSecondary) }
    }
    items(vm.citations, key = { it.id }) { c ->
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("${c.author} (${c.year})", style = NunuType.bodyStrong)
                    Text(c.title, style = NunuType.body)
                    c.journalOrDoi?.let { Text(it, style = NunuType.small, color = NunuColors.TextSecondary) }
                }
                TextButton(onClick = { onEdit(c) }) { Text("Edit") }
                if (vm.isAdmin) TextButton(onClick = { onDelete(c) }) { Text("Delete", color = NunuColors.Danger) }
            }
        }
    }
}

/**
 * Dialog to edit a source. The fields are local UI state seeded from [citation]; the raw text is
 * handed to [onSave], and the ViewModel validates it (so a bad year keeps the dialog open).
 */
@Composable
fun CitationEditDialog(
    citation: CitationDto,
    onSave: (author: String, year: String, title: String, journal: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var author by remember { mutableStateOf(citation.author) }
    var year by remember { mutableStateOf(citation.year.toString()) }
    var title by remember { mutableStateOf(citation.title) }
    var journal by remember { mutableStateOf(citation.journalOrDoi.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit source") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Author(s)", author) { author = it }
                Field("Year", year) { year = it }
                Field("Title", title, multi = true) { title = it }
                Field("Journal, book or DOI", journal) { journal = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(author, year, title, journal) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
