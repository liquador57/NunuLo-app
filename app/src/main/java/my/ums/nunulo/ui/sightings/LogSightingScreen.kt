package my.ums.nunulo.ui.sightings

import my.ums.nunulo.ui.theme.pressScale
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.Motion
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.Yard
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.ConfirmDialog
import my.ums.nunulo.ui.components.HelpButton
import my.ums.nunulo.ui.components.PhotoThumb
import my.ums.nunulo.ui.components.PhotoViewer
import my.ums.nunulo.ui.components.Pill
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.components.StepIndicator
import my.ums.nunulo.ui.components.copyToDrafts
import my.ums.nunulo.ui.components.rememberCamera
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType
import java.io.File

// Screen: "Log a sighting", in four short steps with a step indicator, so the user always knows where they are
// (Nielsen heuristic 1) and each screen asks for one thing (heuristic 8):
//   1 Photos    - the plant photo (already taken) and a second, wider photo of the surroundings
//   2 Where     - the captured location, where the plant is growing, and the blur switch
//   3 Knowledge - an optional local name, knowledge holder and heard use
//   4 Send      - everything to check, with a shortcut back to each answer
// The sighting is saved on the phone first and uploaded when online. State lives in LogSightingViewModel.

/** The four-step form. [onBack] leaves the flow; [onDone] runs after the sighting is safely saved on the phone. */
@Composable
fun LogSightingScreen(vm: LogSightingViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    var confirmLeave by remember { mutableStateOf(false) }
    // Which photo the full-screen viewer is showing (0 = plant, 1 = surroundings), or null when it is closed.
    var viewing by remember { mutableStateOf<Int?>(null) }

    // Back goes one step. On the first step it leaves, asking first if anything would be lost.
    val goBack = {
        if (!vm.back()) {
            if (vm.hasEntries) confirmLeave = true else onBack()
        }
    }
    BackHandler(onBack = goBack)

    if (confirmLeave) {
        ConfirmDialog(
            title = "Leave without sending?",
            lossText = "The surroundings photo and your answers for this sighting will be lost.",
            confirmLabel = "Leave",
            dismissLabel = "Keep going",
            onConfirm = { confirmLeave = false; onBack() },
            onDismiss = { confirmLeave = false },
        )
    }
    viewing?.let { index ->
        PhotoViewer(
            photos = listOfNotNull("Plant photo" to vm.draft.photo, vm.form.contextPhoto?.let { "Surroundings photo" to it }),
            startIndex = index,
            onClose = { viewing = null },
        )
    }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
        ScreenHeader("Log a sighting", onBack = goBack) {
            HelpButton(
                "Logging a sighting",
                listOf(
                    "Take two photos: the plant up close, then a wider one showing where it is growing.",
                    "Only plants growing wild are shown on the map. An expert decides this from your photos.",
                    "A photo from the gallery can be named by an expert, but it cannot go on the map.",
                    "Your sighting is saved on the phone first and sent when you are online.",
                ),
            )
        }
        StepIndicator(current = vm.step.ordinal, labels = LogStep.entries.map { it.label })

        // The step's content scrolls; the button below it stays in reach.
        Column(
            verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        ) {
            when (vm.step) {
                LogStep.PHOTOS -> PhotosStep(vm, onView = { viewing = it })
                LogStep.WHERE -> WhereStep(vm)
                LogStep.KNOWLEDGE -> KnowledgeStep(vm)
                LogStep.SEND -> SendStep(vm, onView = { viewing = it })
            }
        }

        // One main action per step. When it is disabled, the reason is written above it.
        (vm.error ?: vm.blocked)?.let { Text(it, color = NunuColors.Warning, style = NunuType.small) }
        if (vm.step == LogStep.SEND) {
            PrimaryButton(
                if (vm.saving) "Saving…" else "Send sighting",
                onClick = { vm.send(onDone) }, enabled = !vm.saving && vm.blocked == null,
            )
        } else {
            PrimaryButton("Continue", onClick = vm::next, enabled = vm.blocked == null)
        }
    }
}

