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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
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
import my.ums.nunulo.data.local.PendingSightingEntity
import my.ums.nunulo.data.remote.SightingRow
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

// Screen + ViewModel: "My sightings". Because sightings are saved offline first, the user sees three stages here:
//  1. Waiting on the phone  - rows in the local Room queue, not on the server yet ("Waiting to upload", Discard).
//  2. Uploaded, not reviewed - server rows with status "pending" (Withdraw).
//  3. Reviewed               - status "confirmed", "rejected" or "retake_requested", with the expert's note
//                              (a retake request offers "Retake photo").

/** Sighting status values stored on the server (sightings.status). */
private const val STATUS_PENDING = "pending"
private const val STATUS_REJECTED = "rejected"
private const val STATUS_RETAKE = "retake_requested"

/** Keep the Room flows alive for 5 s after the screen stops watching (e.g. screen rotation) instead of restarting. */
private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Loads the user's sightings from the server (falling back to the last cached copy when offline) and watches the
 * local upload queue. All actions report back through [message], a single line shown on the screen.
 */
class MySightingsViewModel(private val repo: SightingRepository) : ViewModel() {
    var items by mutableStateOf<List<MySighting>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    /** How many sightings are still waiting on the phone (live from Room). */
    val pendingUploads = repo.pendingCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    /** The waiting sightings themselves, so each can be shown and discarded. */
    val queued = repo.pendingItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    /**
     * Withdraws an uploaded sighting that is still pending. This is a server function (`withdraw_sighting`), not a
     * plain delete, because the sighting already earned +10 points: the server removes it and takes the points
     * back in one transaction. Points are never changed by the app itself, so a modified app cannot skip the penalty.
     */
    fun withdraw(sighting: SightingRow) {
        viewModelScope.launch {
            repo.withdraw(sighting)
                .onSuccess {
                    message = "Sighting withdrawn. 10 points were taken back."
                    load()
                }
                .onFailure { message = "Could not withdraw it. It may already have been reviewed, or you are offline." }
        }
    }

    /**
     * Deletes a sighting that is still waiting on the phone. Only allowed before its upload has started: once the
     * photo is uploaded the sighting may already exist on the server (and have earned points), so deleting the local
     * copy would leave a server row behind. In that case the repository returns false and the user is told to
     * withdraw it from the list instead. The repository holds the same lock as the uploader while checking, so a
     * discard and an upload can never run at the same time.
     */
    fun discard(localId: Long) {
        viewModelScope.launch {
            repo.discardPending(localId)
                .onSuccess { discarded ->
                    if (discarded) {
                        message = "Queued sighting discarded."
                    } else {
                        message = "It has already started uploading. Once it appears in your list you can withdraw it."
                        load()
                    }
                }
                .onFailure { message = "Could not discard it." }
        }
    }

