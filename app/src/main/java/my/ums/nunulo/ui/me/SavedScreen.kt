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

class SavedViewModel(private val repo: WorkspaceRepository) : ViewModel() {
    val saved = repo.saved.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    var offline by mutableStateOf(false)
        private set

    fun sync() {
        viewModelScope.launch { offline = repo.sync().isFailure }
    }

    fun setNote(plantId: Long, note: String) = viewModelScope.launch { repo.setNote(plantId, note) }
    fun remove(plantId: Long) = viewModelScope.launch { repo.toggle(plantId) }
}

@Composable
fun SavedScreen(vm: SavedViewModel, onBack: () -> Unit, onOpenPlant: (Long) -> Unit) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SavedPlant?>(null) }
    LaunchedEffect(Unit) { vm.sync() }

    editing?.let { item ->
        var note by remember(item.plant.id) { mutableStateOf(item.note.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Field note: ${item.plant.localName}") },
            text = {
                OutlinedTextField(note, { if (it.length <= 1000) note = it }, minLines = 3,
                    placeholder = { Text("Where you saw it, what it looked like…") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = { TextButton(onClick = { vm.setNote(item.plant.id, note); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Saved plants", onBack = onBack) }
        if (vm.offline) item {
            Text("Offline. Changes are kept on this phone and sync later.", color = NunuColors.TextSecondary, fontSize = 13.sp)
        }
        if (saved.isEmpty()) item {
            Text("Nothing saved yet. Tap the bookmark on a plant profile to keep it here.", color = NunuColors.TextSecondary)
        }
        items(saved, key = { it.plant.id }) { s ->
            SectionCard {
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        TextButton(onClick = { onOpenPlant(s.plant.id) }, contentPadding = PaddingValues(0.dp)) {
                            Text(s.plant.localName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        }
                        Text(s.plant.scientificName, fontStyle = FontStyle.Italic, color = NunuColors.TextSecondary, fontSize = 13.sp)
                        Text(s.note ?: "No note", fontSize = 14.sp,
                            color = if (s.note == null) NunuColors.TextSecondary else NunuColors.Text)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editing = s }) { Text(if (s.note == null) "Add note" else "Edit note") }
                    TextButton(onClick = { vm.remove(s.plant.id) }) { Text("Remove", color = NunuColors.Danger) }
                }
            }
        }
    }
}