/** Step 1: the plant photo that was already taken, and the second photo of the surroundings. */
@Composable
private fun PhotosStep(vm: LogSightingViewModel, onView: (Int) -> Unit) {
    val context = LocalContext.current
    var cameraError by remember { mutableStateOf<String?>(null) }
    val camera = rememberCamera(onPhoto = vm::setContextPhoto, onError = { cameraError = it })
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) copyToDrafts(context, uri)?.let(vm::setContextPhoto)
    }
    // The surroundings photo comes from the same place as the plant photo: camera with camera, gallery with gallery.
    val fromCamera = vm.draft.photoSource == PhotoSource.CAMERA
    val addPhoto = {
        cameraError = null
        if (fromCamera) camera()
        else gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
        LabelledPhoto("Plant photo", vm.draft.photo, onOpen = { onView(0) }, modifier = Modifier.weight(1f))
        LabelledPhoto("Surroundings", vm.form.contextPhoto, onOpen = { onView(1) }, modifier = Modifier.weight(1f))
    }
    SectionCard {
        Text("Now take a wider photo", style = NunuType.bodyStrong)
        Text(
            "Show where the plant is growing: the ground, nearby plants, anything around it. " +
                "An expert uses this to tell a wild plant from a planted one.",
            style = NunuType.small, color = NunuColors.TextSecondary,
        )
    }
    cameraError?.let { Text(it, color = NunuColors.Danger, style = NunuType.small) }
    SecondaryButton(
        when {
            vm.form.contextPhoto != null -> "Replace surroundings photo"
            fromCamera -> "Take surroundings photo"
            else -> "Choose surroundings photo"
        },
        onClick = addPhoto,
    )
}

/** Step 2: the location captured with the photo, where the plant is growing, and the blur switch. */
@Composable
private fun WhereStep(vm: LogSightingViewModel) {
    val fix = vm.draft.fix
    val located = vm.draft.photoSource == PhotoSource.CAMERA && fix != null
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            Icon(
                if (located) Icons.Filled.LocationOn else Icons.Filled.LocationOff, null,
                tint = if (located) NunuColors.Success else NunuColors.Warning,
            )
            Column {
                if (located && fix != null) {
                    Text("Location captured with the photo", style = NunuType.bodyStrong)
                    Text(
                        fix.accuracyM?.let { "Accurate to ${it.toInt()} m" } ?: "Accuracy not reported",
                        style = NunuType.small, color = NunuColors.TextSecondary,
                    )
                } else {
                    Text("No location", style = NunuType.bodyStrong)
                    Text(
                        if (vm.draft.photoSource == PhotoSource.GALLERY)
                            "A gallery photo has no trusted location, so this sighting cannot go on the map."
                        else "Location was off when the photo was taken, so this sighting cannot go on the map.",
                        style = NunuType.small, color = NunuColors.TextSecondary,
                    )
                }
            }
        }
    }

    Text("Where is it growing?", style = NunuType.bodyStrong)
    // Two rows of two big choices, so each is an easy target one-handed.
    Habitat.entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            pair.forEach { h ->
                HabitatChoice(h, selected = vm.form.habitat == h.value, onClick = { vm.setHabitat(h.value) }, modifier = Modifier.weight(1f))
            }
        }
    }
    if (vm.form.habitat == Habitat.GARDEN_POT.value) {
        Callout(
            Icons.Filled.Info, null,
            "Planted herbs are not shown on the map. You can still send it so an expert can confirm the species.",
            NunuColors.InfoSoft, NunuColors.Info,
        )
    }

    SectionCard {
        // The whole row is the touch target (toggleable), so the switch itself has no click handler.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH)
                .toggleable(value = vm.form.blur, role = Role.Switch, onValueChange = vm::setBlur),
        ) {
            Text("Blur my exact location on the map", modifier = Modifier.weight(1f), style = NunuType.body)
            Switch(checked = vm.form.blur, onCheckedChange = null)
        }
    }
    OutlinedTextField(
        vm.form.district, vm::setDistrict,
        label = { Text("Village or district (optional)") },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
}

