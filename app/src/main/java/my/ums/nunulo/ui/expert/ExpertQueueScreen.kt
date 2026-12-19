package my.ums.nunulo.ui.expert

import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.components.Callout
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.ClaimRow
import my.ums.nunulo.data.remote.NameVariantRow
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// Screen: the expert "Review queue". Three tabs list what the community submitted: sightings (opened on
// ExpertReviewScreen), local plant names (approve / reject here) and traditional-use claims (label here).
// The logic lives in ExpertQueueViewModel; this file only draws it.

/** Values for [ExpertQueueViewModel.deleteItem]; they must match what the server function expects. */
private const val KIND_NAME = "name"
private const val KIND_CLAIM = "claim"

/**
 * The review queue screen. Tapping a sighting calls [onOpenSighting] with its server id.
 * [canReview] is false for an admin: they can see what is waiting, but only a credentialed expert decides
 * (the server refuses anyone else, so hiding the buttons is only to avoid a pointless error).
 */
@Composable
fun ExpertQueueScreen(
    vm: ExpertQueueViewModel,
    canReview: Boolean,
    onBack: () -> Unit,
    onOpenSighting: (Long) -> Unit,
    /** Opens My sightings, where the expert can follow (or withdraw) what they sent themselves. */
    onMySightings: () -> Unit,
) {
    // Which item (kind, id) the expert asked to delete; non-null means the confirm dialog is open.
    var toDelete by remember { mutableStateOf<Pair<String, Long>?>(null) }
    toDelete?.let { (kind, id) ->
        DeleteItemDialog(
            kind = kind,
            onConfirm = { toDelete = null; vm.deleteItem(kind, id) },
            onDismiss = { toDelete = null },
        )
    }
    LaunchedEffect(Unit) { vm.load() }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Review queue", onBack = onBack) }
        // Counts only once all three lists have arrived: "0 waiting" must never mean "could not check".
        if (vm.loadedTabs.size == QueueTab.entries.size) item { QueueCounts(vm.sightings.size, vm.names.size, vm.claims.size) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QueueTab.entries.forEach { t ->
                    FilterChip(selected = vm.tab == t, onClick = { vm.tab = t }, label = { Text(t.label) })
                }
            }
        }
        vm.error?.let { item { Text(it, color = NunuColors.Danger) } }
        // ReviewRepository leaves the user's own submissions out of all three lists, so say where they are.
        ownWaitingText(vm.tab, vm.own)?.let { text ->
            item {
                Callout(
                    Icons.Filled.Info, text,
                    "Your own submissions are never in this list, because nobody can review their own.",
                    NunuColors.InfoSoft, NunuColors.Info,
                )
                if (vm.tab == QueueTab.SIGHTINGS) TextButton(onClick = onMySightings) { Text("See my sightings") }
            }
        }
        if (!canReview) {
            item {
                Callout(
                    Icons.Filled.Lock, "Only a credentialed expert can review",
                    "You can see what is waiting, but the decisions belong to the experts.",
                    NunuColors.InfoSoft, NunuColors.Info,
                )
            }
        }

        val emptyText = emptyQueueText(vm.tab, loaded = vm.tab in vm.loadedTabs, failed = vm.error != null)
        when (vm.tab) {
            QueueTab.SIGHTINGS -> {
                if (vm.sightings.isEmpty()) emptyText?.let { item { EmptyText(it) } }
                items(vm.sightings, key = { it.id }) { s ->
                    PlantRow(
                        title = s.plantId?.let { vm.plants[it]?.localName } 
                            ?: if (s.apiSpecies == null) "Not identified yet" else "Not in library",
                        scientificName = s.apiSpecies ?: "Unknown species",
                        meta = listOfNotNull(
                            flagText(vm.flagCount(s)), s.apiConfidence?.let { "AI ${it.toInt()}%" }, s.locationName,
                            s.createdAt.take(10),
                        ).joinToString(" · "),
                        imageUrl = vm.photoUrls[s.id],
                        onClick = if (canReview) ({ onOpenSighting(s.id) }) else null,
                    )
                }
            }
            QueueTab.NAMES -> {
                if (vm.names.isEmpty()) emptyText?.let { item { EmptyText(it) } }
                items(vm.names, key = { it.id }) { n ->
                    NameVariantCard(
                        name = n,
                        plant = vm.plants[n.plantId],
                        canReview = canReview,
                        onApprove = { vm.reviewName(n.id, true) },
                        onReject = { vm.reviewName(n.id, false) },
                        onDelete = { toDelete = KIND_NAME to n.id },
                    )
                }
            }
            QueueTab.CLAIMS -> {
                if (vm.claims.isEmpty()) emptyText?.let { item { EmptyText(it) } }
                items(vm.claims, key = { it.id }) { c ->
                    ClaimCard(
                        claim = c,
                        plantName = c.plantId?.let { vm.plants[it]?.localName },
                        canReview = canReview,
                        onNeedsResearch = { vm.labelClaim(c.id, "needs_research") },
                        onReject = { vm.labelClaim(c.id, "rejected") },
                        onDelete = { toDelete = KIND_CLAIM to c.id },
                    )
                }
            }
        }
    }
}

