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

enum class AdminTab(val label: String) { LIBRARY("Library"), USERS("User roles"), EXPORT("Export") }

class AdminViewModel(
    private val admin: AdminRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    var tab by mutableStateOf(AdminTab.LIBRARY)
    var plants by mutableStateOf<List<PlantEntity>>(emptyList())
        private set
    var users by mutableStateOf<List<ProfileDto>>(emptyList())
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
        }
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
                .onFailure { message = "Could not change the role." }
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
    LaunchedEffect(Unit) { vm.load() }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Admin", onBack = onBack) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            FilterChip(u.role == r, { if (u.role != r) vm.setRole(u, r) }, label = { Text(r.replaceFirstChar { it.uppercase() }) })
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Add / edit plant ----------------

class PlantEditViewModel(
    private val plantId: Long?,
    private val admin: AdminRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    var localName by mutableStateOf("")
    var scientificName by mutableStateOf("")
    var commonName by mutableStateOf("")
    var family by mutableStateOf("")
    var category by mutableStateOf("Herb")
    var partUsed by mutableStateOf("")
    var preparation by mutableStateOf("")
    var illness by mutableStateOf("")
    var warnings by mutableStateOf("")
    var sensitive by mutableStateOf(false)
    var sample by mutableStateOf(false)
    var lookAlikeName by mutableStateOf("")
    var lookAlikeToxic by mutableStateOf(false)
    var lookAlikeFeature by mutableStateOf("")
    var allCitations by mutableStateOf<List<CitationDto>>(emptyList())
        private set
    var linkedCitations by mutableStateOf<Set<Long>>(emptySet())
    var newAuthor by mutableStateOf("")
    var newYear by mutableStateOf("")
    var newTitle by mutableStateOf("")
    var newJournal by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch { admin.citations().onSuccess { allCitations = it } }
        if (plantId != null) viewModelScope.launch {
            admin.linkedCitationIds(plantId).onSuccess { linkedCitations = it }
        }
        if (plantId != null) viewModelScope.launch {
            library.plant(plantId).first()?.let { p ->
                localName = p.localName; scientificName = p.scientificName; commonName = p.commonName.orEmpty()
                family = p.family.orEmpty(); category = p.category; partUsed = p.partUsed.orEmpty()
                preparation = p.preparation.orEmpty(); illness = p.illnessTreated.orEmpty(); warnings = p.warnings.orEmpty()
                sensitive = p.isSensitive; sample = p.isSample
            }
        }
    }

    fun toggleCitation(id: Long) {
        linkedCitations = if (id in linkedCitations) linkedCitations - id else linkedCitations + id
    }

    fun addCitation() {
        val year = newYear.trim().toIntOrNull()
        error = when {
            newAuthor.isBlank() || newTitle.isBlank() -> "Enter at least the author and title of the source."
            year == null || year !in 1800..2100 -> "Enter the year the source was published."
            else -> null
        }
        if (error != null || year == null) return
        viewModelScope.launch {
            admin.addCitation(NewCitation(newAuthor.trim(), year, newTitle.trim(), newJournal.trim().takeIf { it.isNotEmpty() }))
                .onSuccess { c ->
                    allCitations = allCitations + c
                    linkedCitations = linkedCitations + c.id
                    newAuthor = ""; newYear = ""; newTitle = ""; newJournal = ""
                }
                .onFailure { error = "Could not add the source." }
        }
    }

    fun save(onDone: () -> Unit) {
        error = when {
            localName.isBlank() -> "Enter the Kadazan-Dusun (local) name."
            scientificName.isBlank() -> "Enter the scientific name."
            warnings.isBlank() -> "Copy the warnings from the cited source (or write \"None recorded in source\")."
            // Every real entry must be traceable to a published source.
            !sample && linkedCitations.isEmpty() -> "Link at least one published source, or tick \"Sample entry\"."
            else -> null
        }
        if (error != null) return
        saving = true
        viewModelScope.launch {
            fun String.orNull() = trim().takeIf { it.isNotEmpty() }
            admin.savePlant(
                plantId,
                PlantUpsert(
                    scientificName.trim(), localName.trim(), commonName.orNull(), family.orNull(), category,
                    partUsed.orNull(), preparation.orNull(), illness.orNull(), warnings.orNull(), sensitive, sample,
                ),
            ).onSuccess {
                library.refresh()
                val id = plantId ?: library.findMatch(scientificName)?.id
                if (id != null) {
                    admin.setPlantCitations(id, linkedCitations)
                    if (lookAlikeName.isNotBlank()) {
                        admin.addLookAlike(NewLookAlike(id, lookAlikeName.trim(), lookAlikeToxic, lookAlikeFeature.orNull()))
                    }
                    library.refresh()
                }
                onDone()
            }.onFailure { error = "Could not save. Is the scientific name already in the library?" }
            saving = false
        }
    }
}