/** Step 3: optional community knowledge. A person is only named with their consent. */
@Composable
private fun KnowledgeStep(vm: LogSightingViewModel) {
    Text("Skip this step if you have nothing to add.", style = NunuType.small, color = NunuColors.TextSecondary)
    // Suggesting a local name only makes sense for a plant that is already in the library.
    if (vm.draft.plant != null) {
        OutlinedTextField(
            vm.form.localName, vm::setLocalName,
            label = { Text("Local name you know for it") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
    }
    // The traditional-use fields stay hidden until the user says they want to share one, so a sighting with
    // nothing to add is not slowed down, and nobody is asked about a knowledge holder they do not have.
    if (!vm.form.shareUse) {
        SecondaryButton(
            "I want to share a traditional use of this plant",
            onClick = { vm.setShareUse(true) },
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    SectionCard {
        Text("Traditional use of this plant", style = NunuType.bodyStrong)
        OutlinedTextField(
            vm.form.claim, vm::setClaim,
            label = { Text("How is this plant used?") },
            placeholder = { Text("e.g. leaves boiled and the water drunk for fever") },
            minLines = 2, modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            Pill("Unverified claim", NunuColors.WarningSoft, NunuColors.Warning)
            Text("Never shown as advice. An expert only labels it.", style = NunuType.small, color = NunuColors.TextSecondary)
        }
        Text("Where did you learn this?", style = NunuType.bodyStrong)
        UseSource.entries.forEach { source ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NunuSpace.m),
                modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH)
                    .selectable(selected = vm.form.useSource == source, role = Role.RadioButton, onClick = { vm.setUseSource(source) }),
            ) {
                RadioButton(selected = vm.form.useSource == source, onClick = null)
                Text(source.label, style = NunuType.body)
            }
        }
    }
    // Only a use that came from someone else needs the person who shared it, and their consent to be named.
    if (vm.form.useSource == UseSource.OTHER) {
        SectionCard {
            Text("Knowledge holder who shared it", style = NunuType.bodyStrong)
            OutlinedTextField(
                vm.form.sourcePerson, vm::setSourcePerson,
                placeholder = { Text("Name of the person") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NunuSpace.m),
                modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH)
                    .toggleable(value = vm.form.consent, role = Role.Checkbox, onValueChange = vm::setConsent),
            ) {
                Checkbox(vm.form.consent, onCheckedChange = null)
                Text("They agreed to be named and credited", style = NunuType.body)
            }
        }
    }
    SecondaryButton("Don't share a use", onClick = { vm.setShareUse(false) }, modifier = Modifier.fillMaxWidth())
}

/** Step 4: everything about to be sent, each answer with a shortcut back to the step where it was given. */
@Composable
private fun SendStep(vm: LogSightingViewModel, onView: (Int) -> Unit) {
    val draft = vm.draft
    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
        LabelledPhoto("Plant photo", draft.photo, onOpen = { onView(0) }, modifier = Modifier.weight(1f))
        LabelledPhoto("Surroundings", vm.form.contextPhoto, onOpen = { onView(1) }, modifier = Modifier.weight(1f))
    }
    SectionCard {
        SummaryRow(
            "AI suggestion",
            when {
                draft.apiSpecies == null -> "None. An expert will name it."
                else -> (draft.plant?.localName ?: draft.apiSpecies) + (draft.apiConfidence?.let { " · ${it.toInt()}%" } ?: "")
            },
        )
        SummaryRow(
            "Growing in", Habitat.entries.firstOrNull { it.value == vm.form.habitat }?.label ?: "Not chosen",
            onEdit = { vm.goTo(LogStep.WHERE) },
        )
        SummaryRow(
            "Location",
            if (draft.photoSource == PhotoSource.CAMERA && draft.fix != null)
                "Captured" + (draft.fix.accuracyM?.let { " · ${it.toInt()} m" } ?: "") + if (vm.form.blur) " · blurred on the map" else ""
            else "None",
        )
        SummaryRow("Place", vm.form.district.ifBlank { "Not given" }, onEdit = { vm.goTo(LogStep.WHERE) })
        if (draft.plant != null) {
            SummaryRow("Local name", vm.form.localName.ifBlank { "Not given" }, onEdit = { vm.goTo(LogStep.KNOWLEDGE) })
        }
        if (claimToSend(vm.form).isNotEmpty()) {
            SummaryRow("Traditional use", claimToSend(vm.form), onEdit = { vm.goTo(LogStep.KNOWLEDGE) })
            SummaryRow(
                "Learned from",
                sourcePersonToSend(vm.form).ifEmpty { UseSource.SELF.label },
                onEdit = { vm.goTo(LogStep.KNOWLEDGE) },
            )
        }
    }
    if (vm.canBeMapped) {
        Callout(
            Icons.Filled.Place, null,
            "This sighting can go on the map if an expert confirms it is growing wild.",
            NunuColors.SuccessSoft, NunuColors.Success,
        )
    } else {
        Callout(
            Icons.Filled.Info, null,
            "This sighting will not go on the map, but an expert can still confirm the species.",
            NunuColors.InfoSoft, NunuColors.Info,
        )
    }
    Text(
        "Saved on your phone first and sent automatically when you are online.",
        style = NunuType.small, color = NunuColors.TextSecondary,
    )
}

