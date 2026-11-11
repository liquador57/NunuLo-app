package my.ums.nunulo.ui.sightings

import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.components.StateView
import my.ums.nunulo.ui.components.LoadState
import my.ums.nunulo.ui.components.ConfirmDialog
import androidx.compose.runtime.remember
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
    var loading by mutableStateOf(true)
        private set

    /** What the screen should draw: a spinner, an error with Retry, an empty message, or the list. */
    val state: LoadState<List<NotificationRow>>
        get() = when {
            loading && items.isEmpty() -> LoadState.Loading
            error -> LoadState.Error("Could not load notifications. Check your internet connection.")
            items.isEmpty() -> LoadState.Empty(
                "No notifications yet", "You will be told here when an expert reviews one of your sightings.",
            )
            else -> LoadState.Content(items)
        }

    fun load() {
        viewModelScope.launch {
            loading = true
            repo.list()
                .onSuccess {
                    items = it
                    error = false
                }
                .onFailure { error = true }
            loading = false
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
    var askClear by remember { mutableStateOf(false) }
    if (askClear) {
        ConfirmDialog(
            title = "Clear all notifications?",
            lossText = "All ${vm.items.size} notifications are deleted. Your sightings and points are not affected. This cannot be undone.",
            confirmLabel = "Clear all",
            onConfirm = { askClear = false; vm.clearAll() },
            onDismiss = { askClear = false },
        )
    }
    val state = vm.state
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Notifications", onBack = onBack) }
        if (state is LoadState.Content) {
            item { TextButton(onClick = { askClear = true }) { Text("Clear all", style = NunuType.body, color = NunuColors.Danger) } }
            items(state.value, key = { it.id }) { n ->
                NotificationCard(n, onDelete = { vm.delete(n.id) })
            }
        } else {
            item { StateView(state, onRetry = vm::load) {} }
        }
    }
}

/** One notification. Unread ones have a bold title (the "read" flag is from before this visit). */
@Composable
private fun NotificationCard(n: NotificationRow, onDelete: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(n.title, style = NunuType.body, fontWeight = if (n.isRead) FontWeight.Medium else FontWeight.Bold)
                Text(n.message, style = NunuType.body)
                Text(n.createdAt.take(10), style = NunuType.small, color = NunuColors.TextSecondary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Close, contentDescription = "Delete notification", tint = NunuColors.TextSecondary)
            }
        }
    }
}