    /** Loads from the server; when offline, shows the cached list from the last successful load instead. */
    fun load() {
        viewModelScope.launch {
            loading = true
            repo.mySightings()
                .onSuccess {
                    items = it
                    message = null
                }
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

    /** Sends two new photos for a sighting the expert asked to retake; the server puts it back to pending. */
    fun retake(sighting: SightingRow, photo: File, contextPhoto: File) {
        viewModelScope.launch {
            message = "Uploading new photos…"
            repo.resubmit(sighting, photo, contextPhoto)
                .onSuccess {
                    message = "New photos sent for review."
                    load()
                }
                .onFailure { message = "Could not upload the new photos. Try again when online." }
        }
    }
}

/** The "My sightings" screen: upload queue first, then the user's sightings from the server. */
@Composable
fun MySightingsScreen(vm: MySightingsViewModel, onBack: () -> Unit) {
    val pending by vm.pendingUploads.collectAsStateWithLifecycle()
    val queued by vm.queued.collectAsStateWithLifecycle()
    // Which sighting the camera is retaking; read when the photos come back.
    var retaking by remember { mutableStateOf<SightingRow?>(null) }
    // A retake needs two photos. The plant photo is kept here while the camera opens again for the surroundings.
    var retakePlantPhoto by remember { mutableStateOf<File?>(null) }
    // Non-null means the "Withdraw?" confirm dialog is open for that sighting.
    var withdrawing by remember { mutableStateOf<SightingRow?>(null) }
    withdrawing?.let { row ->
        WithdrawDialog(
            onConfirm = { withdrawing = null; vm.withdraw(row) },
            onDismiss = { withdrawing = null },
        )
    }
    val contextCamera = rememberCamera(
        onPhoto = { file ->
            val row = retaking
            val plantPhoto = retakePlantPhoto
            if (row != null && plantPhoto != null) vm.retake(row, plantPhoto, file)
            retaking = null
            retakePlantPhoto = null
        },
        onError = {},
    )
    val camera = rememberCamera(onPhoto = { file -> retakePlantPhoto = file }, onError = {})
    // Second step of a retake: once the plant photo is in, explain and open the camera for the surroundings.
    retakePlantPhoto?.let {
        AlertDialog(
            onDismissRequest = { retaking = null; retakePlantPhoto = null },
            title = { Text("Now the surroundings") },
            text = { Text("Take a wider photo showing where the plant is growing.") },
            confirmButton = { TextButton(onClick = { contextCamera() }) { Text("Open camera") } },
            dismissButton = { TextButton(onClick = { retaking = null; retakePlantPhoto = null }) { Text("Cancel") } },
        )
    }
    LaunchedEffect(Unit) { vm.load() }
    // Refresh once queued uploads have gone through, so they move from stage 1 to stage 2.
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
        // "q" prefix keeps local queue ids from clashing with server ids in the same list.
        items(queued, key = { "q" + it.id }) { q ->
            QueuedSightingCard(q, onDiscard = { vm.discard(q.id) })
        }
        vm.message?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        if (!vm.loading && vm.items.isEmpty() && pending == 0) {
            item { Text("No sightings yet. Identify a plant and log it to earn points.", color = NunuColors.TextSecondary) }
        }
        items(vm.items, key = { it.row.id }) { s ->
            MySightingCard(
                s,
                onRetake = { retaking = s.row; camera() },
                onWithdraw = { withdrawing = s.row },
            )
        }
    }
}

@Composable
private fun WithdrawDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Withdraw this sighting?") },
        text = { Text("You lose the 10 points it earned. This cannot be undone.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Withdraw", color = NunuColors.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Stage 1: a sighting still on the phone. */
@Composable
private fun QueuedSightingCard(q: PendingSightingEntity, onDiscard: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(q.apiSpecies ?: "Not identified", fontWeight = FontWeight.SemiBold)
                Text("Waiting to upload", color = NunuColors.TextSecondary, fontSize = 13.sp)
            }
            TextButton(onClick = onDiscard) { Text("Discard", color = NunuColors.Danger) }
        }
    }
}

/** Stages 2 and 3: a sighting on the server, with its status, expert note and the action that fits its status. */
@Composable
private fun MySightingCard(s: MySighting, onRetake: () -> Unit, onWithdraw: () -> Unit) {
    val status = s.row.status
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            LeafThumb(44)
            Column(Modifier.weight(1f)) {
                Text(sightingTitle(s), fontWeight = FontWeight.SemiBold)
                Text(s.row.apiSpecies ?: "Waiting for an expert", fontStyle = FontStyle.Italic,
                    color = NunuColors.TextSecondary, fontSize = 13.sp)
                Text(s.row.createdAt.take(10), color = NunuColors.TextSecondary, fontSize = 12.sp)
            }
            StatusChip(status)
        }
        s.feedback?.let {
            // After a retake the sighting is pending again, so the old reason is only history.
            val label = if (status == STATUS_PENDING) "Earlier note" else "Expert"
            Text("$label: $it", color = feedbackColor(status), fontSize = 13.sp)
        }
        if (status == STATUS_RETAKE) {
            SecondaryButton("Retake photo", onClick = onRetake)
        }
        if (status == STATUS_PENDING) {
            TextButton(onClick = onWithdraw) { Text("Withdraw", color = NunuColors.Danger) }
        }
    }
}

/** Library name if matched; otherwise says whether Plant.id found anything at all. */
private fun sightingTitle(s: MySighting): String {
    val libraryName = s.plant?.localName
    return when {
        libraryName != null -> libraryName
        s.row.apiSpecies == null -> "Not identified yet"
        else -> "Not in library"
    }
}

private fun feedbackColor(status: String): Color = when (status) {
    STATUS_PENDING -> NunuColors.TextSecondary
    STATUS_REJECTED -> NunuColors.Danger
    STATUS_RETAKE -> NunuColors.Warning
    else -> NunuColors.Success
}
