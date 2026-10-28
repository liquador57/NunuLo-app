package my.ums.nunulo.ui.expert

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.ClaimRow
import my.ums.nunulo.data.remote.NameVariantRow
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.ReviewDecision
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// ---------------- Queue ----------------

enum class QueueTab(val label: String) { SIGHTINGS("Sightings"), NAMES("Local names"), CLAIMS("Claims") }

class ExpertQueueViewModel(
    private val reviews: ReviewRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    var tab by mutableStateOf(QueueTab.SIGHTINGS)
    var sightings by mutableStateOf<List<SightingRow>>(emptyList())
        private set
    var names by mutableStateOf<List<NameVariantRow>>(emptyList())
        private set
    var claims by mutableStateOf<List<ClaimRow>>(emptyList())
        private set
    var plants by mutableStateOf<Map<Long, PlantEntity>>(emptyMap())
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun load() {
        viewModelScope.launch {
            plants = library.plantsById()
            val s = reviews.pendingSightings()
            val n = reviews.pendingNames()
            val c = reviews.unlabelledClaims()
            sightings = s.getOrDefault(emptyList())
            names = n.getOrDefault(emptyList())
            claims = c.getOrDefault(emptyList())
            error = if (s.isFailure || n.isFailure || c.isFailure) "Could not load the queue. Check your internet connection." else null
        }
    }

    fun reviewName(id: Long, approve: Boolean) {
        viewModelScope.launch { reviews.reviewName(id, approve).onFailure { error = "Could not save the decision." }; load() }
    }

    fun labelClaim(id: Long, label: String) {
        viewModelScope.launch { reviews.labelClaim(id, label).onFailure { error = "Could not save the label." }; load() }
    }

    /** Deletes spam, duplicates or a submission whose source withdrew consent. */
    fun deleteItem(kind: String, id: Long) {
        viewModelScope.launch { reviews.deleteCommunityItem(kind, id).onFailure { error = "Could not delete it." }; load() }
    }
}

