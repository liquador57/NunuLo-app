package my.ums.nunulo.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.LookAlikeDto
import my.ums.nunulo.data.remote.NewCitation
import my.ums.nunulo.data.remote.NewLookAlike
import my.ums.nunulo.data.remote.PlantUpsert
import my.ums.nunulo.data.repository.AILMENT_GROUPS
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.ExpertRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.parseList
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// The add / edit plant form used by admins and experts to curate the plant library.
// PlantEditViewModel holds the form fields and talks to Supabase (AdminRepository) and the local
// library cache (LibraryRepository); PlantEditScreen draws the form section by section.

/** Growth forms an admin can pick for a plant (stored as plain text in the plant's category). */
private val PLANT_CATEGORIES = listOf("Herb", "Shrub", "Tree", "Climber", "Fern")

/** A sanity upper bound for a new source's publication year. */
private const val LATEST_SOURCE_YEAR = 2100

/**
 * State and actions for the plant form.
 *
 * Each field is its own Compose state (`mutableStateOf`) so that typing in one text field only
 * recomposes that field. A single form data class was considered, but every keystroke would then
 * need `form = form.copy(...)`, which adds noise without removing any real complexity.
 *
 * @param plantId the plant being edited, or null when adding a new plant.
 */
class PlantEditViewModel(
    private val plantId: Long?,
    private val admin: AdminRepository,
    private val library: LibraryRepository,
    private val experts: ExpertRepository,
) : ViewModel() {
    // ---- Expert sign-off ----
    /** Who has signed this entry off (null = nobody yet), as shown to users. */
    var reviewedByLabel by mutableStateOf<String?>(null)
        private set
    var reviewIsDemo by mutableStateOf(false)
        private set
    var signingOff by mutableStateOf(false)
        private set

    /** Records the signed-in expert's name and today's date on this entry (the database checks they may). */
    fun signOff() {
        val id = plantId ?: return
        viewModelScope.launch {
            signingOff = true
            experts.signOffPlant(id, null)
                .onSuccess {
                    library.refresh()
                    library.plant(id).first()?.let { reviewedByLabel = it.reviewedByLabel; reviewIsDemo = it.reviewIsDemo }
                    error = null
                    info = "Signed off. Your name and today's date are now on this entry."
                }
                .onFailure { e -> error = dbMessage(e, "Could not sign off. Check your connection.") }
            signingOff = false
        }
    }

    // ---- Basic details ----
    var localName by mutableStateOf("")
    var scientificName by mutableStateOf("")
    var commonName by mutableStateOf("")
    var family by mutableStateOf("")
    var category by mutableStateOf("Herb")
    var synonyms by mutableStateOf("")

    // ---- Medicinal information ----
    var partUsed by mutableStateOf("")
    var preparation by mutableStateOf("")
    var illness by mutableStateOf("")
    /** Ailment filter groups (a subset of [AILMENT_GROUPS]) used by the library's "Used for" filter. */
    var ailmentTags by mutableStateOf<Set<String>>(emptySet())
    var warnings by mutableStateOf("")

    // ---- Photo and flags ----
    var imageUrl by mutableStateOf("")
    var imageCredit by mutableStateOf("")
    /** Sensitive species are hidden from the public map. */
    var sensitive by mutableStateOf(false)
    /** A sample entry is placeholder data that does not need a published source yet. */
    var sample by mutableStateOf(false)

    // ---- Look-alikes ----
    var lookAlikes by mutableStateOf<List<LookAlikeDto>>(emptyList())
        private set
    /** The look-alike being edited, or null when the fields add a new one. */
    var editingLookAlikeId by mutableStateOf<Long?>(null)
        private set
    var lookAlikeName by mutableStateOf("")
    var lookAlikeToxic by mutableStateOf(false)
    var lookAlikeFeature by mutableStateOf("")

    // ---- Sources (citations) ----
    var allCitations by mutableStateOf<List<CitationDto>>(emptyList())
        private set
    /** Linked sources: citation id → page (or null). */
    var linkedCitations by mutableStateOf<Map<Long, String?>>(emptyMap())
    var newAuthor by mutableStateOf("")
    var newYear by mutableStateOf("")
    var newTitle by mutableStateOf("")
    var newJournal by mutableStateOf("")

    // ---- Feedback ----
    var error by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        // Each load runs in its own coroutine so a slow or failing request does not hold up the others.
        viewModelScope.launch { admin.citations().onSuccess { allCitations = it } }
        if (plantId != null) {
            viewModelScope.launch { admin.linkedCitations(plantId).onSuccess { linkedCitations = it } }
            viewModelScope.launch { loadLookAlikes() }
            viewModelScope.launch { library.plant(plantId).first()?.let { fillFrom(it) } }
        }
    }

    /** Copies a saved plant into the form fields (empty text for missing optional values). */
    private fun fillFrom(p: PlantEntity) {
        reviewedByLabel = p.reviewedByLabel
        reviewIsDemo = p.reviewIsDemo
        localName = p.localName
        scientificName = p.scientificName
        commonName = p.commonName.orEmpty()
        family = p.family.orEmpty()
        category = p.category
        partUsed = p.partUsed.orEmpty()
        preparation = p.preparation.orEmpty()
        illness = p.illnessTreated.orEmpty()
        warnings = p.warnings.orEmpty()
        imageUrl = p.imageUrl.orEmpty()
        imageCredit = p.imageCredit.orEmpty()
        synonyms = p.synonyms.orEmpty()
        ailmentTags = parseList(p.ailmentTags).toSet()
        sensitive = p.isSensitive
        sample = p.isSample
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

    /** Validates the "Add a new source" fields, saves the source and links it to this plant. */
    fun addCitation() {
        val year = newYear.trim().toIntOrNull()
        error = when {
            newAuthor.isBlank() || newTitle.isBlank() -> "Enter at least the author and title of the source."
            year == null || year !in EARLIEST_SOURCE_YEAR..LATEST_SOURCE_YEAR -> "Enter the year the source was published."
            else -> null
        }
        if (error != null || year == null) return
        viewModelScope.launch {
            admin.addCitation(NewCitation(newAuthor.trim(), year, newTitle.trim(), newJournal.trimOrNull()))
                .onSuccess { c ->
                    allCitations = allCitations + c
                    linkedCitations = linkedCitations + (c.id to null)
                    newAuthor = ""
                    newYear = ""
                    newTitle = ""
                    newJournal = ""
                }
                .onFailure { error = "Could not add the source." }
        }
    }

    /** Puts an existing look-alike into the fields so it can be edited. */
    fun editLookAlike(item: LookAlikeDto) {
        editingLookAlikeId = item.id
        lookAlikeName = item.name
        lookAlikeToxic = item.isToxic
        lookAlikeFeature = item.feature.orEmpty()
    }

    private fun clearLookAlikeFields() {
        editingLookAlikeId = null
        lookAlikeName = ""
        lookAlikeToxic = false
        lookAlikeFeature = ""
    }

    /** Adds the look-alike in the fields to plant [id], or updates it when an existing one is being edited. */
    private suspend fun upsertLookAlike(id: Long): Result<Unit> {
        val item = NewLookAlike(id, lookAlikeName.trim(), lookAlikeToxic, lookAlikeFeature.trimOrNull())
        val editing = editingLookAlikeId
        return if (editing == null) admin.addLookAlike(item) else admin.updateLookAlike(editing, item)
    }

    /** Saves the look-alike fields straight away (only for a plant that already exists). */
    fun saveLookAlike() {
        val id = plantId ?: return
        if (lookAlikeName.isBlank()) {
            error = "Enter the look-alike's name."
            return
        }
        viewModelScope.launch {
            upsertLookAlike(id)
                .onSuccess {
                    clearLookAlikeFields()
                    error = null
                    info = "Look-alike saved."
                    loadLookAlikes()
                    library.refresh()
                }
                .onFailure { error = "Could not save the look-alike." }
        }
    }

    fun deleteLookAlike(item: LookAlikeDto) {
        viewModelScope.launch {
            admin.deleteLookAlike(item.id)
                .onSuccess {
                    if (editingLookAlikeId == item.id) clearLookAlikeFields()
                    info = "Look-alike deleted."
                    loadLookAlikes()
                    library.refresh()
                }
                .onFailure { error = "Could not delete the look-alike." }
        }
    }

    /** Deletes the plant (admins only; the database refuses it for anyone else or if it has sightings). */
    fun deletePlant(onDone: () -> Unit) {
        val id = plantId ?: return
        viewModelScope.launch {
            admin.deletePlant(id)
                .onSuccess { library.refresh(); onDone() }
                .onFailure { e -> error = dbMessage(e, "Could not delete the plant.") }
        }
    }

    /** The first validation problem with the form, or null when it can be saved. */
    private fun validationError(): String? = when {
        localName.isBlank() -> "Enter the Kadazan-Dusun (local) name."
        scientificName.isBlank() -> "Enter the scientific name."
        warnings.isBlank() -> "Copy the warnings from the cited source (or write \"None recorded in source\")."
        // Every real entry must be traceable to a published source.
        !sample && linkedCitations.isEmpty() -> "Link at least one published source, or tick \"Sample entry\"."
        imageUrl.isNotBlank() && !imageUrl.trim().startsWith("https://") -> "The photo URL must start with https://"
        imageUrl.isNotBlank() && imageCredit.isBlank() -> "Add the photo credit (author, licence and source)."
        else -> null
    }

    /** The form as the row sent to Supabase; blank optional fields become NULL. */
    private fun toUpsert(): PlantUpsert = PlantUpsert(
        scientificName.trim(), localName.trim(), commonName.trimOrNull(), family.trimOrNull(), category,
        partUsed.trimOrNull(), preparation.trimOrNull(), illness.trimOrNull(), warnings.trimOrNull(), sensitive, sample,
        imageUrl.trimOrNull(), imageCredit.trimOrNull(), synonyms.trimOrNull(),
        // Kept in AILMENT_GROUPS order so the stored text is the same however the chips were tapped.
        AILMENT_GROUPS.filter { it in ailmentTags }.joinToString(", ").ifEmpty { null },
    )

    /**
     * Validates and saves the plant, then its linked sources and any look-alike typed in the fields.
     *
     * A new plant has no id until it is inserted, so after saving we refresh the local library and
     * look the plant up by its scientific name to get the id for the source and look-alike rows.
     */
    fun save(onDone: () -> Unit) {
        error = validationError()
        if (error != null) return
        saving = true
        viewModelScope.launch {
            admin.savePlant(plantId, toUpsert())
                .onSuccess {
                    library.refresh()
                    val id = plantId ?: library.findMatch(scientificName)?.id
                    if (id != null) {
                        admin.setPlantCitations(id, linkedCitations.mapValues { it.value?.trimOrNull() })
                        if (lookAlikeName.isNotBlank()) upsertLookAlike(id)
                        library.refresh()
                    }
                    onDone()
                }
                .onFailure { error = "Could not save. Is the scientific name already in the library?" }
            saving = false
        }
    }
}