/** Confirms a permanent delete of a local name or claim. */
@Composable
private fun DeleteItemDialog(kind: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kind == KIND_NAME) "Delete this local name?" else "Delete this claim?") },
        text = {
            Text("Use this for spam, duplicates, or when the person who shared it withdraws consent. It cannot be undone.")
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete", color = NunuColors.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One line such as "3 sightings · 1 local name · 0 claims" (plural "s" only when the count is not 1). */
@Composable
private fun QueueCounts(sightings: Int, names: Int, claims: Int) {
    val counts = listOf(sightings to "sighting", names to "local name", claims to "claim")
    val line = counts.joinToString(" · ") { (n, word) -> "$n $word" + if (n == 1) "" else "s" }
    Text(line, color = NunuColors.TextSecondary, fontSize = 14.sp)
}

/** "No flags", "1 flag" or "3 flags": how many things the expert should weigh for a sighting. */
private fun flagText(count: Int): String = when (count) {
    0 -> "No flags"
    1 -> "1 flag"
    else -> "$count flags"
}

@Composable
private fun EmptyText(text: String) {
    Text(text, color = NunuColors.TextSecondary)
}

/** Shown on name and claim cards so the expert knows if the person who shared the knowledge agreed to credit. */
private fun consentText(consentGiven: Boolean): String =
    if (consentGiven) "consent recorded" else "no consent recorded"

/** A suggested local name with Approve / Reject / Delete. */
@Composable
private fun NameVariantCard(
    name: NameVariantRow,
    plant: PlantEntity?,
    canReview: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDelete: () -> Unit,
) {
    SectionCard {
        Text("\"${name.localName}\"", fontWeight = FontWeight.SemiBold)
        val plantLabel = plant?.let { "${it.localName} (${it.scientificName})" } ?: "plant #${name.plantId}"
        Text("For $plantLabel", fontSize = 14.sp)
        Text(
            listOfNotNull(name.district, name.sourcePerson?.let { "shared by $it" }, consentText(name.consentGiven))
                .joinToString(" · "),
            color = NunuColors.TextSecondary, fontSize = 13.sp,
        )
        if (canReview) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecisionButton("Approve", NunuColors.Primary, Modifier.weight(1f), onApprove)
            DecisionButton("Reject", NunuColors.Danger, Modifier.weight(1f), onReject)
        }
        TextButton(onClick = onDelete) { Text("Delete", color = NunuColors.Danger) }
    }
}

/** A traditional-use claim. Experts can only label it; a claim is never promoted to advice. */
@Composable
private fun ClaimCard(
    claim: ClaimRow,
    plantName: String?,
    canReview: Boolean,
    onNeedsResearch: () -> Unit,
    onReject: () -> Unit,
    onDelete: () -> Unit,
) {
    SectionCard {
        Text(claim.claimText, fontSize = 14.sp)
        Text(
            listOfNotNull(plantName, claim.sourcePerson?.let { "shared by $it" }, consentText(claim.consentGiven))
                .joinToString(" · "),
            color = NunuColors.TextSecondary, fontSize = 13.sp,
        )
        Text("Claims stay labelled and are never shown as advice.", color = NunuColors.Warning, fontSize = 13.sp)
        if (canReview) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecisionButton("Needs research", NunuColors.Warning, Modifier.weight(1f), onNeedsResearch)
            DecisionButton("Reject", NunuColors.Danger, Modifier.weight(1f), onReject)
        }
        TextButton(onClick = onDelete) { Text("Delete", color = NunuColors.Danger) }
    }
}

/** Coloured decision button shared by the queue and the review screen (internal so both files can use it). */
@Composable
internal fun DecisionButton(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
        modifier = modifier.height(48.dp),
    ) { Text(text, fontSize = 14.sp) }
}
