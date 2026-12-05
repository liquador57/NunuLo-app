package my.ums.nunulo.ui.home

import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import my.ums.nunulo.ui.theme.pressScale
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.LeafFringe
import my.ums.nunulo.ui.theme.LeafCorner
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
    val namesWaiting: Int? = null,
    val claimsWaiting: Int? = null,
    /** Expert: their own sightings, which only another expert can review. */
    val ownWaiting: Int = 0,
    /** Expert: library entries with no expert sign-off yet. */
    val plantsAwaitingReview: Int = 0,
    /** Admin: expert applications waiting for a decision. */
    val pendingApplications: Int? = null,
    /** Admin: the Plant.id balance as one line, or null while it loads. */
    val credits: String? = null,
)

/** A count, or a dash while it is not known (still loading, or offline since the app started). */
fun countText(count: Int?): String = count?.toString() ?: "–"

/** A count with its word, "1 claim" or "2 claims"; "– claims" while the number is not known. */
fun countOf(count: Int?, one: String, many: String = one + "s"): String = "${countText(count)} ${if (count == 1) one else many}"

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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HomeHeader(session, data, actions.onNotifications)
        // The cards start just below the leaf tips, so the whole canopy edge stays visible.
        Column(
            verticalArrangement = Arrangement.spacedBy(NunuSpace.l),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
        ) {
            when (session.profile?.role.takeIf { session.signedIn }) {
                "expert" -> ExpertHome(data, actions)
                "admin" -> AdminHome(data, actions)
                else -> CitizenHome(data, actions)
            }
        }
    }
}

/** Guests and citizens: identify first, then their own sightings (or a sign-in prompt), then library and map. */
@Composable
private fun CitizenHome(data: HomeData, actions: HomeActions) {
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
        QuickCard(
            "Library", "Search by name or use", NunuColors.LeafSoft, NunuColors.Deep, mirrored = false,
            onClick = actions.onLibrary, modifier = Modifier.weight(1f),
        )
        QuickCard(
            "Map", "Where herbs grow", NunuColors.Sand, Color(0xFF4A3410), mirrored = true,
            onClick = actions.onMap, modifier = Modifier.weight(1f),
        )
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
    BigCountCard(data.waiting, if (data.waiting == 1) "sighting waiting for you" else "sightings waiting for you", actions.onReviewQueue)
    // Without this, an expert who sends a sighting would look for it in their own queue and not find it.
    if (data.ownWaiting > 0) LinkCard(
        if (data.ownWaiting == 1) "1 sighting you sent" else "${data.ownWaiting} sightings you sent",
        "waiting for another expert", actions.onMySightings,
    )
    LinkCard(
        countOf(data.plantsAwaitingReview, "library entry", "library entries"), "awaiting your review", actions.onCuration,
    )
    LinkCard(
        "${countOf(data.namesWaiting, "local name")} · ${countOf(data.claimsWaiting, "claim")}", "to check", actions.onReviewQueue,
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
        "${countOf(data.waiting, "sighting")} waiting", "Only an expert can review them", actions.onReviewQueue,
        trailing = Icons.Filled.Visibility,
    )
    ScanRow(actions.onScan)
}

/**
 * The green header: app name, notification bell (signed-in users), "Welcome, <name>" and the offline-library pill,
 * with two pale leaves in its corners and a fringe of hanging leaves along its bottom edge.
 */
