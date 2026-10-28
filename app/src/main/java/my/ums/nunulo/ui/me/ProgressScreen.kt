package my.ums.nunulo.ui.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.Progress
import my.ums.nunulo.data.repository.ProgressRepository
import my.ums.nunulo.ui.components.IconCircle
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

class ProgressViewModel(private val repo: ProgressRepository) : ViewModel() {
    var progress by mutableStateOf<Progress?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun load() {
        viewModelScope.launch {
            repo.load()
                .onSuccess { progress = it; error = null }
                .onFailure { error = "Could not load your progress. Check your internet connection." }
        }
    }
}

@Composable
fun ProgressScreen(vm: ProgressViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.load() }
    val p = vm.progress

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Badges and leaderboard", onBack = onBack) }
        vm.error?.let { item { Text(it, color = NunuColors.Danger, fontSize = 14.sp) } }
        if (p == null) return@LazyColumn

        item {
            val next = p.badges.firstOrNull { it.threshold > p.stats.points }
            val previous = p.badges.lastOrNull { it.threshold <= p.stats.points }?.threshold ?: 0
            SectionCard {
                Text("${p.stats.points} points", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${p.stats.confirmed} confirmed of ${p.stats.total} " + if (p.stats.total == 1L) "sighting" else "sightings",
                    color = NunuColors.TextSecondary, fontSize = 14.sp,
                )
                if (next != null) {
                    LinearProgressIndicator(
                        progress = { (p.stats.points - previous).toFloat() / (next.threshold - previous) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("${next.threshold - p.stats.points} points to ${next.name}", fontSize = 13.sp)
                } else {
                    Text("You have every badge. Terima kasih!", fontSize = 13.sp)
                }
                Text("+10 for each sighting, +50 when an expert confirms it.", color = NunuColors.TextSecondary, fontSize = 12.sp)
            }
        }

        item { Text("BADGES", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NunuColors.TextSecondary) }
        items(p.badges, key = { it.id }) { b ->
            val earnedAt = p.earned[b.id]
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (earnedAt != null) IconCircle(Icons.Filled.EmojiEvents, NunuColors.PrimarySoft, NunuColors.Primary, size = 44)
                    else IconCircle(Icons.Filled.Lock, NunuColors.Page, NunuColors.TextSecondary, size = 44)
                    Column(Modifier.weight(1f)) {
                        Text(b.name, fontWeight = FontWeight.SemiBold)
                        Text(b.description ?: "", color = NunuColors.TextSecondary, fontSize = 13.sp)
                        Text(
                            if (earnedAt != null) "Earned ${earnedAt.take(10)}" else "Unlocks at ${b.threshold} points",
                            color = if (earnedAt != null) NunuColors.Success else NunuColors.TextSecondary, fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        item { Text("TOP CONTRIBUTORS · BY POINTS", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NunuColors.TextSecondary) }
        item {
            SectionCard {
                if (p.leaders.isEmpty()) Text("No contributors yet.", color = NunuColors.TextSecondary)
                p.leaders.forEachIndexed { i, l ->
                    val me = l.userId != null && l.userId == p.myUserId
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                        Text(if (me) "${l.displayName} (you)" else l.displayName,
                            fontWeight = if (me) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        Text("${l.points} pts · ${l.confirmed} confirmed", color = NunuColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
