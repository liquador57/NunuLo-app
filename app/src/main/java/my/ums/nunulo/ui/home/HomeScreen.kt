package my.ums.nunulo.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.ui.SessionUi
import my.ums.nunulo.ui.components.IconCircle
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.theme.NunuColors

// Home tab: greeting, notification bell, offline-library status, the big "Identify a plant" card and shortcuts.
// Stateless: all data comes in from NunuLoNavHost (via AppViewModel), all actions go out as callbacks.

/** The Home tab. [waiting] is the expert review count (null for users who cannot review). */
@Composable
fun HomeScreen(
    session: SessionUi,
    plantCount: Int,
    syncError: Boolean,
    onScan: () -> Unit,
    onLibrary: () -> Unit,
    onMap: () -> Unit,
    onSaved: () -> Unit,
    onSignIn: () -> Unit,
    unread: Int = 0,
    waiting: Int? = null,
    onNotifications: () -> Unit = {},
    onReviewQueue: () -> Unit = {},
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        GreetingRow(session, unread, onNotifications)
        if (waiting != null && waiting > 0) {
            QuickCard(Icons.Filled.Notifications, "$waiting waiting for review",
                "Sightings from the community need an expert", onReviewQueue, Modifier.fillMaxWidth())
        }

        OfflineStatusPill(plantCount, syncError)
        IdentifyCard(onScan)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickCard(Icons.AutoMirrored.Filled.MenuBook, "Browse library", "Search by name or use", onLibrary, Modifier.weight(1f))
            QuickCard(Icons.Filled.Map, "Sightings map", "Where plants grow", onMap, Modifier.weight(1f))
        }
        if (session.signedIn) {
            QuickCard(Icons.Filled.Bookmark, "Saved plants", "Your bookmarks and field notes", onSaved, Modifier.fillMaxWidth())
        }

        // Wait until the session has loaded so a signed-in user never sees a flash of "Sign in".
        if (!session.signedIn && !session.loading) {
            Text("Sign in to log sightings and earn points.", color = NunuColors.TextSecondary, fontSize = 14.sp)
            SecondaryButton("Sign in", onClick = onSignIn)
        }
    }
}

/** "Selamat datang, <name>" plus the notification bell (signed-in users only) with its unread badge. */
@Composable
private fun GreetingRow(session: SessionUi, unread: Int, onNotifications: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Selamat datang,", color = NunuColors.TextSecondary, fontSize = 15.sp)
            Text(session.profile?.displayName ?: "Guest", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        if (session.signedIn) {
            IconButton(onClick = onNotifications) {
                BadgedBox(badge = {
                    if (unread > 0) Badge { Text(if (unread > 99) "99+" else unread.toString()) }
                }) {
                    val description = if (unread > 0) "Notifications, $unread unread" else "Notifications"
                    Icon(Icons.Filled.Notifications, contentDescription = description)
                }
            }
        }
    }
}

/** Green pill when the plant library is on the phone (works offline), amber when it has never downloaded. */
@Composable
private fun OfflineStatusPill(plantCount: Int, syncError: Boolean) {
    val offlineReady = plantCount > 0
    val tint = if (offlineReady) NunuColors.Success else NunuColors.Warning
    val message = when {
        offlineReady && syncError -> "Offline · showing $plantCount saved plants"
        offlineReady -> "Library available offline · $plantCount plants"
        else -> "Connect to the internet once to download the library"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .background(if (offlineReady) NunuColors.SuccessSoft else NunuColors.WarningSoft, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(if (offlineReady) Icons.Filled.CheckCircle else Icons.Filled.CloudOff, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(message, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** The big green call-to-action card that opens the Scan tab. */
@Composable
private fun IdentifyCard(onScan: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Primary),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onScan),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconCircle(Icons.Filled.PhotoCamera, NunuColors.PrimarySoft, NunuColors.Primary, size = 48)
            Text("Identify a plant", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Take a photo and match it to the Sabah medicinal plant library.", color = Color.White, fontSize = 14.sp)
        }
    }
}

/** Small white shortcut card: icon, title and one-line subtitle. */
@Composable
private fun QuickCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        border = BorderStroke(1.dp, NunuColors.Border),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = NunuColors.Primary)
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, color = NunuColors.TextSecondary, fontSize = 12.sp)
        }
    }
}
