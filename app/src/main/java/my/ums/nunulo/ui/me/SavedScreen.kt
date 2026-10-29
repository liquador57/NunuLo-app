package my.ums.nunulo.ui.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.SavedPlant
import my.ums.nunulo.data.repository.WorkspaceRepository
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// Saved plants: the user's bookmarked plants with a private field note each. Saved items live in Room first
// (offline-first) and are synced to Supabase by WorkspaceRepository. State flow: repo.saved (Room Flow) →
// SavedViewModel.saved (StateFlow) → collectAsStateWithLifecycle() → the list below.

/** Longest field note the dialog accepts; extra typing is ignored. */
private const val MAX_NOTE_LENGTH = 1000

/**
 * Bookmarked plants and their notes. Edits go to Room straight away, so they work offline; [sync] pushes and
 * pulls changes when online and sets [offline] if it could not reach the server.
 */
class SavedViewModel(private val repo: WorkspaceRepository) : ViewModel() {
    val saved = repo.saved.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    var offline by mutableStateOf(false)
        private set

    fun sync() {
        viewModelScope.launch { offline = repo.sync().isFailure }
    }

    fun setNote(plantId: Long, note: String) = viewModelScope.launch { repo.setNote(plantId, note) }

    /** Un-bookmarks the plant (toggle on an already-saved plant removes it). */
    fun remove(plantId: Long) = viewModelScope.launch { repo.toggle(plantId) }
}

/** Saved plants screen. Syncs once on each visit, then shows whatever is in Room. */
@Composable
fun SavedScreen(vm: SavedViewModel, onBack: () -> Unit, onOpenPlant: (Long) -> Unit) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    // The item whose note dialog is open, or null when no dialog is shown.
    var editing by remember { mutableStateOf<SavedPlant?>(null) }
    LaunchedEffect(Unit) { vm.sync() }

    editing?.let { item ->
        NoteDialog(
            item = item,
            onSave = { note -> vm.setNote(item.plant.id, note); editing = null },
            onDismiss = { editing = null },
        )
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Saved plants", onBack = onBack) }
        if (vm.offline) {
            item {
                Text("Offline. Changes are kept on this phone and sync later.", color = NunuColors.TextSecondary, fontSize = 13.sp)
            }
        }
        if (saved.isEmpty()) {
            item {
                Text("Nothing saved yet. Tap the bookmark on a plant profile to keep it here.", color = NunuColors.TextSecondary)
            }
        }
        items(saved, key = { it.plant.id }) { s ->
            SavedPlantCard(
                item = s,
                onOpen = { onOpenPlant(s.plant.id) },
                onEditNote = { editing = s },
                onRemove = { vm.remove(s.plant.id) },
            )
        }
    }
}

@Composable
private fun SavedPlantCard(item: SavedPlant, onOpen: () -> Unit, onEditNote: () -> Unit, onRemove: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                TextButton(onClick = onOpen, contentPadding = PaddingValues(0.dp)) {
                    Text(item.plant.localName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
                Text(item.plant.scientificName, fontStyle = FontStyle.Italic, color = NunuColors.TextSecondary, fontSize = 13.sp)
                Text(
                    item.note ?: "No note", fontSize = 14.sp,
                    color = if (item.note == null) NunuColors.TextSecondary else NunuColors.Text,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onEditNote) { Text(if (item.note == null) "Add note" else "Edit note") }
            TextButton(onClick = onRemove) { Text("Remove", color = NunuColors.Danger) }
        }
    }
}

/**
 * Edits one plant's note. The draft text is local to the dialog and starts from the saved note each time the
 * dialog opens (the dialog leaves the screen when closed, so its `remember` starts fresh). Nothing is saved until
 * "Save" is pressed.
 */
@Composable
private fun NoteDialog(item: SavedPlant, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var note by remember(item.plant.id) { mutableStateOf(item.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Field note: ${item.plant.localName}") },
        text = {
            OutlinedTextField(
                note, { if (it.length <= MAX_NOTE_LENGTH) note = it }, minLines = 3,
                placeholder = { Text("Where you saw it, what it looked like…") }, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(note) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
