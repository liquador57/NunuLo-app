package my.ums.nunulo.ui.expert

import my.ums.nunulo.ui.theme.NunuShapes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.ReviewContext
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.ui.components.IconPill
import my.ums.nunulo.ui.components.PhotoThumb
import my.ums.nunulo.ui.components.PhotoViewer
import my.ums.nunulo.ui.components.Pill
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.map.EvidenceMap
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// Screen: an expert reviews one sighting. The evidence comes first and everything fits one screen with no
// scrolling on a normal phone, so the expert never loses sight of the photos while deciding:
//   - both photos, square, side by side (tap to see the whole photo)
//   - a map with the sighting and the nearest published records of the species (takes the remaining height)
//   - warning flags as short chips, with a "Details" chip for the full wording
//   - the AI guess and the species picker
//   - the four decisions in a bar fixed at the bottom
// State and the save logic live in ExpertReviewViewModel; the flag rules live in ReviewRules.kt.

/** The smallest the evidence map may shrink to when many flags wrap onto extra lines. */
private val MIN_MAP_HEIGHT = 150.dp

@Composable
fun ExpertReviewScreen(vm: ExpertReviewViewModel, onBack: () -> Unit) {
    val s = vm.sighting
    // Which photo the full-screen viewer shows (0 = plant, 1 = surroundings); null = closed.
    var viewing by remember { mutableStateOf<Int?>(null) }
    var showDetails by remember { mutableStateOf(false) }
    var mapOpen by remember { mutableStateOf(false) }
    // Retake and Reject need a reason; non-null means the reason sheet is open for that choice.
    var reasonFor by remember { mutableStateOf<ReviewChoice?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = NunuSpace.m), verticalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
        ScreenHeader("Review sighting", onBack = onBack)
        if (s == null) {
            Text(vm.error ?: "Loading…", color = NunuColors.TextSecondary, style = NunuType.body)
            return@Column
        }

        // Evidence 1: the two photos.
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            EvidencePhoto("Plant", vm.photoUrl, onOpen = { viewing = 0 }, modifier = Modifier.weight(1f))
            EvidencePhoto("Surroundings", vm.contextPhotoUrl, onOpen = { viewing = 1 }, modifier = Modifier.weight(1f))
        }

        // Evidence 2: where it was taken, against where the species has been collected before.
        Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = MIN_MAP_HEIGHT).clip(NunuShapes.photo)) {
            EvidenceMap(s.latitude, s.longitude, vm.context?.nearby.orEmpty(), Modifier.fillMaxSize())
            Text(
                nearestLine(s, vm.context),
                style = NunuType.small,
                modifier = Modifier.align(Alignment.BottomStart).padding(NunuSpace.s)
                    .background(NunuColors.Surface, NunuShapes.pill).padding(horizontal = NunuSpace.s, vertical = NunuSpace.xs),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.align(Alignment.TopEnd).padding(NunuSpace.s).size(MIN_TOUCH)
                    .clickable(onClickLabel = "Open the map larger") { mapOpen = true },
            ) {
                Box(Modifier.size(32.dp).background(NunuColors.Surface, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Evidence 3: the warnings, as short chips. "Details" has the full wording and the rest of the answers.
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            if (vm.flags.isEmpty()) {
                IconPill(Icons.Filled.CheckCircle, "No flags", NunuColors.SuccessSoft, NunuColors.Success)
            }
            vm.flags.forEach { IconPill(Icons.Filled.Flag, it.short, NunuColors.WarningSoft, NunuColors.Warning) }
            Pill(
                "Details", NunuColors.Surface, NunuColors.Info,
                modifier = Modifier.clickable(onClickLabel = "Show all details") { showDetails = true },
            )
        }

        SectionCard {
            Row {
                Text("AI guess", style = NunuType.small, color = NunuColors.TextSecondary, modifier = Modifier.weight(0.4f))
                Text(
                    s.apiSpecies?.let { it + (s.apiConfidence?.let { c -> " · ${c.toInt()}%" } ?: "") } ?: "None",
                    style = NunuType.small, modifier = Modifier.weight(0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            SpeciesPicker(vm.plants, vm.selectedPlantId, onSelect = vm::selectPlant)
        }

        vm.error?.let { Text(it, color = NunuColors.Danger, style = NunuType.small) }

        // The four decisions, fixed at the bottom. "Wild" is disabled, with the reason, when evidence is missing.
        HorizontalDivider(color = NunuColors.Border)
        val wildAllowed = canConfirmWild(s)
        if (!wildAllowed) {
            Text(
                "Cannot be confirmed as wild: no captured location or no surroundings photo.",
                style = NunuType.small, color = NunuColors.TextSecondary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            DecisionButton("Confirm · wild", NunuColors.Primary, filled = true, enabled = !vm.busy && wildAllowed, Modifier.weight(1f)) {
                vm.decide(ReviewChoice.CONFIRM_WILD, "", onBack)
            }
            DecisionButton("Confirm · cultivated", NunuColors.Primary, filled = false, enabled = !vm.busy, Modifier.weight(1f)) {
                vm.decide(ReviewChoice.CONFIRM_CULTIVATED, "", onBack)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            DecisionButton("Ask for retake", NunuColors.Warning, filled = false, enabled = !vm.busy, Modifier.weight(1f)) {
                reasonFor = ReviewChoice.RETAKE
            }
            DecisionButton("Reject", NunuColors.Danger, filled = false, enabled = !vm.busy, Modifier.weight(1f)) {
                reasonFor = ReviewChoice.REJECT
            }
        }
    }

    viewing?.let { index ->
        PhotoViewer(
            photos = listOfNotNull("Plant photo" to vm.photoUrl, vm.contextPhotoUrl?.let { "Surroundings photo" to it }),
            startIndex = index, onClose = { viewing = null },
        )
    }
    if (showDetails && s != null) DetailsSheet(s, vm.flags, vm.context, onClose = { showDetails = false })
    if (mapOpen && s != null) {
        Dialog(onDismissRequest = { mapOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(NunuColors.Page)) {
                ScreenHeader("Location and published records", onBack = { mapOpen = false })
                EvidenceMap(s.latitude, s.longitude, vm.context?.nearby.orEmpty(), Modifier.fillMaxSize())
            }
        }
    }
    reasonFor?.let { choice ->
        ReasonSheet(
            choice,
            onSend = { reason -> reasonFor = null; vm.decide(choice, reason, onBack) },
            onClose = { reasonFor = null },
        )
    }
}

/** The line drawn over the evidence map: how far the nearest published record is, or why there is none. */
private fun nearestLine(s: SightingRow, context: ReviewContext?): String = when {
    context == null -> "Loading published records…"
    context.recordCount == 0 -> ReviewFlag.NO_RECORDS.text
    s.latitude == null || context.nearestDistanceM == null -> "${context.recordCount} published records · sighting has no location"
    else -> "Nearest record ${formatDistance(context.nearestDistanceM)}" +
        (context.nearestLabel?.let { " · " + it.removePrefix("Herbarium specimen · ") } ?: "") +
        (context.nearestYear?.let { ", $it" } ?: "")
}

/** One square evidence photo with its word under it; an empty slot says the photo is missing. */
@Composable
private fun EvidencePhoto(label: String, url: String?, onOpen: () -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PhotoThumb(url, contentDescription = "$label photo", onOpen = onOpen, modifier = Modifier.fillMaxWidth())
        Text(if (url == null) "No ${label.lowercase()} photo" else label, style = NunuType.small, color = NunuColors.TextSecondary)
    }
}

/** One of the four decision buttons. Colour plus words, never colour alone. */
@Composable
private fun DecisionButton(label: String, color: Color, filled: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (filled) {
        Button(
            onClick = onClick, enabled = enabled, shape = NunuShapes.button,
            colors = ButtonDefaults.buttonColors(containerColor = color),
            modifier = modifier.heightIn(min = 52.dp),
        ) { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    } else {
        OutlinedButton(
            onClick = onClick, enabled = enabled, shape = NunuShapes.button,
            border = BorderStroke(1.dp, color),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = NunuColors.Surface, contentColor = color),
            modifier = modifier.heightIn(min = 52.dp),
        ) { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}

/**
 * Dropdown of library plants. The expert can only confirm a species that exists in the library,
 * which keeps confirmed sightings linked to a real plant record.
 */
@Composable
private fun SpeciesPicker(plants: List<PlantEntity>, selectedPlantId: Long?, onSelect: (Long) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH).clickable(onClickLabel = "Choose the species") { menuOpen = true },
        ) {
            Text("Confirmed species", style = NunuType.small, color = NunuColors.TextSecondary, modifier = Modifier.weight(0.4f))
            val selected = plants.firstOrNull { it.id == selectedPlantId }
            Text(
                selected?.localName ?: "Choose one",
                style = NunuType.bodyStrong, modifier = Modifier.weight(0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            plants.forEach { p ->
                DropdownMenuItem(text = { Text("${p.localName} · ${p.scientificName}") }, onClick = {
                    onSelect(p.id)
                    menuOpen = false
                })
            }
        }
    }
}

/** Everything that does not fit on the one screen: each flag in full, and the contributor's other answers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(s: SightingRow, flags: List<ReviewFlag>, context: ReviewContext?, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = NunuColors.Surface) {
        Column(
            verticalArrangement = Arrangement.spacedBy(NunuSpace.s),
            modifier = Modifier.fillMaxWidth().padding(horizontal = NunuSpace.xl).navigationBarsPadding(),
        ) {
            Text("Sighting details", style = NunuType.heading)
            if (flags.isEmpty()) Text("No warnings for this sighting.", style = NunuType.body)
            flags.forEach { flag ->
                Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Flag, contentDescription = null, tint = NunuColors.Warning, modifier = Modifier.size(18.dp))
                    Text(flag.text, style = NunuType.body)
                }
            }
            HorizontalDivider(color = NunuColors.Border)
            DetailRow("Growing in", habitatLabel(s.habitat))
            DetailRow("Photo", when (s.photoSource) { "camera" -> "Taken with the camera"; "gallery" -> "Chosen from the gallery"; else -> "Sent by an older app version" })
            DetailRow(
                "Location",
                if (s.latitude != null && s.longitude != null) "%.4f°, %.4f°".format(s.latitude, s.longitude) +
                    (s.gpsAccuracyM?.let { " · accurate to ${it.toInt()} m" } ?: "")
                else "None",
            )
            DetailRow("Place", s.locationName ?: "Not given")
            DetailRow("On the public map", if (s.blurLocation) "Blurred to about 11 km" else "Exact point")
            DetailRow("Published records", context?.recordCount?.toString() ?: "Loading…")
            DetailRow("Submitted", s.createdAt.take(10))
            PrimaryButton("Close", onClick = onClose, modifier = Modifier.padding(vertical = NunuSpace.m))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row {
        Text(label, style = NunuType.small, color = NunuColors.TextSecondary, modifier = Modifier.weight(0.4f))
        Text(value, style = NunuType.body, modifier = Modifier.weight(0.6f))
    }
}

/**
 * The reason for a retake or a rejection. Quick-pick chips cover the common reasons (Nielsen heuristic 7), and
 * the text can still be edited. Send stays disabled until something is written.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReasonSheet(choice: ReviewChoice, onSend: (String) -> Unit, onClose: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    val retake = choice == ReviewChoice.RETAKE
    ModalBottomSheet(onDismissRequest = onClose, containerColor = NunuColors.Surface) {
        Column(
            verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
            modifier = Modifier.fillMaxWidth().padding(horizontal = NunuSpace.xl).navigationBarsPadding(),
        ) {
            Text(if (retake) "Ask for a retake" else "Reject this sighting", style = NunuType.heading)
            Text(
                if (retake) "The contributor sees this reason and can send new photos."
                else "The contributor sees this reason. The 10 points for sending it are taken back.",
                style = NunuType.small, color = NunuColors.TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                QUICK_REASONS.forEach { r ->
                    FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r) })
                }
            }
            OutlinedTextField(reason, { reason = it.take(1000) }, label = { Text("Reason") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            if (reason.isBlank()) Text("Write or pick a reason first.", style = NunuType.small, color = NunuColors.TextSecondary)
            PrimaryButton(
                if (retake) "Send retake request" else "Reject sighting",
                onClick = { onSend(reason) }, enabled = reason.isNotBlank(),
                modifier = Modifier.padding(bottom = NunuSpace.m),
            )
        }
    }
}
