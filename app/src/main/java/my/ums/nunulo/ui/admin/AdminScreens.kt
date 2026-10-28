package my.ums.nunulo.ui.admin

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.ExportRow
import my.ums.nunulo.data.remote.NewCitation
import my.ums.nunulo.data.remote.NewLookAlike
import my.ums.nunulo.data.remote.PlantUpsert
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// ---------------- Admin home ----------------

enum class AdminTab(val label: String) { LIBRARY("Library"), ANALYTICS("Analytics"), SOURCES("Sources"), USERS("User roles"), EXPORT("Export") }

class AdminViewModel(
    private val admin: AdminRepository,
    private val library: LibraryRepository,
    /** The signed-in admin, to warn before they change their own role. */
    val myUserId: String? = null,
) : ViewModel() {
    var tab by mutableStateOf(AdminTab.LIBRARY)
    var plants by mutableStateOf<List<PlantEntity>>(emptyList())
        private set
    var users by mutableStateOf<List<ProfileDto>>(emptyList())
        private set
    var citations by mutableStateOf<List<CitationDto>>(emptyList())
        private set
    var analytics by mutableStateOf<my.ums.nunulo.data.remote.AnalyticsDto?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var credits by mutableStateOf("Checking Plant.id credits…")
        private set

    fun load() {
        viewModelScope.launch {
            credits = admin.plantIdUsage().fold(
                onSuccess = { u ->
                    when {
                        !u.configured -> "No Plant.id key set; identification runs in demo mode."
                        u.remaining == null -> "Plant.id key is set, but it did not report a balance."
                        else -> "${u.remaining} credits left" + (u.limit?.let { " of $it" } ?: "") +
                            (u.used?.let { " · $it used" } ?: "") + (if (u.canUse == false) " · key is blocked" else "")
                    }
                },
                onFailure = { e ->
                    val msg = e.message.orEmpty()
                    when {
                        "Admins only" in msg -> "Only admins can see Plant.id credits."
                        "Plant.id error" in msg -> "Plant.id did not answer the balance check. Try again later."
                        else -> "Could not check Plant.id credits. Check your connection."
                    }
                },
            )
        }
        viewModelScope.launch {
            library.refresh()
            plants = library.plantsById().values.sortedBy { it.localName }
            admin.users().onSuccess { users = it }.onFailure { message = "Could not load users." }
            admin.citations().onSuccess { citations = it }
            admin.analytics().onSuccess { analytics = it }
        }
    }

    fun saveCitation(c: CitationDto, author: String, year: String, title: String, journal: String, onDone: () -> Unit) {
        val y = year.trim().toIntOrNull()
        if (author.isBlank() || title.isBlank() || y == null || y !in 1800..java.time.LocalDate.now().year) {
            message = "Enter the author, title and a valid year."
            return
        }
        viewModelScope.launch {
            admin.updateCitation(c.id, NewCitation(author.trim(), y, title.trim(), journal.trim().takeIf { it.isNotEmpty() }))
                .onSuccess { message = "Source updated."; onDone(); reloadCitations() }
                .onFailure { message = "Could not update the source." }
        }
    }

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

    /** Writes confirmed sightings to a CSV or JSON file and opens the share sheet. */
    fun export(context: Context, asJson: Boolean) {
        viewModelScope.launch {
            message = "Preparing export…"
            admin.exportConfirmed().onSuccess { rows ->
                val file = withContext(Dispatchers.IO) {
                    val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
                    val name = "nunulo_confirmed_sightings_${java.time.LocalDate.now()}.${if (asJson) "json" else "csv"}"
                    java.io.File(dir, name).apply { writeText(if (asJson) Json.encodeToString(rows) else toCsv(rows)) }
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

    fun setRole(user: ProfileDto, role: String) {
        viewModelScope.launch {
            admin.setRole(user.id, role)
                .onSuccess { message = "${user.displayName} is now $role." }
                .onFailure { e -> message = dbMessage(e, "Could not change the role.") }
            load()
        }
    }
}

private fun toCsv(rows: List<ExportRow>): String {
    fun cell(v: Any?) = v?.toString()?.let { "\"" + it.replace("\"", "\"\"") + "\"" } ?: ""
    val header = "sighting_id,scientific_name,local_name,latitude,longitude,is_blurred,location_name,api_confidence,confirmed_at"
    return (listOf(header) + rows.map {
        listOf(it.sightingId, it.scientificName, it.localName, it.latitude, it.longitude, it.isBlurred,
            it.locationName, it.apiConfidence, it.confirmedAt).joinToString(",") { v -> cell(v) }
    }).joinToString("\n")
}

@Composable
fun AdminScreen(vm: AdminViewModel, onBack: () -> Unit, onEditPlant: (Long) -> Unit, onNewPlant: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var editing by remember { mutableStateOf<CitationDto?>(null) }
    var deleting by remember { mutableStateOf<CitationDto?>(null) }
    var roleChange by remember { mutableStateOf<Pair<ProfileDto, String>?>(null) }
    LaunchedEffect(Unit) { vm.load() }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Admin", onBack = onBack) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                AdminTab.entries.forEach { t -> FilterChip(vm.tab == t, { vm.tab = t }, label = { Text(t.label) }) }
            }
        }
        item {
            SectionCard {
                Text("Plant.id credits", fontWeight = FontWeight.SemiBold)
                Text(vm.credits, color = NunuColors.TextSecondary, fontSize = 13.sp)
            }
        }
        vm.message?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        when (vm.tab) {
            AdminTab.LIBRARY -> {
                item { PrimaryButton("Add a plant", onClick = onNewPlant) }
                items(vm.plants, key = { it.id }) { p ->
                    PlantRow(p.localName, p.scientificName, if (p.isSample) "Sample entry · tap to edit" else "Tap to edit") { onEditPlant(p.id) }
                }
            }
            AdminTab.ANALYTICS -> analyticsTab(vm.analytics)
            AdminTab.SOURCES -> sourcesTab(vm, onEdit = { editing = it }, onDelete = { deleting = it })
            AdminTab.EXPORT -> item {
                SectionCard {
                    Text("Confirmed sightings for researchers", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Only expert-confirmed sightings are exported. Locations the contributor blurred stay rounded " +
                            "to about 11 km. No names or emails are included.",
                        color = NunuColors.TextSecondary, fontSize = 13.sp,
                    )
                    PrimaryButton("Export CSV (spreadsheet)", onClick = { vm.export(context, asJson = false) })
                    SecondaryButton("Export JSON", onClick = { vm.export(context, asJson = true) })
                }
            }
            AdminTab.USERS -> items(vm.users, key = { it.id }) { u ->
                SectionCard {
                    Text(u.displayName, fontWeight = FontWeight.SemiBold)
                    Text("${u.reputationPoints} points", color = NunuColors.TextSecondary, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("citizen", "expert", "admin").forEach { r ->
                            FilterChip(u.role == r, { if (u.role != r) roleChange = u to r }, label = { Text(r.replaceFirstChar { it.uppercase() }) })
                        }
                    }
                }
            }
        }
    }
    editing?.let { c ->
        CitationEditDialog(c, onSave = { a, y, t, j -> vm.saveCitation(c, a, y, t, j) { editing = null } }, onDismiss = { editing = null })
    }
    roleChange?.let { (u, r) ->
        ConfirmDialog(
            title = "Make ${u.displayName} ${r.replaceFirstChar { it.uppercase() }}?",
            text = if (u.role == "admin" && r != "admin") "They will lose access to the admin screens." +
                (if (u.id == vm.myUserId) " This is your own account." else "")
            else "They will get the ${r} screens the next time they open the app.",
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
