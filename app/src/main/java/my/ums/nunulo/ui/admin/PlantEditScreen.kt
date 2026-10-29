package my.ums.nunulo.ui.admin

import my.ums.nunulo.data.repository.parseList
import my.ums.nunulo.data.repository.AILMENT_GROUPS
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.LookAlikeDto
import my.ums.nunulo.data.remote.NewCitation
import my.ums.nunulo.data.remote.NewLookAlike
import my.ums.nunulo.data.remote.PlantUpsert
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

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
    var imageUrl by mutableStateOf("")
    var imageCredit by mutableStateOf("")
    var synonyms by mutableStateOf("")
    var ailmentTags by mutableStateOf<Set<String>>(emptySet())
    var sensitive by mutableStateOf(false)
    var sample by mutableStateOf(false)

    var lookAlikes by mutableStateOf<List<LookAlikeDto>>(emptyList())
        private set
    /** The look-alike being edited, or null when the fields add a new one. */
    var editingLookAlikeId by mutableStateOf<Long?>(null)
        private set
    var lookAlikeName by mutableStateOf("")
    var lookAlikeToxic by mutableStateOf(false)
    var lookAlikeFeature by mutableStateOf("")

    var allCitations by mutableStateOf<List<CitationDto>>(emptyList())
        private set
    /** Linked sources: citation id → page (or null). */
    var linkedCitations by mutableStateOf<Map<Long, String?>>(emptyMap())
    var newAuthor by mutableStateOf("")
    var newYear by mutableStateOf("")
    var newTitle by mutableStateOf("")
    var newJournal by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch { admin.citations().onSuccess { allCitations = it } }
        if (plantId != null) {
            viewModelScope.launch { admin.linkedCitations(plantId).onSuccess { linkedCitations = it } }
            viewModelScope.launch { loadLookAlikes() }
            viewModelScope.launch {
                library.plant(plantId).first()?.let { p ->
                    localName = p.localName; scientificName = p.scientificName; commonName = p.commonName.orEmpty()
                    family = p.family.orEmpty(); category = p.category; partUsed = p.partUsed.orEmpty()
                    preparation = p.preparation.orEmpty(); illness = p.illnessTreated.orEmpty(); warnings = p.warnings.orEmpty()
                    imageUrl = p.imageUrl.orEmpty(); imageCredit = p.imageCredit.orEmpty(); synonyms = p.synonyms.orEmpty()
                    ailmentTags = parseList(p.ailmentTags).toSet()
                    sensitive = p.isSensitive; sample = p.isSample
                }
            }
        }
    }

    private suspend fun loadLookAlikes() {
        if (plantId != null) admin.lookAlikes(plantId).onSuccess { lookAlikes = it }
    }

    fun toggleCitation(id: Long) {
        linkedCitations = if (id in linkedCitations) linkedCitations - id else linkedCitations + (id to null)
    }

    fun setPage(id: Long, page: String) {
        linkedCitations = linkedCitations + (id to page)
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
                    linkedCitations = linkedCitations + (c.id to null)
                    newAuthor = ""; newYear = ""; newTitle = ""; newJournal = ""
                }
                .onFailure { error = "Could not add the source." }
        }
    }

    fun editLookAlike(item: LookAlikeDto) {
        editingLookAlikeId = item.id
        lookAlikeName = item.name; lookAlikeToxic = item.isToxic; lookAlikeFeature = item.feature.orEmpty()
    }

    private fun clearLookAlikeFields() {
        editingLookAlikeId = null; lookAlikeName = ""; lookAlikeToxic = false; lookAlikeFeature = ""
    }

    /** Saves the look-alike fields straight away (only for a plant that already exists). */
    fun saveLookAlike() {
        val id = plantId ?: return
        if (lookAlikeName.isBlank()) { error = "Enter the look-alike's name."; return }
        val item = NewLookAlike(id, lookAlikeName.trim(), lookAlikeToxic, lookAlikeFeature.trim().takeIf { it.isNotEmpty() })
        viewModelScope.launch {
            val editing = editingLookAlikeId
            (if (editing == null) admin.addLookAlike(item) else admin.updateLookAlike(editing, item))
                .onSuccess { clearLookAlikeFields(); error = null; info = "Look-alike saved."; loadLookAlikes(); library.refresh() }
                .onFailure { error = "Could not save the look-alike." }
        }
    }

    fun deleteLookAlike(item: LookAlikeDto) {
        viewModelScope.launch {
            admin.deleteLookAlike(item.id)
                .onSuccess { if (editingLookAlikeId == item.id) clearLookAlikeFields(); info = "Look-alike deleted."; loadLookAlikes(); library.refresh() }
                .onFailure { error = "Could not delete the look-alike." }
        }
    }

    fun deletePlant(onDone: () -> Unit) {
        val id = plantId ?: return
        viewModelScope.launch {
            admin.deletePlant(id)
                .onSuccess { library.refresh(); onDone() }
                .onFailure { e -> error = dbMessage(e, "Could not delete the plant.") }
        }
    }

    fun save(onDone: () -> Unit) {
        error = when {
            localName.isBlank() -> "Enter the Kadazan-Dusun (local) name."
            scientificName.isBlank() -> "Enter the scientific name."
            warnings.isBlank() -> "Copy the warnings from the cited source (or write \"None recorded in source\")."
            // Every real entry must be traceable to a published source.
            !sample && linkedCitations.isEmpty() -> "Link at least one published source, or tick \"Sample entry\"."
            imageUrl.isNotBlank() && !imageUrl.trim().startsWith("https://") -> "The photo URL must start with https://"
            imageUrl.isNotBlank() && imageCredit.isBlank() -> "Add the photo credit (author, licence and source)."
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
                    imageUrl.orNull(), imageCredit.orNull(), synonyms.orNull(),
                    AILMENT_GROUPS.filter { it in ailmentTags }.joinToString(", ").ifEmpty { null },
                ),
            ).onSuccess {
                library.refresh()
                val id = plantId ?: library.findMatch(scientificName)?.id
                if (id != null) {
                    admin.setPlantCitations(id, linkedCitations.mapValues { it.value?.orNull() })
                    if (lookAlikeName.isNotBlank()) {
                        val item = NewLookAlike(id, lookAlikeName.trim(), lookAlikeToxic, lookAlikeFeature.orNull())
                        val editing = editingLookAlikeId
                        if (editing == null) admin.addLookAlike(item) else admin.updateLookAlike(editing, item)
                    }
                    library.refresh()
                }
                onDone()
            }.onFailure { error = "Could not save. Is the scientific name already in the library?" }
            saving = false
        }
    }
}

