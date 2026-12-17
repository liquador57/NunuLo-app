package my.ums.nunulo.ui.sightings

import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.components.shown
import my.ums.nunulo.ui.components.PlantNameText
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LOCATION_GPS_AT_CAPTURE
import my.ums.nunulo.data.repository.LOCATION_REPORTED
import my.ums.nunulo.data.repository.MySighting
import my.ums.nunulo.data.repository.SightingKnowledge
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.components.ConfirmDialog
import my.ums.nunulo.ui.components.LabelValue
import my.ums.nunulo.ui.components.LoadState
import my.ums.nunulo.ui.components.PhotoThumb
import my.ums.nunulo.ui.components.PhotoViewer
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.components.StateView
import my.ums.nunulo.ui.components.StatusChip
import my.ums.nunulo.ui.expert.habitatLabel
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType
import kotlin.math.roundToInt

// Screen + ViewModel: "Sighting details". Opened by tapping a card in "My sightings". It shows everything the user
// sent (both photos, where and how it was taken) and what the expert decided, and is the one place a pending
// sighting can be withdrawn. The sighting comes from the same cached list as "My sightings", so it opens offline;
// only the photos and the knowledge lines need the internet.

/** Loads one of the user's own sightings and its photo links. */
class SightingDetailViewModel(private val id: Long, private val repo: SightingRepository) : ViewModel() {
    var state by mutableStateOf<LoadState<MySighting>>(LoadState.Loading)
        private set
    /** Short-lived signed links to the two private photos; null while loading or offline. */
    var photoUrl by mutableStateOf<String?>(null)
        private set
    var contextPhotoUrl by mutableStateOf<String?>(null)
        private set
    var knowledge by mutableStateOf(SightingKnowledge(null, null))
        private set
    /** True while the withdrawal is being sent. */
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init { load() }

    fun load() {
        viewModelScope.launch {
            state = LoadState.Loading
            val item = repo.mySighting(id)
            if (item == null) {
                state = LoadState.Error("Could not load this sighting. Check your internet connection.")
                return@launch
            }
            state = LoadState.Content(item)
            photoUrl = repo.photoUrl(item.row.imagePath)
            contextPhotoUrl = item.row.contextImagePath?.let { repo.photoUrl(it) }
            knowledge = repo.knowledgeFor(id)
        }
    }

    /**
     * Withdraws the sighting, then calls [onDone]. The server function removes it and takes back its 10 points in
     * one transaction; the app never changes points itself.
     */
    fun withdraw(sighting: SightingRow, onDone: () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            repo.withdraw(sighting)
                .onSuccess { onDone() }
                .onFailure { message = "Could not withdraw it. It may already have been reviewed, or you are offline." }
            busy = false
        }
    }
}

/**
 * The "Sighting details" screen. [onOpenPlant] opens the library profile of the sighting's plant; [onWithdrawn] runs
 * after a successful withdrawal (it goes back and tells "My sightings" what happened).
 */
@Composable
fun SightingDetailScreen(
    vm: SightingDetailViewModel,
    onBack: () -> Unit,
    onOpenPlant: (Long) -> Unit,
    onWithdrawn: () -> Unit = onBack,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(NunuSpace.l),
    ) {
        ScreenHeader("Sighting details", onBack = onBack)
        StateView(vm.state, onRetry = vm::load) { item ->
            DetailContent(vm, item, onWithdrawn, onOpenPlant)
        }
    }
}

