package my.ums.nunulo.ui.me

import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.components.StateView
import my.ums.nunulo.ui.components.LoadState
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
import my.ums.nunulo.data.remote.BadgeRow
import my.ums.nunulo.data.repository.Progress
import my.ums.nunulo.data.repository.ProgressRepository
import my.ums.nunulo.ui.components.IconCircle
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// Badges and leaderboard: the user's points, progress to the next badge, all badges, and the top contributors.
// ProgressViewModel holds the loaded data in Compose `mutableStateOf`, so the screen recomposes when it arrives.

/** Loads points, badges and leaderboard from the server. Online only; on failure an [error] message is shown. */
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

/** Badges and leaderboard screen. Reloads on each visit so newly confirmed sightings show up. */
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
        if (p == null) {
            // Nothing loaded yet: a spinner, or the error with a Retry button.
            val state: LoadState<Unit> = vm.error?.let { LoadState.Error(it) } ?: LoadState.Loading
            item { StateView(state, onRetry = vm::load) {} }
            return@LazyColumn
        }
        // A refresh failed but the earlier numbers are still shown.
        vm.error?.let { item { Text(it, style = NunuType.body, color = NunuColors.Danger) } }

        item { PointsCard(p) }

        item { SectionLabel("Badges") }
        items(p.badges, key = { it.id }) { b -> BadgeCard(b, earnedAt = p.earned[b.id]) }

        item { SectionLabel("Top contributors, by points") }
        item { LeaderboardCard(p) }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = NunuType.heading)
}

/**
 * Points total and a bar showing progress from the last badge earned to the next one.
 * Example: badges at 100 and 250, user has 175 → bar = (175 − 100) / (250 − 100) = 50%.
 * Relies on [Progress.badges] being ordered by threshold, lowest first (ProgressRepository orders the query).
 */
@Composable
private fun PointsCard(p: Progress) {
    val points = p.stats.points
    val next = p.badges.firstOrNull { it.threshold > points }
    val previous = p.badges.lastOrNull { it.threshold <= points }?.threshold ?: 0
    SectionCard {
        Text("$points points", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "${p.stats.confirmed} confirmed of ${p.stats.total} " + if (p.stats.total == 1L) "sighting" else "sightings",
            color = NunuColors.TextSecondary, fontSize = 14.sp,
        )
        if (next != null) {
            LinearProgressIndicator(
                progress = { (points - previous).toFloat() / (next.threshold - previous) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("${next.threshold - points} points to ${next.name}", fontSize = 13.sp)
        } else {
            Text("You have every badge. Terima kasih!", fontSize = 13.sp)
        }
        Text(
            "+10 for each sighting, +50 when an expert confirms it as growing wild.",
            style = NunuType.small, color = NunuColors.TextSecondary,
        )
    }
}

/** One badge: trophy and earned date if [earnedAt] is set, otherwise a lock and the points needed. */
@Composable
private fun BadgeCard(badge: BadgeRow, earnedAt: String?) {
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (earnedAt != null) {
                IconCircle(Icons.Filled.EmojiEvents, NunuColors.PrimarySoft, NunuColors.Primary, size = 44)
            } else {
                IconCircle(Icons.Filled.Lock, NunuColors.Page, NunuColors.TextSecondary, size = 44)
            }
            Column(Modifier.weight(1f)) {
                Text(badge.name, fontWeight = FontWeight.SemiBold)
                Text(badge.description ?: "", color = NunuColors.TextSecondary, fontSize = 13.sp)
                Text(
                    // take(10) keeps the yyyy-MM-dd part of the timestamp.
                    if (earnedAt != null) "Earned ${earnedAt.take(10)}" else "Unlocks at ${badge.threshold} points",
                    color = if (earnedAt != null) NunuColors.Success else NunuColors.TextSecondary, style = NunuType.small,
                )
            }
        }
    }
}

/** Ranked list by points; the current user's row is bold and marked "(you)". */
@Composable
private fun LeaderboardCard(p: Progress) {
    SectionCard {
        if (p.leaders.isEmpty()) Text("No contributors yet.", color = NunuColors.TextSecondary)
        p.leaders.forEachIndexed { i, l ->
            val me = l.userId != null && l.userId == p.myUserId
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                Text(
                    if (me) "${l.displayName} (you)" else l.displayName,
                    fontWeight = if (me) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f),
                )
                Text("${l.points} pts · ${l.confirmed} confirmed", color = NunuColors.TextSecondary, fontSize = 13.sp)
            }
        }
    }
}
