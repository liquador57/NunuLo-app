package my.ums.nunulo.ui.sightings

import my.ums.nunulo.data.repository.FieldLimits
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.LocationProvider
import my.ums.nunulo.data.repository.SightingDraft
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.Pill
import my.ums.nunulo.ui.components.PlantRow
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

class LogSightingViewModel(
    val draft: SightingDraft,
    private val sightings: SightingRepository,
    private val location: LocationProvider,
) : ViewModel() {
    var geo by mutableStateOf(draft.location)
        private set
    var blurLocation by mutableStateOf(true)
    var localName by mutableStateOf(draft.plant?.localName.orEmpty())
    var district by mutableStateOf("")
    var sourcePerson by mutableStateOf("")
    var consent by mutableStateOf(false)
    var claim by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    fun refreshLocation() {
        viewModelScope.launch { geo = location.current() ?: geo }
    }

    fun submit(onDone: () -> Unit) {
        if (saving) return // a double tap must not queue the sighting twice
        val point = geo
        error = when {
            point == null -> "A GPS location is needed to log a sighting. Allow location and try again."
            sourcePerson.isNotBlank() && !consent -> "Tick the box to confirm the person agreed to share this."
            else -> null
        }
        if (error != null || point == null) return
        saving = true
        viewModelScope.launch {
            runCatching {
                sightings.queue(
                    draft, point, blurLocation,
                    // A local name variant only makes sense for a plant in the library.
                    localName = if (draft.plant != null && localName != draft.plant.localName) localName else null,
                    district = district, sourcePerson = sourcePerson, consentGiven = consent, claimText = claim,
                )
            }.onSuccess { onDone() }
                .onFailure { error = "Could not save the sighting on this phone." }
            saving = false
        }
    }
}

@Composable
fun LogSightingScreen(vm: LogSightingViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshLocation()
    }
    val plant = vm.draft.plant

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Log a sighting", onBack = onBack)
        PlantRow(
            title = plant?.localName ?: if (vm.draft.apiSpecies == null) "Not identified yet" else "Not in the library",
            scientificName = vm.draft.apiSpecies ?: "An expert will identify it",
            meta = vm.draft.apiConfidence?.let { "Plant.id ${it.toInt()}% match" },
            onClick = null,
        )

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.LocationOn, null, tint = NunuColors.Primary)
                Text(
                    vm.geo?.let { "%.4f°, %.4f°".format(it.latitude, it.longitude) } ?: "No GPS location yet",
                    fontWeight = FontWeight.Medium,
                )
            }
            if (vm.geo == null) {
                SecondaryButton("Allow location", onClick = {
                    askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                })
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .toggleable(value = vm.blurLocation, role = Role.Switch, onValueChange = { vm.blurLocation = it }),
            ) {
                Text("Blur my exact location on the public map", modifier = Modifier.weight(1f), fontSize = 14.sp)
                Switch(checked = vm.blurLocation, onCheckedChange = null)
            }
        }

        OutlinedTextField(vm.district, { vm.district = it.take(FieldLimits.DISTRICT) }, label = { Text("District or village (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        if (plant != null) {
            OutlinedTextField(vm.localName, { vm.localName = it.take(FieldLimits.LOCAL_NAME) }, label = { Text("Local name you know (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }

        SectionCard {
            Text("Who shared this knowledge?", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            OutlinedTextField(vm.sourcePerson, { vm.sourcePerson = it.take(FieldLimits.SOURCE_PERSON) }, placeholder = { Text("e.g. grandmother, Kg. Tikolod") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
                    .toggleable(value = vm.consent, role = Role.Checkbox, onValueChange = { vm.consent = it })
                    .padding(vertical = 10.dp),
            ) {
                Checkbox(vm.consent, onCheckedChange = null)
                Text("They agreed to share it with credit", fontSize = 14.sp)
            }
        }

        OutlinedTextField(vm.claim, { vm.claim = it.take(FieldLimits.CLAIM) }, label = { Text("Traditional use you have heard (optional)") },
            minLines = 2, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Unverified claim", NunuColors.WarningSoft, NunuColors.Warning)
            Text("Saved for expert review. Never shown as advice.", fontSize = 12.sp, color = NunuColors.TextSecondary)
        }

        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        Callout(Icons.Filled.Info, null, "Saved on your phone first and uploaded automatically when you are online.",
            NunuColors.InfoSoft, NunuColors.Info)
        PrimaryButton(if (vm.saving) "Saving…" else "Submit sighting (+10 pts)", onClick = { vm.submit(onDone) }, enabled = !vm.saving)
    }
}
