package my.ums.nunulo.ui.sightings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.Text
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
import my.ums.nunulo.data.repository.MySighting
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.LeafThumb
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.components.StatusChip
import my.ums.nunulo.ui.components.rememberCamera
import my.ums.nunulo.ui.theme.NunuColors
import java.io.File

class MySightingsViewModel(private val repo: SightingRepository) : ViewModel() {
    var items by mutableStateOf<List<MySighting>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    val pendingUploads = repo.pendingCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val queued = repo.pendingItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun withdraw(sightingId: Long) {
        viewModelScope.launch {
            repo.withdraw(sightingId)
                .onSuccess { message = "Sighting withdrawn. 10 points were taken back."; load() }
                .onFailure { message = "Could not withdraw it. It may already have been reviewed, or you are offline." }
        }
    }

    fun discard(localId: Long) {
        viewModelScope.launch {
            repo.discardPending(localId)
                .onSuccess { discarded ->
                    message = if (discarded) "Queued sighting discarded."
                    else "It has already started uploading. Once it appears in your list you can withdraw it."
                    if (!discarded) load()
                }
                .onFailure { message = "Could not discard it." }
        }
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            repo.mySightings()
                .onSuccess { items = it; message = null }
                .onFailure {
                    val cached = repo.cachedMySightings()
                    if (cached != null) {
                        items = cached
                        message = "You are offline. Showing your sightings from the last time you were online."
                    } else {
                        message = "Could not load your sightings. Check your internet connection."
                    }
                }
            loading = false
        }
    }

    fun retake(sightingId: Long, photo: File) {
        viewModelScope.launch {
            message = "Uploading new photo…"
            repo.resubmit(sightingId, photo)
                .onSuccess { message = "New photo sent for review."; load() }
                .onFailure { message = "Could not upload the new photo. Try again when online." }
        }
    }
}

@Composable
fun MySightingsScreen(vm: MySightingsViewModel, onBack: () -> Unit) {
    val pending by vm.pendingUploads.collectAsStateWithLifecycle()
    val queued by vm.queued.collectAsStateWithLifecycle()
    var retakeId by remember { mutableStateOf<Long?>(null) }
    var withdrawId by remember { mutableStateOf<Long?>(null) }
    withdrawId?.let { id ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { withdrawId = null },
            title = { Text("Withdraw this sighting?") },
            text = { Text("You lose the 10 points it earned. This cannot be undone.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { withdrawId = null; vm.withdraw(id) }) {
                    Text("Withdraw", color = NunuColors.Danger)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { withdrawId = null }) { Text("Cancel") } },
        )
    }
    val camera = rememberCamera(
        onPhoto = { file -> retakeId?.let { vm.retake(it, file) } },
        onError = {},
    )
    LaunchedEffect(Unit) { vm.load() }
    // Refresh once queued uploads have gone through.
    LaunchedEffect(pending) { if (pending == 0) vm.load() }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("My sightings", onBack = onBack) }
        if (pending > 0) item {
            Callout(Icons.Filled.CloudUpload, "$pending waiting to upload",
                "They upload automatically when you are back online.", NunuColors.InfoSoft, NunuColors.Info)
        }
        items(queued, key = { "q" + it.id }) { q ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(q.apiSpecies ?: "Not identified", fontWeight = FontWeight.SemiBold)
                        Text("Waiting to upload", color = NunuColors.TextSecondary, fontSize = 13.sp)
                    }
                    androidx.compose.material3.TextButton(onClick = { vm.discard(q.id) }) {
                        Text("Discard", color = NunuColors.Danger)
                    }
                }
            }
        }
        vm.message?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        if (!vm.loading && vm.items.isEmpty() && pending == 0) {
            item { Text("No sightings yet. Identify a plant and log it to earn points.", color = NunuColors.TextSecondary) }
        }
        items(vm.items, key = { it.row.id }) { s ->
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    LeafThumb(44)
                    Column(Modifier.weight(1f)) {
                        Text(s.plant?.localName ?: if (s.row.apiSpecies == null) "Not identified yet" else "Not in library",
                            fontWeight = FontWeight.SemiBold)
                        Text(s.row.apiSpecies ?: "Waiting for an expert", fontStyle = FontStyle.Italic,
                            color = NunuColors.TextSecondary, fontSize = 13.sp)
                        Text(s.row.createdAt.take(10), color = NunuColors.TextSecondary, fontSize = 12.sp)
                    }
                    StatusChip(s.row.status)
                }
                s.feedback?.let {
                    val color = when (s.row.status) {
                        "rejected" -> NunuColors.Danger
                        "retake_requested" -> NunuColors.Warning
                        else -> NunuColors.Success
                    }
                    // After a retake the sighting is pending again, so the old reason is only history.
                    val label = if (s.row.status == "pending") "Earlier note" else "Expert"
                    Text("$label: $it", color = if (s.row.status == "pending") NunuColors.TextSecondary else color, fontSize = 13.sp)
                }
                if (s.row.status == "retake_requested") {
                    SecondaryButton("Retake photo", onClick = { retakeId = s.row.id; camera() })
                }
                if (s.row.status == "pending") {
                    androidx.compose.material3.TextButton(onClick = { withdrawId = s.row.id }) {
                        Text("Withdraw", color = NunuColors.Danger)
                    }
                }
            }
        }
    }
}
