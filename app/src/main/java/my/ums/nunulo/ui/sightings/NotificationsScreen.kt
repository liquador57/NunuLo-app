package my.ums.nunulo.ui.sightings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import my.ums.nunulo.data.remote.NotificationRow
import my.ums.nunulo.data.repository.NotificationRepository
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// Screen + ViewModel: the in-app notifications list (e.g. "your sighting was confirmed"). The rows come from the
// Supabase `notifications` table, so they are still here after a push alert (FCM) has been swiped away.

/** Loads, deletes and clears the user's notifications. */
class NotificationsViewModel(private val repo: NotificationRepository) : ViewModel() {
    var items by mutableStateOf<List<NotificationRow>>(emptyList())
        private set
    var error by mutableStateOf(false)
        private set

    fun load() {
        viewModelScope.launch {
            repo.list()
                .onSuccess {
                    items = it
                    error = false
                }
                .onFailure { error = true }
            // Opening the list counts as reading the alerts.
            repo.markAllRead()
        }
    }

    /** Removes the row from the screen only after the server delete succeeded. */
    fun delete(id: Long) {
        viewModelScope.launch {
            repo.delete(id).onSuccess { items = items.filterNot { it.id == id } }
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repo.clearAll().onSuccess { items = emptyList() }
        }
    }
}

@Composable
fun NotificationsScreen(vm: NotificationsViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.load() }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Notifications", onBack = onBack) }
        if (vm.items.isNotEmpty()) item {
            TextButton(onClick = vm::clearAll) { Text("Clear all", color = NunuColors.Danger) }
        }
        if (vm.error) item {
            Text("Could not load notifications. Check your internet connection.", color = NunuColors.TextSecondary)
        }
        if (!vm.error && vm.items.isEmpty()) item { Text("No notifications yet.", color = NunuColors.TextSecondary) }
        items(vm.items, key = { it.id }) { n ->
            NotificationCard(n, onDelete = { vm.delete(n.id) })
        }
    }
}

/** One notification. Unread ones have a bold title (the "read" flag is from before this visit). */
@Composable
private fun NotificationCard(n: NotificationRow, onDelete: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(n.title, fontWeight = if (n.isRead) FontWeight.Medium else FontWeight.Bold)
                Text(n.message, fontSize = 14.sp)
                Text(n.createdAt.take(10), color = NunuColors.TextSecondary, fontSize = 12.sp)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Close, contentDescription = "Delete notification", tint = NunuColors.TextSecondary)
            }
        }
    }
}