/**
 * The add / edit plant form.
 *
 * @param isNew true when adding a plant; hides "Save look-alike" (there is no plant id yet) and "Delete plant".
 * @param canDelete true for admins; experts can curate the library but only admins delete plants.
 */
@Composable
fun PlantEditScreen(
    vm: PlantEditViewModel,
    isNew: Boolean,
    canDelete: Boolean,
    /** True for a verified expert: only they can sign an entry off. */
    canSignOff: Boolean,
    onBack: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmSignOff by remember { mutableStateOf(false) }
    var confirmEditReviewed by remember { mutableStateOf(false) }
    var lookAlikeToDelete by remember { mutableStateOf<LookAlikeDto?>(null) }
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader(if (isNew) "Add plant" else "Edit plant", onBack = onBack)
        Text(
            "Copy every field from a published source and link the citation.",
            color = NunuColors.TextSecondary, fontSize = 13.sp,
        )
        BasicDetailsFields(vm)
        MedicinalInfoFields(vm)
        PhotoAndFlagFields(vm)
        SourcesCard(vm)
        LookAlikesCard(vm, isNew, onDeleteRequest = { lookAlikeToDelete = it })

        vm.info?.let { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) }
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        if (!isNew) {
            Text(
                vm.reviewedByLabel?.let { "Reviewed by $it" } ?: "Cited · awaiting expert review",
                color = NunuColors.TextSecondary, fontSize = 13.sp,
            )
        }
        PrimaryButton(
            if (vm.saving) "Saving…" else "Save to library",
            // Saving an edit clears an existing sign-off, so ask first.
            onClick = { if (vm.reviewedByLabel != null) confirmEditReviewed = true else vm.save(onBack) },
            enabled = !vm.saving,
        )
        if (!isNew && canSignOff) {
            Text(
                "Signing off records your name and today's date on this entry. Any later edit clears it.",
                color = NunuColors.TextSecondary, fontSize = 13.sp,
            )
            SecondaryButton(
                if (vm.signingOff) "Signing off…" else "Sign off this entry",
                onClick = { confirmSignOff = true }, enabled = !vm.signingOff,
            )
        }
        SecondaryButton("Cancel", onClick = onBack)
        // Deleting a whole plant is admin-only (the database refuses it for experts too).
        if (!isNew && canDelete) {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete plant", color = NunuColors.Danger)
            }
        }
    }

    if (confirmSignOff) {
        ConfirmDialog(
            title = "Sign off ${vm.localName}?",
            text = "I have checked the names, uses, warnings and sources of this entry.",
            confirm = "Sign off",
            onConfirm = { confirmSignOff = false; vm.signOff() },
            onDismiss = { confirmSignOff = false },
        )
    }
    if (confirmEditReviewed) {
        ConfirmDialog(
            title = "Save changes to a reviewed entry?",
            text = "This entry has an expert sign-off. Saving changes clears it, and the entry goes back to " +
                "\"awaiting expert review\".",
            confirm = "Save and clear sign-off",
            onConfirm = { confirmEditReviewed = false; vm.save(onBack) },
            onDismiss = { confirmEditReviewed = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${vm.localName}?",
            text = "This cannot be undone.",
            confirm = "Delete",
            onConfirm = { confirmDelete = false; vm.deletePlant(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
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

// The section composables below emit their fields straight into the screen's Column,
// so they keep its 10 dp spacing exactly as if the fields were written inline.

/** Names, family and growth form. */
@Composable
private fun BasicDetailsFields(vm: PlantEditViewModel) {
    Field("Kadazan-Dusun name", vm.localName) { vm.localName = it }
    Field("Scientific name", vm.scientificName) { vm.scientificName = it }
    Field("Other scientific names (comma-separated)", vm.synonyms) { vm.synonyms = it }
    Field("Malay / English name", vm.commonName) { vm.commonName = it }
    Field("Family", vm.family) { vm.family = it }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PLANT_CATEGORIES.forEach { c ->
            FilterChip(vm.category == c, { vm.category = c }, label = { Text(c, fontSize = 12.sp) })
        }
    }
}

/** How the plant is used: part, preparation, ailments (free text and filter groups) and warnings. */
@Composable
private fun MedicinalInfoFields(vm: PlantEditViewModel) {
    Field("Part used", vm.partUsed) { vm.partUsed = it }
    Field("Preparation", vm.preparation, multi = true) { vm.preparation = it }
    Field("Used for", vm.illness, multi = true) { vm.illness = it }
    Text("Used for (filter groups)", fontSize = 13.sp, color = NunuColors.TextSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AILMENT_GROUPS.forEach { g ->
            FilterChip(
                g in vm.ailmentTags,
                { vm.ailmentTags = if (g in vm.ailmentTags) vm.ailmentTags - g else vm.ailmentTags + g },
                label = { Text(g, fontSize = 12.sp) },
            )
        }
    }
    Field("Warnings", vm.warnings, multi = true) { vm.warnings = it }
}

/** Photo link and credit, plus the "sensitive" and "sample entry" flags. */
@Composable
private fun PhotoAndFlagFields(vm: PlantEditViewModel) {
    Field("Photo URL (https://…)", vm.imageUrl) { vm.imageUrl = it }
    Field("Photo credit (author, licence, source)", vm.imageCredit, multi = true) { vm.imageCredit = it }
    CheckRow("Sensitive species (hide it from the public map)", vm.sensitive) { vm.sensitive = it }
    CheckRow("Sample entry (not yet from a source)", vm.sample) { vm.sample = it }
}

/** Tick the published sources this plant is taken from (with page numbers), or add a new source. */
@Composable
private fun SourcesCard(vm: PlantEditViewModel) {
    SectionCard {
        Text("Sources (required)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        if (vm.allCitations.isEmpty()) Text("Loading sources…", color = NunuColors.TextSecondary, fontSize = 13.sp)
        vm.allCitations.forEach { c ->
            val linked = c.id in vm.linkedCitations
            CheckRow("${c.author} (${c.year}). ${c.title}", linked) { vm.toggleCitation(c.id) }
            if (linked) {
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
}

/**
 * Plants that are easily confused with this one. For a new plant the look-alike typed here is
 * saved together with the plant; for an existing plant it can be saved straight away.
 */
@Composable
private fun LookAlikesCard(vm: PlantEditViewModel, isNew: Boolean, onDeleteRequest: (LookAlikeDto) -> Unit) {
    SectionCard {
        Text("Look-alikes", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        vm.lookAlikes.forEach { la ->
            LookAlikeRow(la, onEdit = { vm.editLookAlike(la) }, onDelete = { onDeleteRequest(la) })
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
}

/** One saved look-alike with its distinguishing feature and Edit / Delete buttons. */
@Composable
private fun LookAlikeRow(la: LookAlikeDto, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            val toxicSuffix = if (la.isToxic) " (toxic)" else ""
            Text(la.name + toxicSuffix, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            la.feature?.let { Text(it, fontSize = 12.sp, color = NunuColors.TextSecondary) }
        }
        TextButton(onClick = onEdit) { Text("Edit") }
        TextButton(onClick = onDelete) { Text("Delete", color = NunuColors.Danger) }
    }
}