@Composable
private fun HomeHeader(session: SessionUi, data: HomeData, onNotifications: () -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().background(NunuColors.Primary)) {
            LeafCorner(Modifier.align(Alignment.TopEnd).offset(x = 40.dp, y = (-24).dp).size(150.dp), HeaderLeaf)
            LeafCorner(Modifier.align(Alignment.BottomStart).offset(x = (-40).dp, y = 30.dp).size(130.dp), HeaderLeaf, mirrored = true)
            Column(
                verticalArrangement = Arrangement.spacedBy(NunuSpace.xs),
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = MIN_TOUCH)) {
                    Text("NunuLo", style = NunuType.cardTitle.copy(fontSize = 22.sp), color = NunuColors.Page, modifier = Modifier.weight(1f))
                    if (session.signedIn) {
                        IconButton(onClick = onNotifications) {
                            BadgedBox(badge = {
                                if (data.unread > 0) Badge { Text(if (data.unread > 99) "99+" else data.unread.toString()) }
                            }) {
                                val description = if (data.unread > 0) "Notifications, ${data.unread} unread" else "Notifications"
                                Icon(Icons.Filled.Notifications, contentDescription = description, tint = NunuColors.Page)
                            }
                        }
                    }
                }
                Text("Welcome,", color = Color(0xFFCFE3C4), style = NunuType.body, modifier = Modifier.padding(top = NunuSpace.s))
                Text(session.profile?.displayName ?: "Guest", style = NunuType.displayMedium, color = Color.White)
                Box(Modifier.padding(top = NunuSpace.s)) { OfflineStatusPill(data.plantCount, data.syncError) }
            }
        }
        LeafFringe(Modifier, NunuColors.Primary)
    }
}

/** Leaves drawn on the green header: a slightly lighter green, so they read as foliage, not as content. */
private val HeaderLeaf = Color(0xFF2E7A50)

/** Green pill when the plant library is on the phone (works offline), amber when it has never downloaded. */
@Composable
private fun OfflineStatusPill(plantCount: Int, syncError: Boolean) {
    val offlineReady = plantCount > 0
    val tint = if (offlineReady) NunuColors.Deep else NunuColors.Warning
    val message = when {
        offlineReady && syncError -> "Offline · showing $plantCount saved plants"
        offlineReady -> "Library offline · $plantCount plants"
        else -> "Connect to the internet once to download the library"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NunuSpace.s),
        modifier = Modifier
            .background(if (offlineReady) Color(0xFFCFE8B8) else NunuColors.WarningSoft, NunuShapes.pill)
            .padding(horizontal = NunuSpace.m, vertical = NunuSpace.s),
    ) {
        Icon(if (offlineReady) Icons.Filled.CheckCircle else Icons.Filled.CloudOff, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(message, color = tint, style = NunuType.small)
    }
}

/** The big green call-to-action card that opens the Scan screen. */
@Composable
private fun IdentifyCard(onScan: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Card(
        shape = NunuShapes.leaf(36.dp, 8.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier.fillMaxWidth().pressScale(press)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onScan),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NunuSpace.l),
            modifier = Modifier.padding(20.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(64.dp).background(NunuColors.Sun, NunuShapes.leaf(32.dp, 8.dp)),
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = NunuColors.Deep, modifier = Modifier.size(28.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.xs)) {
                Text("Identify a plant", style = NunuType.cardTitle.copy(fontSize = 20.sp), color = NunuColors.Text)
                Text("Snap a leaf or flower to match it with the library", style = NunuType.small, color = NunuColors.TextSecondary)
            }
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
private fun BigCountCard(count: Int?, label: String, onClick: () -> Unit) {
    Card(
        shape = NunuShapes.leaf(36.dp, 8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Primary),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(20.dp)) {
            Column(Modifier.weight(1f)) {
                Text(countText(count), color = Color.White, style = NunuType.title)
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

/**
 * A shortcut tile (Library, Map): coloured leaf shape with a pale leaf in its corner. The two tiles side by side
 * mirror each other ([mirrored]).
 */
@Composable
private fun QuickCard(
    title: String,
    subtitle: String,
    background: Color,
    ink: Color,
    mirrored: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val press = remember { MutableInteractionSource() }
    val shape = NunuShapes.leaf(28.dp, 6.dp, mirrored)
    Box(
        modifier = modifier.height(108.dp).pressScale(press).clip(shape).background(background)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick),
    ) {
        LeafCorner(
            Modifier.align(Alignment.TopEnd).offset(x = 16.dp, y = (-14).dp).size(84.dp),
            color = ink.copy(alpha = 0.12f),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(title, style = NunuType.cardTitle, color = ink)
            Text(subtitle, style = NunuType.small, color = ink.copy(alpha = 0.85f))
        }
    }
}

/** The white bordered card every Home card is built on. */
@Composable
private fun WhiteCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        shape = NunuShapes.leaf(),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        border = BorderStroke(1.dp, NunuColors.Border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
