package my.ums.nunulo.ui.library

import my.ums.nunulo.ui.components.shown
import my.ums.nunulo.ui.components.PlantNameText
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.theme.NunuType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import my.ums.nunulo.data.local.LookAlikeEntity
import my.ums.nunulo.data.local.NameVariantEntity
import my.ums.nunulo.data.local.PlantCitation
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.isExpertReviewed
import my.ums.nunulo.data.repository.reviewPillText
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.IconPill
import my.ums.nunulo.ui.components.LabelValue
import my.ums.nunulo.ui.components.Pill
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// Plant profile screen: one library plant with its photo, traditional use, safety note, local names, look-alikes
// and citations. State flow: PlantViewModel.ui / isSaved (StateFlow) → collectAsStateWithLifecycle() → sections.

/** Plant profile. The bookmark sends guests to sign in, because saving is tied to an account. */
@Composable
fun PlantProfileScreen(vm: PlantViewModel, onBack: () -> Unit, onSignIn: () -> Unit, onSeeOnMap: (Long) -> Unit) {
    val saved by vm.isSaved.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val plant = ui.plant

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Plant profile", onBack = onBack) {
            IconButton(onClick = { if (!vm.toggleSaved()) onSignIn() }) {
                Icon(
                    if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = if (saved) "Remove from saved" else "Save plant",
                    tint = NunuColors.Primary,
                )
            }
        }
        if (plant == null) {
            // `loaded` separates "Room has not answered yet" from "no plant with this id".
            Text(if (ui.loaded) "This plant is not in the library." else "Loading…", color = NunuColors.TextSecondary)
        } else {
            PlantPhoto(plant)
            PlantTitle(plant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewPill(plant)
                Pill(plant.category, NunuColors.Page, NunuColors.Text)
                if (plant.isSample) Pill("Sample data", NunuColors.WarningSoft, NunuColors.Warning)
            }
            ReviewLine(plant)
            // Safety comes before the uses, so nobody reads how a plant is prepared without seeing its warnings.
            Callout(Icons.Filled.Shield, "Safety", safetyText(plant.warnings), NunuColors.DangerSoft, NunuColors.Danger)
            SectionCard {
                Text("Traditional use", style = NunuType.heading)
                LabelValue("Part used", plant.partUsed)
                LabelValue("Preparation", plant.preparation)
                LabelValue("Used for", plant.illnessTreated)
            }
            if (ui.names.isNotEmpty()) LocalNamesCard(ui.names)
            if (ui.lookAlikes.isNotEmpty()) LookAlikesCard(ui.lookAlikes)
            SourcesCard(ui.citations)
            SecondaryButton("See it on the map", onClick = { onSeeOnMap(plant.id) })
        }
    }
}

/** Leaf icon as a placeholder; the photo (if any) loads on top of it, so offline users still see something. */
@Composable
private fun PlantPhoto(plant: PlantEntity) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NunuColors.PrimarySoft),
        ) {
            Icon(Icons.Filled.Eco, null, tint = NunuColors.Primary, modifier = Modifier.size(40.dp))
            if (plant.imageUrl != null) {
                AsyncImage(
                    plant.imageUrl, contentDescription = plant.localName, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        plant.imageCredit?.let { Text("Photo: $it", style = NunuType.small, color = NunuColors.TextSecondary) }
    }
}

@Composable
private fun PlantTitle(plant: PlantEntity) {
    Column {
        val name = plant.shown()
        PlantNameText(name, NunuType.display, color = NunuColors.Deep)
        // The other names are always listed, whichever one is the title.
        if (name.text != plant.localName) {
            Text("Traditional name: ${plant.localName}", color = NunuColors.TextSecondary, fontSize = 14.sp)
        }
        Text(
            listOfNotNull(plant.scientificName, plant.family).joinToString(" · "),
            fontStyle = FontStyle.Italic, color = NunuColors.TextSecondary, fontSize = 14.sp,
        )
        plant.commonName?.let { Text(it, color = NunuColors.TextSecondary, fontSize = 13.sp) }
    }
}

/** Whether a real expert has checked this entry: green when they have, blue while it is only cited. */
@Composable
private fun ReviewPill(plant: PlantEntity) {
    val text = reviewPillText(plant.reviewedByLabel, plant.reviewIsDemo)
    if (isExpertReviewed(plant.reviewedByLabel, plant.reviewIsDemo)) {
        IconPill(Icons.Filled.Verified, text, NunuColors.SuccessSoft, NunuColors.Success)
    } else {
        Pill(text, NunuColors.InfoSoft, NunuColors.Info)
    }
}

/** Who reviewed the entry and when, or a plain statement that nobody has yet. */
@Composable
private fun ReviewLine(plant: PlantEntity) {
    val label = plant.reviewedByLabel
    Text(
        if (label == null) "This entry is cited from published sources and has not yet been checked by an expert."
        else "Reviewed by $label" + (plant.reviewedAt?.take(10)?.let { ", $it" } ?: ""),
        color = NunuColors.TextSecondary, fontSize = 13.sp,
    )
}

/** The plant's warnings (or a default), always ending with "Not medical advice." without repeating it. */
private fun safetyText(warnings: String?): String {
    val text = warnings?.takeIf { it.isNotBlank() } ?: "No warnings recorded."
    return if (text.contains("Not medical advice", ignoreCase = true)) text else "$text Not medical advice."
}

/** Community local names (expert-approved), e.g. "Tuhau · Ranau (shared by Ana)". */
@Composable
private fun LocalNamesCard(names: List<NameVariantEntity>) {
    SectionCard {
        Text("Local names", style = NunuType.heading)
        Text("Shared by the community and approved by an expert.", style = NunuType.small, color = NunuColors.TextSecondary)
        names.forEach { n ->
            Column {
                Text(n.localName + (n.district?.let { " · $it" } ?: ""), style = NunuType.body)
                // The person who shared the name holds the knowledge; they are credited, not called an expert.
                n.sourcePerson?.let { Text("Knowledge holder: $it", style = NunuType.small, color = NunuColors.TextSecondary) }
            }
        }
    }
}

/** Plants that look similar; toxic ones get a red warning icon. */
@Composable
private fun LookAlikesCard(lookAlikes: List<LookAlikeEntity>) {
    SectionCard {
        Text("Look-alikes", style = NunuType.heading)
        lookAlikes.forEach { la ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                if (la.isToxic) {
                    Icon(Icons.Filled.Warning, "Toxic", tint = NunuColors.Danger, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text(la.name + if (la.isToxic) " (toxic)" else "", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    la.feature?.let { Text(it, color = NunuColors.TextSecondary, fontSize = 13.sp) }
                }
            }
        }
    }
}

@Composable
private fun SourcesCard(citations: List<PlantCitation>) {
    SectionCard {
        Text("Sources", style = NunuType.heading)
        if (citations.isEmpty()) Text("No citation linked yet.", color = NunuColors.TextSecondary, fontSize = 13.sp)
        citations.forEach { c -> Text(citationText(c), fontSize = 13.sp) }
    }
}

/** Formats a reference as "Author (Year). Title. Journal/DOI. Page", skipping the optional parts that are missing. */
private fun citationText(c: PlantCitation): String {
    val journal = c.journalOrDoi?.let { " $it." } ?: ""
    val page = c.page?.let { " $it" } ?: ""
    return "${c.author} (${c.year}). ${c.title}.$journal$page"
}
