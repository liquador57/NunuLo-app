package my.ums.nunulo.ui.admin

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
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

enum class AdminTab(val label: String) { LIBRARY("Library"), USERS("User roles") }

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

    fun load() {
        viewModelScope.launch {
            library.refresh()
            plants = library.plantsById().values.sortedBy { it.localName }
            admin.users().onSuccess { users = it }.onFailure { message = "Could not load users." }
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

@Composable
fun AdminScreen(vm: AdminViewModel, onBack: () -> Unit, onEditPlant: (Long) -> Unit, onNewPlant: () -> Unit) {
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
        vm.message?.let { item { Text(it, color = NunuColors.TextSecondary, fontSize = 14.sp) } }
        when (vm.tab) {
            AdminTab.LIBRARY -> {
                item { PrimaryButton("Add a plant", onClick = onNewPlant) }
                items(vm.plants, key = { it.id }) { p ->
                    PlantRow(p.localName, p.scientificName, if (p.isSample) "Sample entry · tap to edit" else "Tap to edit") { onEditPlant(p.id) }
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
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        if (plantId != null) viewModelScope.launch {
            library.plant(plantId).first()?.let { p ->
                localName = p.localName; scientificName = p.scientificName; commonName = p.commonName.orEmpty()
                family = p.family.orEmpty(); category = p.category; partUsed = p.partUsed.orEmpty()
                preparation = p.preparation.orEmpty(); illness = p.illnessTreated.orEmpty(); warnings = p.warnings.orEmpty()
                sensitive = p.isSensitive; sample = p.isSample
            }
        }
    }

    fun save(onDone: () -> Unit) {
        error = when {
            localName.isBlank() -> "Enter the Kadazan-Dusun (local) name."
            scientificName.isBlank() -> "Enter the scientific name."
            warnings.isBlank() -> "Copy the warnings from the cited source (or write \"None recorded in source\")."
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
                if (id != null && lookAlikeName.isNotBlank()) {
                    admin.addLookAlike(NewLookAlike(id, lookAlikeName.trim(), lookAlikeToxic, lookAlikeFeature.orNull()))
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
        CheckRow("Sensitive species (blur its locations)", vm.sensitive) { vm.sensitive = it }
        CheckRow("Sample entry (not yet from a source)", vm.sample) { vm.sample = it }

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
