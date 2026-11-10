package my.ums.nunulo.ui.expert

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.ReviewDecision
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// Screen: an expert reviews one sighting. Shows the photo, what Plant.id guessed and where it was taken, then lets
// the expert confirm (choosing the species from the library), ask for a retake, or reject. State and rules live in
// ExpertReviewViewModel.

/** Review screen for a single sighting. Every decision returns to the queue through [onBack] once saved. */
@Composable
fun ExpertReviewScreen(vm: ExpertReviewViewModel, onBack: () -> Unit) {
    val s = vm.sighting
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Review sighting", onBack = onBack)
        if (s == null) {
            Text(vm.error ?: "Loading…", color = NunuColors.TextSecondary)
            return@Column
        }
        AsyncImage(
            model = vm.photoUrl, contentDescription = "Submitted photo", contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)),
        )
        SightingDetailsCard(s)

        Text("Confirm or correct the species", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        SpeciesPicker(vm.plants, vm.selectedPlantId, onSelect = { vm.selectedPlantId = it })
        OutlinedTextField(
            vm.feedback, { vm.feedback = it }, label = { Text("Note or reason for the contributor") },
            minLines = 2, modifier = Modifier.fillMaxWidth(),
        )
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }

        PrimaryButton(
            "Confirm sighting (+50 to user)",
            onClick = { vm.decide(ReviewDecision.CONFIRMED, onBack) },
            enabled = !vm.busy,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DecisionButton("Ask for retake", NunuColors.Warning, Modifier.weight(1f)) {
                vm.decide(ReviewDecision.RETAKE, onBack)
            }
            DecisionButton("Reject", NunuColors.Danger, Modifier.weight(1f)) {
                vm.decide(ReviewDecision.REJECTED, onBack)
            }
        }
        TextButton(onClick = onBack) { Text("Back to queue") }
    }
}

/** Plant.id result, exact coordinates (experts see them even when the public map blurs them) and the date. */
@Composable
private fun SightingDetailsCard(s: SightingRow) {
    SectionCard {
        val confidence = s.apiConfidence?.let { " (${it.toInt()}%)" } ?: ""
        Text("Plant.id: ${s.apiSpecies ?: "unknown"}$confidence", fontStyle = FontStyle.Italic)

        val place = s.locationName?.let { " · $it" } ?: ""
        val blurNote = if (s.blurLocation) " · location will be blurred" else ""
        Text(
            (if (s.latitude != null && s.longitude != null) "%.4f°, %.4f°".format(s.latitude, s.longitude) else "No location") + place + blurNote,
            color = NunuColors.TextSecondary, fontSize = 13.sp,
        )
        Text("Submitted ${s.createdAt.take(10)}", color = NunuColors.TextSecondary, fontSize = 13.sp)
    }
}

/**
 * Dropdown of library plants. The expert can only confirm a species that exists in the verified library,
 * which keeps confirmed sightings linked to a real plant record.
 */
@Composable
private fun SpeciesPicker(plants: List<PlantEntity>, selectedPlantId: Long?, onSelect: (Long) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        OutlinedCard(
            border = BorderStroke(1.dp, NunuColors.Border),
            modifier = Modifier.fillMaxWidth().clickable { menuOpen = true },
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val selected = plants.firstOrNull { it.id == selectedPlantId }
                Text(
                    selected?.let { plantLabel(it) } ?: "Not in library (choose one to confirm)",
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            plants.forEach { p ->
                DropdownMenuItem(text = { Text(plantLabel(p)) }, onClick = {
                    onSelect(p.id)
                    menuOpen = false
                })
            }
        }
    }
}

private fun plantLabel(p: PlantEntity): String = "${p.localName} — ${p.scientificName}"
