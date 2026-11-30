package my.ums.nunulo.ui.home

import my.ums.nunulo.ui.components.SectionCard
import androidx.compose.ui.text.font.FontStyle
import my.ums.nunulo.data.repository.shownName
import my.ums.nunulo.ui.components.NameModePicker
import my.ums.nunulo.ui.components.LocalSetNameMode
import my.ums.nunulo.ui.components.LocalNameMode
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import my.ums.nunulo.ui.SessionUi
import my.ums.nunulo.ui.SightingSummary
import my.ums.nunulo.ui.components.IconCircle
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// Home tab. Each role lands on its own tasks: a citizen sees "Identify a plant" and their sightings, an expert
// sees what is waiting for review, an admin sees what needs managing. Stateless: all data comes in from
// NunuLoNavHost (via AppViewModel) in [HomeData], all actions go out through [HomeActions].

/** Everything Home shows. Counts that do not apply to the signed-in role are null or 0. */
data class HomeData(
    val session: SessionUi,
    val plantCount: Int,
    val syncError: Boolean,
    val unread: Int = 0,
    /** Citizen: their sightings by status; null until loaded or when signed out. */
    val summary: SightingSummary? = null,
    /** Expert and admin: sightings waiting for review. */
    val waiting: Int? = null,
    /** Expert: local names and claims waiting to be checked. */
    val namesWaiting: Int = 0,
    val claimsWaiting: Int = 0,
    /** Expert: library entries with no expert sign-off yet. */
    val plantsAwaitingReview: Int = 0,
    /** Admin: expert applications waiting for a decision. */
    val pendingApplications: Int = 0,
    /** Admin: the Plant.id balance as one line, or null while it loads. */
    val credits: String? = null,
)

/** Where each tap on Home goes. */
data class HomeActions(
    val onScan: () -> Unit,
    val onLibrary: () -> Unit,
    val onMap: () -> Unit,
    val onSignIn: () -> Unit,
    val onNotifications: () -> Unit,
    val onMySightings: () -> Unit,
    val onReviewQueue: () -> Unit,
    val onCuration: () -> Unit,
    val onManage: () -> Unit,
)

@Composable
fun HomeScreen(data: HomeData, actions: HomeActions) {
    val session = data.session
    Column(
        verticalArrangement = Arrangement.spacedBy(NunuSpace.l),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        GreetingRow(session, data.unread, actions.onNotifications)
        when (session.profile?.role.takeIf { session.signedIn }) {
            "expert" -> ExpertHome(data, actions)
            "admin" -> AdminHome(data, actions)
            else -> CitizenHome(data, actions)
        }
    }
}

/** Guests and citizens: identify first, then their own sightings (or a sign-in prompt), then library and map. */
@Composable
private fun CitizenHome(data: HomeData, actions: HomeActions) {
    OfflineStatusPill(data.plantCount, data.syncError)
    IdentifyCard(actions.onScan)
    if (data.session.signedIn) {
        SightingsSummaryCard(data.summary, actions.onMySightings)
    } else if (!data.session.loading) {
        // Wait until the session has loaded so a signed-in user never sees a flash of "Sign in".
        Text("Sign in to log sightings and earn points.", color = NunuColors.TextSecondary, style = NunuType.body)
        SecondaryButton("Sign in", onClick = actions.onSignIn)
    }
    PlantNamesCard()
    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
        QuickCard(Icons.AutoMirrored.Filled.MenuBook, "Library", "Search by name or use", actions.onLibrary, Modifier.weight(1f))
        QuickCard(Icons.Filled.Map, "Map", "Where herbs grow", actions.onMap, Modifier.weight(1f))
    }
}

/** The plant-name setting, with an example of how a plant will be named. */
@Composable
private fun PlantNamesCard() {
    val mode = LocalNameMode.current
    val setMode = LocalSetNameMode.current
    // Misai kucing has all four kinds of name, so it shows the difference between the choices.
    val example = shownName("Misai kucing", "Orthosiphon aristatus", "Misai kucing (Malay); cat's whiskers, Java tea (English)", mode)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
            Column(Modifier.weight(1f)) {
                Text("Plant names", style = NunuType.bodyStrong)
                Text(
                    "e.g. ${example.text}", style = NunuType.small, color = NunuColors.TextSecondary,
                    fontStyle = if (example.italic) FontStyle.Italic else FontStyle.Normal,
                )
            }
            NameModePicker(mode, setMode)
        }
    }
}

/** Experts: the review queue first, then the library entries and community knowledge waiting for them. */
@Composable
private fun ExpertHome(data: HomeData, actions: HomeActions) {
    BigCountCard(data.waiting ?: 0, if (data.waiting == 1) "sighting waiting for you" else "sightings waiting for you", actions.onReviewQueue)
    LinkCard(
        "${data.plantsAwaitingReview} library entries", "awaiting your review", actions.onCuration,
    )
    LinkCard(
        "${data.namesWaiting} local names · ${data.claimsWaiting} claims", "to check", actions.onReviewQueue,
    )
    ScanRow(actions.onScan)
}