@Composable
fun ExpertQueueScreen(vm: ExpertQueueViewModel, onBack: () -> Unit, onOpenSighting: (Long) -> Unit) {
    var toDelete by remember { mutableStateOf<Pair<String, Long>?>(null) }
    toDelete?.let { (kind, id) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(if (kind == "name") "Delete this local name?" else "Delete this claim?") },
            text = { Text("Use this for spam, duplicates, or when the person who shared it withdraws consent. It cannot be undone.") },
            confirmButton = { TextButton(onClick = { toDelete = null; vm.deleteItem(kind, id) }) { Text("Delete", color = NunuColors.Danger) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
    LaunchedEffect(Unit) { vm.load() }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Review queue", onBack = onBack) }
        item {
            Text(listOf(vm.sightings.size to "sighting", vm.names.size to "local name", vm.claims.size to "claim")
                .joinToString(" · ") { (n, word) -> "$n $word" + if (n == 1) "" else "s" },
                color = NunuColors.TextSecondary, fontSize = 14.sp)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QueueTab.entries.forEach { t ->
                    FilterChip(selected = vm.tab == t, onClick = { vm.tab = t }, label = { Text(t.label) })
                }
            }
        }
        vm.error?.let { item { Text(it, color = NunuColors.Danger) } }
        item { Text("You cannot review your own submissions.", color = NunuColors.TextSecondary, fontSize = 12.sp) }

        when (vm.tab) {
            QueueTab.SIGHTINGS -> {
                if (vm.sightings.isEmpty()) item { Text("No sightings waiting.", color = NunuColors.TextSecondary) }
                items(vm.sightings, key = { it.id }) { s ->
                    PlantRow(
                        title = s.plantId?.let { vm.plants[it]?.localName } ?: "Not in library",
                        scientificName = s.apiSpecies ?: "Unknown species",
                        meta = listOfNotNull(s.apiConfidence?.let { "${it.toInt()}%" }, s.locationName, s.createdAt.take(10)).joinToString(" · "),
                        onClick = { onOpenSighting(s.id) },
                    )
                }
            }
            QueueTab.NAMES -> {
                if (vm.names.isEmpty()) item { Text("No local names waiting.", color = NunuColors.TextSecondary) }
                items(vm.names, key = { it.id }) { n ->
                    SectionCard {
                        Text("\"${n.localName}\"", fontWeight = FontWeight.SemiBold)
                        Text("For ${vm.plants[n.plantId]?.let { "${it.localName} (${it.scientificName})" } ?: "plant #${n.plantId}"}", fontSize = 14.sp)
                        Text(
                            listOfNotNull(n.district, n.sourcePerson?.let { "shared by $it" },
                                if (n.consentGiven) "consent recorded" else "no consent recorded").joinToString(" · "),
                            color = NunuColors.TextSecondary, fontSize = 13.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DecisionButton("Approve", NunuColors.Primary, Modifier.weight(1f)) { vm.reviewName(n.id, true) }
                            DecisionButton("Reject", NunuColors.Danger, Modifier.weight(1f)) { vm.reviewName(n.id, false) }
                        }
                        TextButton(onClick = { toDelete = "name" to n.id }) { Text("Delete", color = NunuColors.Danger) }
                    }
                }
            }
            QueueTab.CLAIMS -> {
                if (vm.claims.isEmpty()) item { Text("No claims waiting.", color = NunuColors.TextSecondary) }
                items(vm.claims, key = { it.id }) { c ->
                    SectionCard {
                        Text(c.claimText, fontSize = 14.sp)
                        Text(
                            listOfNotNull(c.plantId?.let { vm.plants[it]?.localName }, c.sourcePerson?.let { "shared by $it" },
                                if (c.consentGiven) "consent recorded" else "no consent recorded").joinToString(" · "),
                            color = NunuColors.TextSecondary, fontSize = 13.sp,
                        )
                        Text("Claims stay labelled and are never shown as advice.", color = NunuColors.Warning, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DecisionButton("Needs research", NunuColors.Warning, Modifier.weight(1f)) { vm.labelClaim(c.id, "needs_research") }
                            DecisionButton("Reject", NunuColors.Danger, Modifier.weight(1f)) { vm.labelClaim(c.id, "rejected") }
                        }
                        TextButton(onClick = { toDelete = "claim" to c.id }) { Text("Delete", color = NunuColors.Danger) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DecisionButton(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
        modifier = modifier.height(44.dp),
    ) { Text(text, fontSize = 14.sp) }
}

// ---------------- Review one sighting ----------------

class ExpertReviewViewModel(
    private val sightingId: Long,
    private val reviews: ReviewRepository,
    private val sightings: SightingRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    var sighting by mutableStateOf<SightingRow?>(null)
        private set
    var photoUrl by mutableStateOf<String?>(null)
        private set
    var plants by mutableStateOf<List<PlantEntity>>(emptyList())
        private set
    var selectedPlantId by mutableStateOf<Long?>(null)
    var feedback by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            plants = library.plantsById().values.sortedBy { it.localName }
            reviews.sighting(sightingId)
                .onSuccess { s ->
                    sighting = s
                    selectedPlantId = s.plantId
                    photoUrl = sightings.photoUrl(s.imagePath)
                }
                .onFailure { error = "Could not load this sighting." }
        }
    }

    fun decide(decision: ReviewDecision, onDone: () -> Unit) {
        error = when {
            decision == ReviewDecision.CONFIRMED && selectedPlantId == null -> "Choose the confirmed species from the library first."
            decision != ReviewDecision.CONFIRMED && feedback.isBlank() -> "Write a reason so the contributor knows what to do."
            else -> null
        }
        if (error != null) return
        busy = true
        viewModelScope.launch {
            reviews.reviewSighting(sightingId, decision, selectedPlantId, feedback)
                .onSuccess { onDone() }
                .onFailure { error = it.message?.substringBefore('\n') ?: "Could not save the review." }
            busy = false
        }
    }
}

@Composable
fun ExpertReviewScreen(vm: ExpertReviewViewModel, onBack: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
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
        SectionCard {
            Text("Plant.id: ${s.apiSpecies ?: "unknown"}" + (s.apiConfidence?.let { " (${it.toInt()}%)" } ?: ""), fontStyle = FontStyle.Italic)
            Text("%.4f°, %.4f°".format(s.latitude, s.longitude) + (s.locationName?.let { " · $it" } ?: "") +
                if (s.blurLocation) " · location will be blurred" else "",
                color = NunuColors.TextSecondary, fontSize = 13.sp)
            Text("Submitted ${s.createdAt.take(10)}", color = NunuColors.TextSecondary, fontSize = 13.sp)
        }

        Text("Confirm or correct the species", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Box {
            OutlinedCard(
                border = BorderStroke(1.dp, NunuColors.Border),
                modifier = Modifier.fillMaxWidth().clickable { menuOpen = true },
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    val p = vm.plants.firstOrNull { it.id == vm.selectedPlantId }
                    Text(p?.let { "${it.localName} — ${it.scientificName}" } ?: "Not in library (choose one to confirm)", modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ArrowDropDown, null)
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                vm.plants.forEach { p ->
                    DropdownMenuItem(text = { Text("${p.localName} — ${p.scientificName}") }, onClick = {
                        vm.selectedPlantId = p.id
                        menuOpen = false
                    })
                }
            }
        }
        OutlinedTextField(vm.feedback, { vm.feedback = it }, label = { Text("Note or reason for the contributor") },
            minLines = 2, modifier = Modifier.fillMaxWidth())
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }

        PrimaryButton("Confirm sighting (+50 to user)", onClick = { vm.decide(ReviewDecision.CONFIRMED, onBack) }, enabled = !vm.busy)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DecisionButton("Ask for retake", NunuColors.Warning, Modifier.weight(1f)) { vm.decide(ReviewDecision.RETAKE, onBack) }
            DecisionButton("Reject", NunuColors.Danger, Modifier.weight(1f)) { vm.decide(ReviewDecision.REJECTED, onBack) }
        }
        TextButton(onClick = onBack) { Text("Back to queue") }
    }
}