/** A square photo with a word under it; an empty slot shows the leaf placeholder and "Not added yet". */
@Composable
private fun LabelledPhoto(label: String, photo: File?, onOpen: () -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NunuSpace.xs)) {
        PhotoThumb(photo, contentDescription = label, onOpen = onOpen, modifier = Modifier.fillMaxWidth())
        Text(
            if (photo == null) "$label: not added yet" else label,
            style = NunuType.small, color = NunuColors.TextSecondary, textAlign = TextAlign.Center,
        )
    }
}

/** One of the four big "Where is it growing?" choices: an icon and words, filled green when chosen. */
@Composable
private fun HabitatChoice(habitat: Habitat, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val icon: ImageVector = when (habitat) {
        Habitat.FOREST -> Icons.Filled.Forest
        Habitat.ROADSIDE_FIELD -> Icons.Filled.Grass
        Habitat.RIVERBANK -> Icons.Filled.Water
        Habitat.GARDEN_POT -> Icons.Filled.Yard
    }
    val press = remember { MutableInteractionSource() }
    // Leaf-shaped tiles; the chosen one turns leaf green with a thicker outline (not colour alone: the border too).
    val fill by animateColorAsState(if (selected) NunuColors.LeafSoft else NunuColors.Surface, tween(Motion.CHIP), label = "habitat")
    Card(
        shape = NunuShapes.leaf(24.dp, 6.dp),
        colors = CardDefaults.cardColors(containerColor = fill),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NunuColors.Primary else NunuColors.Border),
        modifier = modifier.pressScale(press).clickable(
            interactionSource = press, indication = LocalIndication.current,
            role = Role.RadioButton, onClickLabel = habitat.label, onClick = onClick,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NunuSpace.s),
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = NunuSpace.m, vertical = NunuSpace.s),
        ) {
            Icon(icon, contentDescription = null, tint = NunuColors.Primary)
            Text(
                habitat.label, color = NunuColors.Deep,
                style = if (selected) NunuType.bodyStrong else NunuType.body,
            )
        }
    }
}

/** A label and its value on the Send step; with [onEdit], a pencil jumps back to the step that asked for it. */
@Composable
private fun SummaryRow(label: String, value: String, onEdit: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = if (onEdit != null) MIN_TOUCH else 0.dp)
            .then(if (onEdit != null) Modifier.clickable(onClickLabel = "Change $label", onClick = onEdit) else Modifier),
    ) {
        Text(label, style = NunuType.small, color = NunuColors.TextSecondary, modifier = Modifier.weight(0.4f))
        Text(value, style = NunuType.body, modifier = Modifier.weight(0.6f))
        if (onEdit != null) Icon(Icons.Filled.Edit, contentDescription = null, tint = NunuColors.Info)
    }
}
