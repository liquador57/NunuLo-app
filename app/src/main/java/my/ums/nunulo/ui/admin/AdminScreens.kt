package my.ums.nunulo.ui.admin

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.AnalyticsDto
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.data.remote.ExpertProfileDto
import my.ums.nunulo.data.remote.ExportRow
import my.ums.nunulo.data.remote.NewCitation
import my.ums.nunulo.data.remote.PlantIdUsage
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.ExpertRepository
import my.ums.nunulo.data.repository.isExpertReviewed
import my.ums.nunulo.data.repository.reviewPillText
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// The admin home screen (AdminScreen) and its ViewModel. It shows one tab at a time: the plant
// library, analytics, published sources, user roles and the researcher export. The Analytics and
// Sources tabs live in AdminAnalyticsTab.kt and AdminSourcesTab.kt.
//
// Role rules (the database enforces the same rules, so the app hiding a button is not the only guard):
//  - Experts can curate the library (add/edit plants and sources) but only admins delete.
//  - Admins move other users between citizen and expert.
//  - Nobody can change their own role, and an admin's role cannot be changed in the app.

/** The admin home tabs, in the order they are shown. */
enum class AdminTab(val label: String) {
    LIBRARY("Library"), EXPERTS("Experts"), SOURCES("Sources"), USERS("User roles"), ANALYTICS("Analytics"), EXPORT("Export")
}

/** The two roles an admin can move another user between. */
private val ASSIGNABLE_ROLES = listOf("citizen", "expert")