@Composable
fun PlantEditScreen(vm: PlantEditViewModel, isNew: Boolean, onBack: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader(if (isNew) "Add plant" else "Edit plant", onBack = onBack)
        Text("Copy every field from a published source and link the citation.", color = NunuColors.TextSecondary, fontSize = 13.sp)
        Field("Kadazan-Dusun name", vm.localName) { vm.localName = it }
        Field("Scientific name", vm.scientificName) { vm.scientificName = it }
        Field("Malay / English name", vm.commonName) { vm.commonName = it }
        Field("Family", vm.family) { vm.family = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Herb", "Shrub", "Tree", "Climber", "Fern").forEach { c ->
                FilterChip(vm.category == c, { vm.category = c }, label = { Text(c, fontSize = 12.sp) })
            }
        }
        Field("Part used", vm.partUsed) { vm.partUsed = it }
        Field("Preparation", vm.preparation, multi = true) { vm.preparation = it }
        Field("Used for", vm.illness, multi = true) { vm.illness = it }
        Field("Warnings", vm.warnings, multi = true) { vm.warnings = it }
        CheckRow("Sensitive species (hide it from the public map)", vm.sensitive) { vm.sensitive = it }
        CheckRow("Sample entry (not yet from a source)", vm.sample) { vm.sample = it }

        SectionCard {
            Text("Sources (required)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (vm.allCitations.isEmpty()) Text("Loading sources…", color = NunuColors.TextSecondary, fontSize = 13.sp)
            vm.allCitations.forEach { c ->
                CheckRow("${c.author} (${c.year}). ${c.title}", c.id in vm.linkedCitations) { vm.toggleCitation(c.id) }
            }
            Text("Add a new source", fontWeight = FontWeight.Medium, fontSize = 13.sp)
            Field("Author(s)", vm.newAuthor) { vm.newAuthor = it }
            Field("Year", vm.newYear) { vm.newYear = it }
            Field("Title", vm.newTitle) { vm.newTitle = it }
            Field("Journal, book or DOI", vm.newJournal) { vm.newJournal = it }
            SecondaryButton("Add and link this source", onClick = vm::addCitation)
        }

        SectionCard {
            Text("Add a look-alike (optional)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Field("Look-alike name", vm.lookAlikeName) { vm.lookAlikeName = it }
            Field("How to tell them apart", vm.lookAlikeFeature) { vm.lookAlikeFeature = it }
            CheckRow("This look-alike is toxic", vm.lookAlikeToxic) { vm.lookAlikeToxic = it }
        }
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        PrimaryButton(if (vm.saving) "Saving…" else "Save to library", onClick = { vm.save(onBack) }, enabled = !vm.saving)
        SecondaryButton("Cancel", onClick = onBack)
    }
}

@Composable
private fun Field(label: String, value: String, multi: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = !multi, minLines = if (multi) 2 else 1,
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 10.dp),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(text, fontSize = 14.sp)
    }
}
