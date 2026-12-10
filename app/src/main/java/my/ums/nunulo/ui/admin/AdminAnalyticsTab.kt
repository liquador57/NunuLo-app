package my.ums.nunulo.ui.admin

import my.ums.nunulo.ui.home.countOf
import my.ums.nunulo.ui.theme.NunuType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.data.remote.AnalyticsDto
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// The Analytics tab of the admin screen: summary tiles and simple bar charts built from one
// AnalyticsDto returned by the server. Number formatting lives in AnalyticsFormat.kt (unit-tested).

/** Width of the label column in a bar chart, so all bars start at the same x position. */
private val BAR_LABEL_WIDTH = 120.dp

/** Width of the count column at the end of each bar. */
private val BAR_COUNT_WIDTH = 28.dp

/**
 * Admin → Analytics: the numbers behind the verification-efficiency and accuracy evaluation.
 * Counts come back as maps keyed by name; a missing key means zero.
 */
fun LazyListScope.analyticsTab(a: AnalyticsDto?) {
    if (a == null) {
        item { Text("Loading analytics… (needs internet)", color = NunuColors.TextSecondary) }
        return
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Waiting for review", (a.queue["sightings"] ?: 0).toString(),
                "${countOf(a.queue["names"] ?: 0, "name")} · ${countOf(a.queue["claims"] ?: 0, "claim")}", Modifier.weight(1f))
            StatTile("Active contributors", a.activeContributors.toString(), "last 30 days", Modifier.weight(1f))
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Review turnaround", formatHours(a.turnaround.median),
                "median · average ${formatHours(a.turnaround.avg)} · ${a.turnaround.n} reviewed", Modifier.weight(1f))
            StatTile("AI agrees with expert", formatPercent(a.aiAgreement.matched, a.aiAgreement.total),
                "${a.confirmedOutsideLibrary} confirmed outside the library", Modifier.weight(1f))
        }
    }
    item { GateCard(a.identifyGate) }
    item {
        Bars("Sightings by status", listOf(
            "Pending" to (a.byStatus["pending"] ?: 0),
            "Confirmed" to (a.byStatus["confirmed"] ?: 0),
            "Retake requested" to (a.byStatus["retake_requested"] ?: 0),
            "Rejected" to (a.byStatus["rejected"] ?: 0),
        ))
    }
    item { Bars("Sightings by district", a.byDistrict.map { it.district to it.n }) }
    item { Bars("Reviews per expert", a.reviewsPerExpert.map { it.name to it.n }) }
    item {
        SectionCard {
            Text("Library health", fontWeight = FontWeight.SemiBold)
            Text("${a.library["plants"] ?: 0} plants · ${a.library["citations"] ?: 0} sources", fontSize = 14.sp)
            Text("${a.library["no_look_alikes"] ?: 0} plants have no look-alike recorded", fontSize = 14.sp)
            Text("${a.library["no_photo"] ?: 0} plants have no photo", fontSize = 14.sp)
        }
    }
}

/** A small card with a label, one big number and a detail line. */
@Composable
private fun StatTile(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    SectionCard(modifier) {
        Text(label, style = NunuType.small, color = NunuColors.TextSecondary)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(detail, style = NunuType.small, color = NunuColors.TextSecondary)
    }
}

/**
 * "Photos the AI refused": how many identification requests were stopped by the server's gate because the photo
 * was not a plant, or was a plant too unclear to name. This is the evidence that a photo of, say, a microphone
 * gets no species. Requests made before the gate existed have no outcome and are not counted.
 */
@Composable
private fun GateCard(gate: Map<String, Int>) {
    val notPlant = gate["not_plant"] ?: 0
    val unsure = gate["unsure"] ?: 0
    val identified = gate["identified"] ?: 0
    val total = notPlant + unsure + identified
    SectionCard {
        Text("Photos the AI refused", fontWeight = FontWeight.SemiBold)
        if (total == 0) {
            Text("No identifications recorded yet.", style = NunuType.small, color = NunuColors.TextSecondary)
        } else {
            Text("${notPlant + unsure} of $total photos got no species", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("$notPlant not a plant · $unsure too unclear to name · $identified identified", style = NunuType.body)
        }
    }
}

/**
 * Horizontal bars; each bar's length is its share of the largest value.
 * The maximum is at least 1 so an all-zero chart does not divide by zero.
 */
@Composable
private fun Bars(title: String, rows: List<Pair<String, Int>>) {
    SectionCard {
        Text(title, fontWeight = FontWeight.SemiBold)
        if (rows.isEmpty()) Text("No data yet.", color = NunuColors.TextSecondary, fontSize = 13.sp)
        val max = rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { (label, n) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, fontSize = 13.sp, modifier = Modifier.width(BAR_LABEL_WIDTH))
                    Box(Modifier.weight(1f)) {
                        Box(
                            Modifier.fillMaxWidth(n.toFloat() / max).height(14.dp)
                                .clip(RoundedCornerShape(4.dp)).background(NunuColors.Primary),
                        )
                    }
                    Text(n.toString(), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(BAR_COUNT_WIDTH))
                }
            }
        }
    }
}