/** State and actions for the admin home screen, shared by admins and (with fewer tabs) experts. */
class AdminViewModel(
    private val admin: AdminRepository,
    private val library: LibraryRepository,
    private val experts: ExpertRepository,
    /** The signed-in user; their own role cannot be changed. */
    val myUserId: String? = null,
    /** Admins see every tab. Experts only curate the library (Library and Sources). */
    val isAdmin: Boolean = true,
) : ViewModel() {
    val tabs = if (isAdmin) AdminTab.entries.toList() else listOf(AdminTab.LIBRARY, AdminTab.SOURCES)
    private var shownTab by mutableStateOf(AdminTab.LIBRARY)
    var tab: AdminTab
        get() = shownTab
        set(value) {
            shownTab = value
            message = null // a message about another tab ("Could not export") must not follow the admin around
        }
    var plants by mutableStateOf<List<PlantEntity>>(emptyList())
        private set
    var users by mutableStateOf<List<ProfileDto>>(emptyList())
        private set
    var citations by mutableStateOf<List<CitationDto>>(emptyList())
        private set
    var analytics by mutableStateOf<AnalyticsDto?>(null)
        private set
    /** How many published (herbarium) records each plant has on the map, by plant id. */
    var referenceCounts by mutableStateOf<Map<Long, Int>>(emptyMap())
        private set
    /** One line about the last GBIF fetch, or about what is on the map now. */
    var gbifStatus by mutableStateOf<String?>(null)
        private set
    var importingGbif by mutableStateOf(false)
        private set

    /** Asks the server to fetch herbarium records from GBIF for every plant, then re-syncs the library. */
    fun importGbif() {
        if (importingGbif) return
        viewModelScope.launch {
            importingGbif = true
            gbifStatus = "Fetching from GBIF… this can take a minute."
            admin.importGbif()
                .onSuccess { r ->
                    gbifStatus = "Fetched ${r.imported} records for ${r.plants} plants." +
                        if (r.failed.isEmpty()) "" else " Could not fetch: ${r.failed.joinToString()}. Try again later."
                }
                .onFailure { gbifStatus = "Could not reach GBIF. Check your connection and try again." }
            importingGbif = false
            load()
        }
    }

    /** Every expert application (admins only). */
    var applications by mutableStateOf<List<ExpertProfileDto>>(emptyList())
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var credits by mutableStateOf("Checking Plant.id credits…")
        private set

    /** Loads everything the tabs show. Admin-only data (credits, users, analytics) is skipped for experts. */
    fun load() {
        if (isAdmin) viewModelScope.launch {
            credits = admin.plantIdUsage().fold(onSuccess = ::describeUsage, onFailure = ::describeUsageError)
        }
        viewModelScope.launch {
            library.refresh()
            plants = library.plantsById().values.sortedBy { it.localName }
            referenceCounts = library.referenceCounts()
            admin.citations().onSuccess { citations = it }
            if (isAdmin) {
                admin.users().onSuccess { users = it }.onFailure { message = "Could not load users." }
                admin.analytics().onSuccess { analytics = it }
                experts.applications().onSuccess { applications = it }
            }
        }
    }

    /** Validates and saves edits to a source; [onDone] closes the edit dialog on success. */
    fun saveCitation(c: CitationDto, author: String, year: String, title: String, journal: String, onDone: () -> Unit) {
        val y = parseSourceYear(year)
        if (author.isBlank() || title.isBlank() || y == null) {
            message = "Enter the author, title and a valid year."
            return
        }
        viewModelScope.launch {
            admin.updateCitation(c.id, NewCitation(author.trim(), y, title.trim(), journal.trimOrNull()))
                .onSuccess { message = "Source updated."; onDone(); reloadCitations() }
                .onFailure { message = "Could not update the source." }
        }
    }

    /** Deletes a source (admins only). The database refuses if a plant would be left without a source. */
    fun deleteCitation(c: CitationDto) {
        viewModelScope.launch {
            admin.deleteCitation(c.id)
                .onSuccess { message = "Source deleted."; reloadCitations() }
                .onFailure { e -> message = dbMessage(e, "Could not delete the source.") }
        }
    }

    private suspend fun reloadCitations() {
        admin.citations().onSuccess { citations = it }
        library.refresh()
    }

    /**
     * Writes confirmed sightings to a CSV or JSON file and opens the share sheet.
     * The file goes in the app's cache folder and is shared through the FileProvider, so other apps
     * get temporary read access to just this file.
     */
    fun export(context: Context, asJson: Boolean) {
        viewModelScope.launch {
            message = "Preparing export…"
            admin.exportConfirmed().onSuccess { rows ->
                // File writing is blocking I/O, so it runs off the main thread.
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val name = "nunulo_confirmed_sightings_${LocalDate.now()}.${if (asJson) "json" else "csv"}"
                    File(dir, name).apply { writeText(if (asJson) Json.encodeToString(rows) else toCsv(rows)) }
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val share = Intent(Intent.ACTION_SEND)
                    .setType(if (asJson) "application/json" else "text/csv")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(share, "Share export"))
                message = "Exported ${rows.size} confirmed " + if (rows.size == 1) "sighting." else "sightings."
            }.onFailure { message = "Could not export. Check your connection." }
        }
    }

    /** Approves or rejects an expert application. [note] records how the credentials were checked. */
    fun decideExpert(application: ExpertProfileDto, approve: Boolean, note: String) {
        viewModelScope.launch {
            experts.decide(application.userId, approve, note)
                .onSuccess { message = "${application.fullName} was ${if (approve) "approved" else "not approved"}." }
                .onFailure { e -> message = dbMessage(e, "Could not save the decision. Check your connection.") }
            load()
        }
    }

    /** Enters an expert's details on their behalf; it becomes a waiting application to approve. */
    fun enterExpert(user: ProfileDto, form: ExpertForm, isDemo: Boolean) {
        viewModelScope.launch {
            experts.enterForUser(user.id, form, isDemo)
                .onSuccess { message = "Saved. Approve it below, with a note on how you checked." }
                .onFailure { e -> message = dbMessage(e, "Could not save the expert's details.") }
            load()
        }
    }

    /** True when [user] has an approved expert application, so the Expert role can be chosen for them. */
    fun hasApprovedApplication(user: ProfileDto): Boolean =
        applications.any { it.userId == user.id && it.status == "approved" }

    /** Changes another user's role (admins only; the database also refuses self-changes and admin changes). */
    fun setRole(user: ProfileDto, role: String) {
        viewModelScope.launch {
            admin.setRole(user.id, role)
                .onSuccess { message = "${user.displayName} is now $role." }
                .onFailure { e -> message = dbMessage(e, "Could not change the role.") }
            load()
        }
    }
}

/** The Plant.id balance as one line, e.g. "120 credits left of 200 · 80 used". */
internal fun describeUsage(u: PlantIdUsage): String = when {
    !u.configured -> "No Plant.id key set; identification runs in demo mode."
    u.remaining == null -> "Plant.id key is set, but it did not report a balance."
    else -> {
        val limit = u.limit?.let { " of $it" } ?: ""
        val used = u.used?.let { " · $it used" } ?: ""
        val blocked = if (u.canUse == false) " · key is blocked" else ""
        "${u.remaining} credits left$limit$used$blocked"
    }
}

/** A friendly reason the Plant.id balance check failed. */
private fun describeUsageError(e: Throwable): String {
    val msg = e.message.orEmpty()
    return when {
        "Admins only" in msg -> "Only admins can see Plant.id credits."
        "Plant.id error" in msg -> "Plant.id did not answer the balance check. Try again later."
        else -> "Could not check Plant.id credits. Check your connection."
    }
}

/**
 * Builds the CSV export. Every value is wrapped in double quotes (with inner quotes doubled) so commas
 * and line breaks inside place names cannot break the columns; missing values are left empty.
 */