/** The first line of a database error (e.g. a refusal raised by an RPC), or [fallback]. */
internal fun dbMessage(e: Throwable, fallback: String): String {
    val known = listOf(
        "This plant has sightings", "A plant would be left without a source", "Only admins",
        "Only your own pending sightings", "The app needs at least one admin",
    )
    val msg = e.message.orEmpty()
    return msg.lineSequence().firstOrNull { line -> known.any { it in line } }?.trim() ?: fallback
}

@Composable
fun PlantEditScreen(vm: PlantEditViewModel, isNew: Boolean, canDelete: Boolean, onBack: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    var lookAlikeToDelete by remember { mutableStateOf<LookAlikeDto?>(null) }
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader(if (isNew) "Add plant" else "Edit plant", onBack = onBack)
        Text("Copy every field from a published source and link the citation.", color = NunuColors.TextSecondary, fontSize = 13.sp)
        Field("Kadazan-Dusun name", vm.localName) { vm.localName = it }
        Field("Scientific name", vm.scientificName) { vm.scientificName = it }
        Field("Other scientific names (comma-separated)", vm.synonyms) { vm.synonyms = it }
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
        Text("Used for (filter groups)", fontSize = 13.sp, color = NunuColors.TextSecondary)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AILMENT_GROUPS.forEach { g ->
                FilterChip(g in vm.ailmentTags, {
                    vm.ailmentTags = if (g in vm.ailmentTags) vm.ailmentTags - g else vm.ailmentTags + g
                }, label = { Text(g, fontSize = 12.sp) })
            }
        }
        Field("Warnings", vm.warnings, multi = true) { vm.warnings = it }
        Field("Photo URL (https://…)", vm.imageUrl) { vm.imageUrl = it }
        Field("Photo credit (author, licence, source)", vm.imageCredit, multi = true) { vm.imageCredit = it }
        CheckRow("Sensitive species (hide it from the public map)", vm.sensitive) { vm.sensitive = it }
        CheckRow("Sample entry (not yet from a source)", vm.sample) { vm.sample = it }

        SectionCard {
            Text("Sources (required)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (vm.allCitations.isEmpty()) Text("Loading sources…", color = NunuColors.TextSecondary, fontSize = 13.sp)
            vm.allCitations.forEach { c ->
                CheckRow("${c.author} (${c.year}). ${c.title}", c.id in vm.linkedCitations) { vm.toggleCitation(c.id) }
                if (c.id in vm.linkedCitations) {
                    Field("Page(s) in this source", vm.linkedCitations[c.id].orEmpty()) { vm.setPage(c.id, it) }
                }
            }
            Text("Add a new source", fontWeight = FontWeight.Medium, fontSize = 13.sp)
            Field("Author(s)", vm.newAuthor) { vm.newAuthor = it }
            Field("Year", vm.newYear) { vm.newYear = it }
            Field("Title", vm.newTitle) { vm.newTitle = it }
            Field("Journal, book or DOI", vm.newJournal) { vm.newJournal = it }
            SecondaryButton("Add and link this source", onClick = vm::addCitation)
        }

        SectionCard {
            Text("Look-alikes", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            vm.lookAlikes.forEach { la ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(la.name + if (la.isToxic) " (toxic)" else "", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        la.feature?.let { Text(it, fontSize = 12.sp, color = NunuColors.TextSecondary) }
                    }
                    TextButton(onClick = { vm.editLookAlike(la) }) { Text("Edit") }
                    TextButton(onClick = { lookAlikeToDelete = la }) { Text("Delete", color = NunuColors.Danger) }
                }
            }
            Text(
                if (vm.editingLookAlikeId == null) "Add a look-alike (optional)" else "Edit look-alike",
                fontWeight = FontWeight.Medium, fontSize = 13.sp,
            )
            Field("Look-alike name", vm.lookAlikeName) { vm.lookAlikeName = it }
            Field("How to tell them apart", vm.lookAlikeFeature) { vm.lookAlikeFeature = it }
            CheckRow("This look-alike is toxic", vm.lookAlikeToxic) { vm.lookAlikeToxic = it }
            if (!isNew) SecondaryButton("Save look-alike", onClick = vm::saveLookAlike)
        }
        vm.info?.let { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) }
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        PrimaryButton(if (vm.saving) "Saving…" else "Save to library", onClick = { vm.save(onBack) }, enabled = !vm.saving)
        SecondaryButton("Cancel", onClick = onBack)
        // Deleting a whole plant is admin-only (the database refuses it for experts too).
        if (!isNew && canDelete) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Delete plant", color = NunuColors.Danger)
        }
    }

    if (confirmDelete) ConfirmDialog(
        title = "Delete ${vm.localName}?",
        text = "This cannot be undone.",
        confirm = "Delete",
        onConfirm = { confirmDelete = false; vm.deletePlant(onBack) },
        onDismiss = { confirmDelete = false },
    )
    lookAlikeToDelete?.let { la ->
        ConfirmDialog(
            title = "Delete look-alike ${la.name}?",
            text = "It will no longer be shown on the plant profile.",
            confirm = "Delete",
            onConfirm = { lookAlikeToDelete = null; vm.deleteLookAlike(la) },
            onDismiss = { lookAlikeToDelete = null },
        )
    }
}

@Composable
internal fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = NunuColors.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun Field(label: String, value: String, multi: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = !multi, minLines = if (multi) 2 else 1,
        modifier = Modifier.fillMaxWidth())
}

@Composable
internal fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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
