package my.ums.nunulo.ui.sightings

import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import my.ums.nunulo.ui.theme.pressScale
import my.ums.nunulo.ui.theme.NunuShapes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import my.ums.nunulo.ui.theme.rowEnter
import my.ums.nunulo.ui.theme.rememberListIntro
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.itemsIndexed
import my.ums.nunulo.data.repository.shownName
import my.ums.nunulo.data.repository.NameMode
import my.ums.nunulo.ui.components.LocalNameMode
import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.components.PhotoViewer
import my.ums.nunulo.ui.components.PhotoThumb
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PendingSightingEntity
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.MySighting
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.ConfirmDialog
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
//  2. Uploaded, not reviewed - server rows with status "pending".
//  3. Reviewed               - status "confirmed", "rejected" or "retake_requested", with the expert's note
//                              (a retake request offers "Retake photos").
// Tapping a card opens SightingDetailScreen, which is also where a pending sighting is withdrawn.

/** Sighting status values stored on the server (sightings.status). */
private const val STATUS_PENDING = "pending"
private const val STATUS_REJECTED = "rejected"
private const val STATUS_RETAKE = "retake_requested"

/** How often the list is tried again while it could not be loaded. */
private const val RETRY_LOAD_MS = 15_000L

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
    /** What happened to the user's last action (discard, retake). */
    var message by mutableStateOf<String?>(null)
        private set
    /** Why the list may be old or missing; null after a successful load. Kept apart so loading never wipes [message]. */
    var loadProblem by mutableStateOf<String?>(null)
        private set

    /** How many sightings are still waiting on the phone (live from Room). */
    val pendingUploads = repo.pendingCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    /** The waiting sightings themselves, so each can be shown and discarded. */
    val queued = repo.pendingItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    /** Sighting id → a short-lived signed link to its plant photo (the bucket is private). Empty when offline. */
    var photoUrls by mutableStateOf<Map<Long, String>>(emptyMap())
        private set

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
                    loadProblem = null
                    loadPhotoLinks(it)
                }
                .onFailure {
                    val cached = repo.cachedMySightings()
                    if (cached != null) {
                        items = cached
                        loadProblem = "You are offline. Showing your sightings from the last time you were online."
                    } else {
                        loadProblem = "Could not load your sightings. Check your internet connection."
                    }
                }
            loading = false
        }
    }

    /** Asks the server for a link to each card's photo, one at a time, filling the cards in as they arrive. */
    private suspend fun loadPhotoLinks(list: List<MySighting>) {
        list.forEach { s ->
            if (s.row.id !in photoUrls) {
                repo.photoUrl(s.row.imagePath)?.let { photoUrls = photoUrls + (s.row.id to it) }
            }
        }
    }

    /**
     * Replaces the action line. The view model outlives a visit to "Sighting details", so the screen clears the old
     * line when a sighting is opened and sets "Sighting withdrawn" when one comes back withdrawn.
     */
    fun notice(text: String?) {
        message = text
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
fun MySightingsScreen(vm: MySightingsViewModel, onBack: () -> Unit, onOpenSighting: (Long) -> Unit) {
    val pending by vm.pendingUploads.collectAsStateWithLifecycle()
    val queued by vm.queued.collectAsStateWithLifecycle()
    // Which sighting the camera is retaking; read when the photos come back.
    var retaking by remember { mutableStateOf<SightingRow?>(null) }
    // A retake needs two photos. The plant photo is kept here while the camera opens again for the surroundings.
    var retakePlantPhoto by remember { mutableStateOf<File?>(null) }
    // The photo open in the full-screen viewer; null means the viewer is closed.
    var viewing by remember { mutableStateOf<String?>(null) }
    viewing?.let { PhotoViewer(listOf("Plant photo" to it), 0, onClose = { viewing = null }) }
    val context = LocalContext.current
    // A retake is always a fresh camera photo, so without a camera app there is nothing else to offer.
    val noCamera: (String) -> Unit = { Toast.makeText(context, "No camera app found on this phone.", Toast.LENGTH_LONG).show() }
    val contextCamera = rememberCamera(
        onPhoto = { file ->
            val row = retaking
            val plantPhoto = retakePlantPhoto
            if (row != null && plantPhoto != null) vm.retake(row, plantPhoto, file)
            retaking = null
            retakePlantPhoto = null
        },
        onError = noCamera,
    )
    val camera = rememberCamera(onPhoto = { file -> retakePlantPhoto = file }, onError = noCamera)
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
    // The queued sighting the user asked to discard; null means the question is closed.
    var discarding by remember { mutableStateOf<Long?>(null) }
    discarding?.let { id ->
        ConfirmDialog(
            title = "Discard this sighting?",
            lossText = "It has not been sent yet. The photos and everything you entered are deleted from this phone. This cannot be undone.",
            confirmLabel = "Discard",
            dismissLabel = "Keep it",
            onConfirm = { discarding = null; vm.discard(id) },
            onDismiss = { discarding = null },
        )
    }
    LaunchedEffect(Unit) { vm.load() }
    // After an offline load, keep trying while the screen is open so the list catches up when the network returns.
    LaunchedEffect(vm.loadProblem) {
        while (vm.loadProblem != null) {
            delay(RETRY_LOAD_MS)
            vm.load()
        }
    }
    // Refresh once queued uploads have gone through, so they move from stage 1 to stage 2.
    LaunchedEffect(pending) { if (pending == 0) vm.load() }

    val intro = rememberListIntro()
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
        // contentType: each kind of card is only reused for the same kind.
        items(queued, key = { "q" + it.id }, contentType = { "queued" }) { q ->
            QueuedSightingCard(q, onDiscard = { discarding = q.id })
        }
        vm.message?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        vm.loadProblem?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        if (!vm.loading && vm.items.isEmpty() && pending == 0) {
            item { Text("No sightings yet. Identify a plant and log it to earn points.", color = NunuColors.TextSecondary) }
        }
        itemsIndexed(vm.items, key = { _, s -> s.row.id }, contentType = { _, _ -> "sighting" }) { i, s ->
            val photo = vm.photoUrls[s.row.id]
            Box(Modifier.rowEnter(i, intro)) {
                MySightingCard(
                    s, photo,
                    onOpen = { onOpenSighting(s.row.id) },
                    onViewPhoto = { viewing = photo },
                    onRetake = { retaking = s.row; camera() },
                )
            }
        }
    }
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

/**
 * Stages 2 and 3: a sighting on the server, with its photo, status and expert note. Tapping the card opens its
 * details ([onOpen]); tapping the photo opens it full screen ([onViewPhoto]).
 */
@Composable
private fun MySightingCard(s: MySighting, photoUrl: String?, onOpen: () -> Unit, onViewPhoto: () -> Unit, onRetake: () -> Unit) {
    val status = s.row.status
    val press = remember { MutableInteractionSource() }
    SectionCard(
        Modifier.pressScale(press).clip(NunuShapes.leaf())
            .clickable(interactionSource = press, indication = LocalIndication.current, onClickLabel = "Open details", onClick = onOpen),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.m), verticalAlignment = Alignment.Top) {
            PhotoThumb(photoUrl, "Plant photo", onOpen = onViewPhoto, modifier = Modifier.size(84.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NunuSpace.xs)) {
                Text(sightingTitle(s, LocalNameMode.current), style = NunuType.cardTitle)
                Text(s.row.apiSpecies ?: "No AI guess", style = NunuType.small, fontStyle = FontStyle.Italic,
                    color = NunuColors.TextSecondary)
                Text(s.row.createdAt.take(10), style = NunuType.small, color = NunuColors.TextSecondary)
                StatusChip(status, s.row.isWild)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = NunuColors.TextSecondary)
        }
        s.feedback?.let {
            // After a retake the sighting is pending again, so the old reason is only history.
            val label = if (status == STATUS_PENDING) "Earlier note" else "Expert"
            Text("$label: $it", color = feedbackColor(status), style = NunuType.small)
        }
        if (status == STATUS_RETAKE) {
            SecondaryButton("Retake photos", onClick = onRetake)
        }
    }
}

/** Library name if matched; otherwise says whether Plant.id found anything at all. */
private fun sightingTitle(s: MySighting, mode: NameMode): String {
    val libraryName = s.plant?.let { shownName(it.localName, it.scientificName, it.commonName, mode).text }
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