private fun toCsv(rows: List<ExportRow>): String {
    fun cell(v: Any?) = v?.toString()?.let { "\"" + it.replace("\"", "\"\"") + "\"" } ?: ""
    val header = "sighting_id,scientific_name,local_name,latitude,longitude,is_blurred,location_name,api_confidence," +
        "is_wild,location_source,gps_accuracy_m,confirmed_by,confirmed_at"
    val lines = rows.map {
        listOf(
            it.sightingId, it.scientificName, it.localName, it.latitude, it.longitude, it.isBlurred,
            it.locationName, it.apiConfidence, it.isWild, it.locationSource, it.gpsAccuracyM, it.confirmedBy,
            it.confirmedAt,
        ).joinToString(",") { v -> cell(v) }
    }
    return (listOf(header) + lines).joinToString("\n")
}

private fun String.capitalised(): String = replaceFirstChar { it.uppercase() }

/**
 * The admin home screen. One LazyColumn holds the header, tab chips and the selected tab's items,
 * so long lists (plants, users, sources) scroll smoothly. Dialogs are kept as local UI state here.
 */
@Composable
fun AdminScreen(vm: AdminViewModel, onBack: () -> Unit, onEditPlant: (Long) -> Unit, onNewPlant: () -> Unit) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<CitationDto?>(null) }
    var deleting by remember { mutableStateOf<CitationDto?>(null) }
    var roleChange by remember { mutableStateOf<Pair<ProfileDto, String>?>(null) }
    var onlyAwaitingReview by remember { mutableStateOf(false) }
    var deciding by remember { mutableStateOf<Pair<ExpertProfileDto, Boolean>?>(null) }
    var addingExpert by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.load() }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader(if (vm.isAdmin) "Admin" else "Library curation", onBack = onBack) }
        item { TabChips(vm) }
        if (vm.isAdmin) item { CreditsCard(vm.credits) }
        vm.message?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        when (vm.tab) {
            AdminTab.LIBRARY -> libraryTab(
                vm, onlyAwaitingReview, onToggleAwaiting = { onlyAwaitingReview = !onlyAwaitingReview },
                onEditPlant, onNewPlant,
            )
            AdminTab.ANALYTICS -> analyticsTab(vm.analytics)
            AdminTab.SOURCES -> sourcesTab(vm, onEdit = { editing = it }, onDelete = { deleting = it })
            AdminTab.EXPORT -> exportTab(onExport = { asJson -> vm.export(context, asJson) })
            AdminTab.USERS -> usersTab(
                vm.users, vm.myUserId, canBeExpert = vm::hasApprovedApplication,
                onRoleChosen = { user, role -> roleChange = user to role },
            )
            AdminTab.EXPERTS -> expertsTab(
                vm.applications,
                onDecide = { application, approve -> deciding = application to approve },
                onAdd = { addingExpert = true },
            )
        }
    }

    deciding?.let { (application, approve) ->
        DecideExpertDialog(
            application, approve,
            onConfirm = { note -> deciding = null; vm.decideExpert(application, approve, note) },
            onDismiss = { deciding = null },
        )
    }
    if (addingExpert) {
        AddExpertDialog(
            // Kept until the user list changes, so the open dialog is not recomposed with a fresh copy each time.
            candidates = remember(vm.users) { vm.users.filter { it.role == "citizen" } },
            onSave = { user, form, isDemo -> addingExpert = false; vm.enterExpert(user, form, isDemo) },
            onDismiss = { addingExpert = false },
        )
    }

    editing?.let { c ->
        CitationEditDialog(
            c,
            onSave = { a, y, t, j -> vm.saveCitation(c, a, y, t, j) { editing = null } },
            onDismiss = { editing = null },
        )
    }
    roleChange?.let { (u, r) ->
        ConfirmDialog(
            title = "Make ${u.displayName} ${r.capitalised()}?",
            text = if (r == "expert") "They will be able to review sightings and add or edit plants and sources."
            else "They will lose access to the review queue and library editing.",
            confirm = "Change role",
            onConfirm = { roleChange = null; vm.setRole(u, r) },
            onDismiss = { roleChange = null },
        )
    }
    deleting?.let { c ->
        ConfirmDialog(
            title = "Delete this source?",
            text = "${c.author} (${c.year}). ${c.title}",
            confirm = "Delete",
            onConfirm = { deleting = null; vm.deleteCitation(c) },
            onDismiss = { deleting = null },
        )
    }
}

/** A horizontally scrolling row of tab chips (experts only get Library and Sources). */
@Composable
private fun TabChips(vm: AdminViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        vm.tabs.forEach { t -> FilterChip(vm.tab == t, { vm.tab = t }, label = { Text(t.label) }) }
    }
}

@Composable
private fun CreditsCard(credits: String) {
    SectionCard {
        Text("Plant.id credits", fontWeight = FontWeight.SemiBold)
        Text(credits, color = NunuColors.TextSecondary, fontSize = 13.sp)
    }
}