@Composable
private fun DetailContent(vm: SightingDetailViewModel, item: MySighting, onWithdrawn: () -> Unit, onOpenPlant: (Long) -> Unit) {
    val row = item.row
    // Index of the photo open in the full-screen viewer; null means the viewer is closed.
    var viewing by remember { mutableStateOf<Int?>(null) }
    var askWithdraw by remember { mutableStateOf(false) }
    val photos = listOfNotNull("Plant photo" to vm.photoUrl, row.contextImagePath?.let { "Surroundings photo" to vm.contextPhotoUrl })
    viewing?.let { PhotoViewer(photos, it, onClose = { viewing = null }) }
    if (askWithdraw) {
        ConfirmDialog(
            title = "Withdraw this sighting?",
            lossText = "The sighting and its photos are deleted and you lose the 10 points it earned. This cannot be undone.",
            confirmLabel = "Withdraw",
            onConfirm = { vm.withdraw(row) { askWithdraw = false; onWithdrawn() } },
            onDismiss = { askWithdraw = false },
            busy = vm.busy,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            PhotoThumb(vm.photoUrl, "Plant photo", onOpen = { viewing = 0 }, modifier = Modifier.weight(1f))
            if (row.contextImagePath != null) {
                PhotoThumb(vm.contextPhotoUrl, "Surroundings photo", onOpen = { viewing = 1 }, modifier = Modifier.weight(1f))
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).aspectRatio(1f).clip(NunuShapes.photo)
                        .background(NunuColors.Page),
                ) {
                    Text("No surroundings photo", style = NunuType.small, color = NunuColors.TextSecondary, textAlign = TextAlign.Center)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.xs)) {
            item.plant?.let { PlantNameText(it.shown(), NunuType.heading) } ?: Text(
                if (item.row.apiSpecies == null) "Not identified yet" else "Not in the library", style = NunuType.heading,
            )
            Text(
                item.plant?.scientificName ?: row.apiSpecies ?: "Not identified", style = NunuType.body,
                fontStyle = FontStyle.Italic, color = NunuColors.TextSecondary,
            )
            StatusChip(row.status, row.isWild)
        }

        DecisionCard(item)
        vm.message?.let { Text(it, style = NunuType.body, color = NunuColors.Danger) }

        SectionCard {
            Text("What you sent", style = NunuType.bodyStrong)
            LabelValue("Photo", photoLine(row))
            LabelValue("Place", row.locationName)
            LabelValue("Location", locationLine(row))
            LabelValue("Where it was growing", habitatLabel(row.habitat))
            LabelValue("AI guess", aiLine(row))
            vm.knowledge.localName?.let { LabelValue("Local name you gave", it) }
            vm.knowledge.claimText?.let { LabelValue("Use you heard about", it) }
        }

        item.plant?.let { plant -> PrimaryButton("View plant profile", onClick = { onOpenPlant(plant.id) }) }
        if (row.status == "pending") {
            TextButton(onClick = { askWithdraw = true }) {
                Text("Withdraw this sighting", style = NunuType.body, color = NunuColors.Danger)
            }
        }
    }
}

/** What the expert decided, in words, with who decided it and their note. Nothing is drawn before a review. */
@Composable
private fun DecisionCard(item: MySighting) {
    val row = item.row
    val headline = when (row.status) {
        "confirmed" -> when (row.isWild) {
            true -> "Confirmed as growing wild. It is on the public map."
            false -> "Species confirmed. It was judged cultivated, so it is not put on the map."
            null -> "Confirmed."
        }
        "retake_requested" -> "The expert asked for new photos."
        "rejected" -> "The expert did not accept this sighting."
        // Pending: only show the card when there is an earlier note (after a retake).
        else -> if (item.feedback != null) "Sent again. Waiting for an expert." else return
    }
    SectionCard {
        Text("Expert's decision", style = NunuType.bodyStrong)
        Text(headline, style = NunuType.body)
        item.reviewedBy?.let {
            val verb = if (row.status == "confirmed") "Confirmed by" else "Reviewed by"
            Text("$verb $it", style = NunuType.small, color = NunuColors.TextSecondary)
        }
        item.feedback?.let { Text("Note: $it", style = NunuType.body) }
    }
}

/** "Taken with the camera · 2026-11-10 09:14" (the time is the first 16 characters of the ISO timestamp). */
private fun photoLine(row: SightingRow): String {
    val source = when (row.photoSource) {
        "camera" -> "Taken with the camera"
        "gallery" -> "Chosen from the gallery"
        else -> "Sent with an older version of the app"
    }
    val time = (row.capturedAt ?: row.createdAt).take(16).replace('T', ' ')
    return "$source · $time"
}

private fun locationLine(row: SightingRow): String = when {
    row.locationSource == LOCATION_REPORTED ->
        "Reported by the person who took the photo, not measured by GPS" +
            (row.locationName?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "") +
            ". Once an expert confirms the plant, it shows on the map as an orange reported-location pin."
    row.locationSource != LOCATION_GPS_AT_CAPTURE || row.latitude == null ->
        "No location. Without one a sighting cannot be put on the map."
    else -> listOfNotNull(
        "Recorded with the photo",
        row.gpsAccuracyM?.let { "accurate to about ${it.roundToInt()} m" },
        if (row.blurLocation) "shown only as an approximate area" else null,
    ).joinToString(", ")
}

private fun aiLine(row: SightingRow): String {
    val species = row.apiSpecies ?: return "No AI check"
    return row.apiConfidence?.let { "$species (${it.roundToInt()}%)" } ?: species
}
