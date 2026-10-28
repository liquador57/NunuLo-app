package my.ums.nunulo.ui.library

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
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
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.LabelValue
import my.ums.nunulo.ui.components.Pill
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

@Composable
fun PlantProfileScreen(vm: PlantViewModel, onBack: () -> Unit, onSignIn: () -> Unit) {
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
            Text(if (ui.loaded) "This plant is not in the library." else "Loading…", color = NunuColors.TextSecondary)
            return@Column
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)).background(NunuColors.PrimarySoft),
            ) {
                Icon(Icons.Filled.Eco, null, tint = NunuColors.Primary, modifier = Modifier.size(40.dp))
                if (plant.imageUrl != null) {
                    AsyncImage(plant.imageUrl, contentDescription = plant.localName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            plant.imageCredit?.let { Text("Photo: $it", color = NunuColors.TextSecondary, fontSize = 11.sp) }
        }

        Column {
            Text(plant.localName, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(plant.scientificName, plant.family).joinToString(" · "),
                fontStyle = FontStyle.Italic, color = NunuColors.TextSecondary, fontSize = 14.sp,
            )
            plant.commonName?.let { Text(it, color = NunuColors.TextSecondary, fontSize = 13.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.citations.isNotEmpty()) Pill("Cited", NunuColors.PrimarySoft, NunuColors.Primary)
            Pill(plant.category, NunuColors.Page, NunuColors.Text)
            if (plant.isSample) Pill("Sample data", NunuColors.WarningSoft, NunuColors.Warning)
        }

        SectionCard {
            Text("Traditional use", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            LabelValue("Part used", plant.partUsed)
            LabelValue("Preparation", plant.preparation)
            LabelValue("Used for", plant.illnessTreated)
        }

        Callout(
            Icons.Filled.Shield, "Safety",
            (plant.warnings?.takeIf { it.isNotBlank() } ?: "No warnings recorded.").let {
                if (it.contains("Not medical advice", ignoreCase = true)) it else "$it Not medical advice."
            },
            NunuColors.DangerSoft, NunuColors.Danger,
        )

        if (ui.names.isNotEmpty()) {
            SectionCard {
                Text("Local names", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Shared by the community and approved by an expert.", color = NunuColors.TextSecondary, fontSize = 12.sp)
                ui.names.forEach { n ->
                    Text(
                        n.localName + (n.district?.let { " · $it" } ?: "") + (n.sourcePerson?.let { " (shared by $it)" } ?: ""),
                        fontSize = 14.sp,
                    )
                }
            }
        }
        if (ui.lookAlikes.isNotEmpty()) {
            SectionCard {
                Text("Look-alikes", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                ui.lookAlikes.forEach { la ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        if (la.isToxic) Icon(Icons.Filled.Warning, "Toxic", tint = NunuColors.Danger, modifier = Modifier.size(18.dp))
                        Column {
                            Text(la.name + if (la.isToxic) " (toxic)" else "", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            la.feature?.let { Text(it, color = NunuColors.TextSecondary, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }

        SectionCard {
            Text("Sources", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (ui.citations.isEmpty()) Text("No citation linked yet.", color = NunuColors.TextSecondary, fontSize = 13.sp)
            ui.citations.forEach { c ->
                Text(
                    "${c.author} (${c.year}). ${c.title}." + (c.journalOrDoi?.let { " $it." } ?: "") + (c.page?.let { " $it" } ?: ""),
                    fontSize = 13.sp,
                )
            }
        }
    }
}