/** Library tab: an "Add a plant" button and every plant, tap to edit. */
private fun LazyListScope.libraryTab(
    vm: AdminViewModel,
    onlyAwaitingReview: Boolean,
    onToggleAwaiting: () -> Unit,
    onEditPlant: (Long) -> Unit,
    onNewPlant: () -> Unit,
) {
    val plants = vm.plants
    item { PrimaryButton("Add a plant", onClick = onNewPlant) }
    item {
        // The map's "published records" layer: herbarium specimens from GBIF. Only admins can fetch them.
        SectionCard {
            Text("Herbarium records (GBIF)", fontWeight = FontWeight.SemiBold)
            Text(
                vm.gbifStatus ?: "${vm.referenceCounts.values.sum()} records for ${vm.referenceCounts.size} plants are on the map.",
                color = NunuColors.TextSecondary, fontSize = 13.sp,
            )
            if (vm.isAdmin) {
                SecondaryButton(
                    if (vm.importingGbif) "Fetching…" else "Fetch herbarium records (GBIF)",
                    onClick = vm::importGbif, enabled = !vm.importingGbif,
                )
            }
        }
    }
    // Entries no real expert has signed off yet; the filter lets an expert work through just those.
    val awaiting = plants.filter { !isExpertReviewed(it.reviewedByLabel, it.reviewIsDemo) }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!onlyAwaitingReview, { if (onlyAwaitingReview) onToggleAwaiting() }, label = { Text("All ${plants.size}") })
            FilterChip(onlyAwaitingReview, { if (!onlyAwaitingReview) onToggleAwaiting() }, label = { Text("Awaiting review ${awaiting.size}") })
        }
    }
    items(if (onlyAwaitingReview) awaiting else plants, key = { it.id }) { p ->
        val status = if (p.isSample) "Sample entry" else reviewPillText(p.reviewedByLabel, p.reviewIsDemo)
        val records = vm.referenceCounts[p.id] ?: 0
        PlantRow(p.localName, p.scientificName, "${if (records == 1) "1 record" else "$records records"} · $status", imageUrl = p.imageUrl) {
            onEditPlant(p.id)
        }
    }
}

/** Export tab: confirmed sightings as CSV or JSON for researchers. */
private fun LazyListScope.exportTab(onExport: (asJson: Boolean) -> Unit) {
    item {
        SectionCard {
            Text("Confirmed sightings for researchers", fontWeight = FontWeight.SemiBold)
            Text(
                "Only expert-confirmed sightings are exported. Locations the contributor blurred stay rounded " +
                    "to about 11 km. No names or emails are included.",
                color = NunuColors.TextSecondary, fontSize = 13.sp,
            )
            PrimaryButton("Export CSV (spreadsheet)", onClick = { onExport(false) })
            SecondaryButton("Export JSON", onClick = { onExport(true) })
        }
    }
}

/** User roles tab (admins only): one card per user. */
private fun LazyListScope.usersTab(
    users: List<ProfileDto>,
    myUserId: String?,
    canBeExpert: (ProfileDto) -> Boolean,
    onRoleChosen: (ProfileDto, String) -> Unit,
) {
    items(users, key = { it.id }) { u ->
        UserRoleCard(u, isMe = u.id == myUserId, canBeExpert = canBeExpert(u), onRoleChosen = onRoleChosen)
    }
}

/**
 * A user's name, points and role. Admins move other users between citizen and expert. Your own role
 * and other admins' roles are shown but cannot be changed here; the database enforces the same rules.
 * Tapping a chip only asks for confirmation; the change happens in the dialog.
 */
@Composable
private fun UserRoleCard(u: ProfileDto, isMe: Boolean, canBeExpert: Boolean, onRoleChosen: (ProfileDto, String) -> Unit) {
    SectionCard {
        Text(u.displayName, fontWeight = FontWeight.SemiBold)
        Text("${u.reputationPoints} points", color = NunuColors.TextSecondary, fontSize = 13.sp)
        when {
            isMe -> Text(
                "${u.role.capitalised()} · this is you. You cannot change your own role.",
                color = NunuColors.TextSecondary, fontSize = 13.sp,
            )
            u.role == "admin" -> Text(
                "Admin · an admin's role cannot be changed in the app.",
                color = NunuColors.TextSecondary, fontSize = 13.sp,
            )
            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ASSIGNABLE_ROLES.forEach { r ->
                        // "Expert" can only be chosen for someone whose credentials an admin has approved.
                        val allowed = r != "expert" || canBeExpert || u.role == "expert"
                        FilterChip(
                            u.role == r, { if (u.role != r) onRoleChosen(u, r) },
                            enabled = allowed, label = { Text(r.capitalised()) },
                        )
                    }
                }
                if (u.role != "expert" && !canBeExpert) {
                    Text(
                        "Needs an approved expert application first (Experts tab).",
                        color = NunuColors.TextSecondary, fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
