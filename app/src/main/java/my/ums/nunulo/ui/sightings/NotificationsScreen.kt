package my.ums.nunulo.ui.sightings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

class NotificationsViewModel(private val repo: NotificationRepository) : ViewModel() {
    var items by mutableStateOf<List<NotificationRow>>(emptyList())
        private set
    var error by mutableStateOf(false)
        private set

    fun load() {
        viewModelScope.launch {
            repo.list().onSuccess { items = it; error = false }.onFailure { error = true }
            // Opening the list counts as reading the alerts.
            repo.markAllRead()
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
        if (vm.error) item { Text("Could not load notifications. Check your internet connection.", color = NunuColors.TextSecondary) }
        if (!vm.error && vm.items.isEmpty()) item { Text("No notifications yet.", color = NunuColors.TextSecondary) }
        items(vm.items, key = { it.id }) { n ->
            SectionCard {
                Text(n.title, fontWeight = if (n.isRead) FontWeight.Medium else FontWeight.Bold)
                Text(n.message, fontSize = 14.sp)
                Text(n.createdAt.take(10), color = NunuColors.TextSecondary, fontSize = 12.sp)
            }
        }
    }
}