/** Admins: expert applications first, then Plant.id credits, the library, and a read-only view of the queue. */
@Composable
private fun AdminHome(data: HomeData, actions: HomeActions) {
    BigCountCard(
        data.pendingApplications,
        if (data.pendingApplications == 1) "expert application to check" else "expert applications to check",
        actions.onManage,
    )
    InfoCard("Plant.id credits", data.credits ?: "Checking…")
    LinkCard("Library", "${data.plantCount} plants on this phone", actions.onManage)
    // Admins can look at the queue but cannot decide anything: only a credentialed expert reviews.
    LinkCard(
        "${data.waiting ?: 0} sightings waiting", "Only an expert can review them", actions.onReviewQueue,
        trailing = Icons.Filled.Visibility,
    )
    ScanRow(actions.onScan)
}

/** "Welcome, <name>" plus the notification bell (signed-in users only) with its unread badge. */
@Composable
private fun GreetingRow(session: SessionUi, unread: Int, onNotifications: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Welcome,", color = NunuColors.TextSecondary, style = NunuType.body)
            Text(session.profile?.displayName ?: "Guest", style = NunuType.title)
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
        offlineReady -> "Library offline · $plantCount plants"
        else -> "Connect to the internet once to download the library"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NunuSpace.s),
        modifier = Modifier
            .background(if (offlineReady) NunuColors.SuccessSoft else NunuColors.WarningSoft, RoundedCornerShape(50))
            .padding(horizontal = NunuSpace.m, vertical = NunuSpace.s),
    ) {
        Icon(if (offlineReady) Icons.Filled.CheckCircle else Icons.Filled.CloudOff, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(message, color = tint, style = NunuType.small)
    }
}

/** The big green call-to-action card that opens the Scan screen. */
@Composable
private fun IdentifyCard(onScan: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Primary),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onScan),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            IconCircle(Icons.Filled.PhotoCamera, NunuColors.PrimarySoft, NunuColors.Primary, size = 48)
            Text("Identify a plant", color = Color.White, style = NunuType.title)
            Text("Take a photo to match it with the library", color = Color.White, style = NunuType.body)
        }
    }
}

/** The citizen's sightings as three numbers. Each has a word under it, so it never relies on colour alone. */
@Composable
private fun SightingsSummaryCard(summary: SightingSummary?, onOpen: () -> Unit) {
    WhiteCard(Modifier.clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My sightings", style = NunuType.bodyStrong, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NunuColors.TextSecondary)
        }
        if (summary == null) {
            Text("Your sightings appear here once you log one.", style = NunuType.small, color = NunuColors.TextSecondary)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
                CountTile(summary.waiting, "waiting", NunuColors.WarningSoft, NunuColors.Warning, Modifier.weight(1f))
                CountTile(summary.retake, "retake", NunuColors.DangerSoft, NunuColors.Danger, Modifier.weight(1f))
                CountTile(summary.confirmed, "confirmed", NunuColors.SuccessSoft, NunuColors.Success, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CountTile(count: Int, label: String, background: Color, foreground: Color, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.background(background, RoundedCornerShape(12.dp)).padding(vertical = NunuSpace.s),
    ) {
        Text(count.toString(), style = NunuType.title, color = foreground)
        Text(label, style = NunuType.small, color = foreground, textAlign = TextAlign.Center)
    }
}

/** The green card at the top of the expert's and admin's Home: one big number and what it counts. */
@Composable
private fun BigCountCard(count: Int, label: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Primary),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(20.dp)) {
            Column(Modifier.weight(1f)) {
                Text(count.toString(), color = Color.White, style = NunuType.title)
                Text(label, color = Color.White, style = NunuType.body)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White)
        }
    }
}

/** A white row card that goes somewhere: a title, a line under it, and an arrow (or another [trailing] icon). */
@Composable
private fun LinkCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: ImageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
) {
    WhiteCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = MIN_TOUCH)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = NunuType.bodyStrong)
                Text(subtitle, style = NunuType.small, color = NunuColors.TextSecondary)
            }
            Icon(trailing, contentDescription = null, tint = NunuColors.TextSecondary)
        }
    }
}

/** A white card that only shows information (no tap). */
@Composable
private fun InfoCard(title: String, body: String) {
    WhiteCard {
        Text(title, style = NunuType.bodyStrong)
        Text(body, style = NunuType.small, color = NunuColors.TextSecondary)
    }
}

/** Experts and admins have no Scan tab, so Home keeps a one-line way into it. */
@Composable
private fun ScanRow(onScan: () -> Unit) {
    WhiteCard(Modifier.clickable(onClick = onScan)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NunuSpace.m),
            modifier = Modifier.heightIn(min = MIN_TOUCH),
        ) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = NunuColors.Primary)
            Text("Identify a plant", style = NunuType.bodyStrong)
        }
    }
}

/** Small white shortcut card: icon, title and one-line subtitle. */
@Composable
private fun QuickCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier) {
    WhiteCard(modifier.clickable(onClick = onClick)) {
        Icon(icon, null, tint = NunuColors.Primary)
        Text(title, style = NunuType.bodyStrong)
        Text(subtitle, color = NunuColors.TextSecondary, style = NunuType.small)
    }
}

/** The white bordered card every Home card is built on. */
@Composable
private fun WhiteCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        border = BorderStroke(1.dp, NunuColors.Border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
