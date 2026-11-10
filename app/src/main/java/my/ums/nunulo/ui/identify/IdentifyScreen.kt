package my.ums.nunulo.ui.identify

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.Candidate
import my.ums.nunulo.data.repository.LocationFix
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.data.repository.SightingDraft
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.IconCircle
import my.ums.nunulo.ui.components.Pill
import my.ums.nunulo.ui.components.PhotoThumb
import my.ums.nunulo.ui.components.PhotoViewer
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.components.copyToCache
import my.ums.nunulo.ui.components.rememberCamera
import my.ums.nunulo.ui.theme.NunuColors
import java.io.File
import kotlin.math.roundToInt

// Identify screen: take or pick a photo, then show Plant.id's suggestions and whether the chosen species is in the
// cited Sabah library. State flow: IdentifyViewModel.state (StateFlow) → collectAsStateWithLifecycle() → `when`
// below picks which section to draw. Button taps call back into the ViewModel; the screen holds no identify logic.

/**
 * Entry point used by the nav host. Guests only see a sign-in prompt, because identification goes through the
 * server, which limits each account per day.
 */
@Composable
fun IdentifyScreen(
    vm: IdentifyViewModel,
    signedIn: Boolean,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onOpenPlant: (Long) -> Unit,
    onSearchLibrary: () -> Unit,
    onLogSighting: (SightingDraft) -> Unit,
) {
    val context = LocalContext.current
    // Recomposes whenever the ViewModel emits a new state; stops collecting while the app is in the background.
    val state by vm.state.collectAsStateWithLifecycle()
    // Camera errors are pure UI state, so they live here (via remember) rather than in the ViewModel.
    var cameraError by remember { mutableStateOf<String?>(null) }

    // Activity-result launchers must be registered during composition; they are called later from button taps.
    val remaining by vm.remaining.collectAsStateWithLifecycle()
    val openCamera = rememberCamera(onPhoto = { vm.onPhotoReady(it, PhotoSource.CAMERA) }, onError = { cameraError = it })
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) copyToCache(context, uri)?.let { vm.onPhotoReady(it, PhotoSource.GALLERY) }
    }
    // Location is optional for identifying: whatever the user answers, we continue to the camera.
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        openCamera()
    }
    fun startCamera() {
        cameraError = null
        askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    fun startGallery() {
        cameraError = null
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        // Back from a result returns to the camera prompt first; back from the prompt leaves the screen.
        ScreenHeader("Identify plant", onBack = {
            if (state is IdentifyState.Idle) onBack() else vm.reset()
        })
        if (!signedIn) {
            GuestContent(onSignIn, onSearchLibrary)
        } else {
            when (val s = state) {
                IdentifyState.Idle -> IdleContent(::startCamera, ::startGallery, cameraError, remaining)
                is IdentifyState.Working -> WorkingContent(s.message)
                is IdentifyState.Failed -> FailedContent(s.message, onTryAgain = vm::reset, onSearchLibrary)
                is IdentifyState.NotPlant -> NotPlantContent(s.photo, onTryAgain = vm::reset)
                is IdentifyState.Unsure -> UnsureContent(
                    photo = s.photo,
                    onTryAgain = vm::reset,
                    onSearchLibrary = onSearchLibrary,
                    onSendToExpert = { onLogSighting(s.toDraft()) },
                )
                is IdentifyState.Offline -> OfflineContent(
                    photo = s.photo,
                    onSaveWithoutId = { onLogSighting(s.toDraft()) },
                    onSearchLibrary = onSearchLibrary,
                    onTryAgain = { vm.onPhotoReady(s.photo, s.source) },
                )
                is IdentifyState.Result -> ResultContent(s.ui, vm, onOpenPlant, onSearchLibrary, onLogSighting)
            }
        }
    }
}

/** Shown to guests: identification needs an account because the server counts a daily limit per account. */
@Composable
private fun GuestContent(onSignIn: () -> Unit, onSearchLibrary: () -> Unit) {
    Callout(
        Icons.Filled.Info, "Sign in to identify plants",
        "Each account gets 20 identifications a day. You can browse the library without an account.",
        NunuColors.InfoSoft, NunuColors.Info,
    )
    PrimaryButton("Sign in", onClick = onSignIn)
    SecondaryButton("Search the library", onClick = onSearchLibrary)
}

@Composable
private fun IdleContent(onCamera: () -> Unit, onGallery: () -> Unit, error: String?, remaining: Int?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .background(NunuColors.PrimarySoft, RoundedCornerShape(24.dp))
            .clickable(onClick = onCamera)
            .padding(24.dp),
    ) {
        // Two weighted spacers centre the icon and hint vertically inside the fixed-height box.
        Spacer(Modifier.weight(1f))
        IconCircle(Icons.Filled.PhotoCamera, NunuColors.Primary, NunuColors.Surface, size = 72)
        Text(
            "Fill the frame with leaves or flowers",
            textAlign = TextAlign.Center, color = NunuColors.Primary, fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
    }
    error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
    PrimaryButton("Take a photo", onClick = onCamera)
    SecondaryButton("Choose from gallery", onClick = onGallery)
    // Said before the picker opens, so nobody is surprised later that a gallery photo has no pin.
    Callout(
        Icons.Filled.Info, null,
        "A gallery photo can be identified and sent to an expert, but it cannot go on the map, because the app " +
            "cannot know where it was taken.",
        NunuColors.InfoSoft, NunuColors.Info,
    )
    Text(
        (remaining?.let { "$it identifications left today. " } ?: "") +
            "Identification needs internet. Offline, you can still save the sighting for an expert to name.",
        color = NunuColors.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun WorkingContent(message: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
    ) {
        CircularProgressIndicator()
        Text(message, color = NunuColors.TextSecondary)
    }
}

@Composable
private fun FailedContent(message: String, onTryAgain: () -> Unit, onSearchLibrary: () -> Unit) {
    Callout(Icons.Filled.Warning, "Could not identify", message, NunuColors.WarningSoft, NunuColors.Warning)
    PrimaryButton("Try again", onClick = onTryAgain)
    SecondaryButton("Search the library", onClick = onSearchLibrary)
}

/**
 * The server's gate says this is not a plant. No species is shown and there is deliberately no way to log a
 * sighting from here. "Try again" goes back to the camera, so the same photo is never sent twice.
 */
@Composable
private fun NotPlantContent(photo: File, onTryAgain: () -> Unit) {
    PhotoPreview(photo)
    Callout(
        Icons.Filled.Warning, "This doesn't look like a plant",
        "No species is suggested for this photo. Fill the frame with the leaves or flowers of one plant, " +
            "in good light, and try again.",
        NunuColors.WarningSoft, NunuColors.Warning,
    )
    PrimaryButton("Try again", onClick = onTryAgain)
}

/** It is a plant, but the photo was too unclear to name. An expert can still be asked to name it. */
@Composable
private fun UnsureContent(
    photo: File,
    onTryAgain: () -> Unit,
    onSearchLibrary: () -> Unit,
    onSendToExpert: () -> Unit,
) {
    PhotoPreview(photo)
    Callout(
        Icons.Filled.Warning, "We couldn't identify this plant",
        "The photo wasn't clear enough to name a species. Try a closer photo of the leaves or flowers in " +
            "good light, or send it to an expert to name.",
        NunuColors.WarningSoft, NunuColors.Warning,
    )
    PrimaryButton("Try again", onClick = onTryAgain)
    SecondaryButton("Search the library", onClick = onSearchLibrary)
    SecondaryButton("Send to an expert without an ID", onClick = onSendToExpert)
}

/** No internet: the photo is kept so the user can still log the sighting for an expert to name later. */
@Composable
private fun OfflineContent(
    photo: File,
    onSaveWithoutId: () -> Unit,
    onSearchLibrary: () -> Unit,
    onTryAgain: () -> Unit,
) {
    PhotoPreview(photo)
    Callout(
        Icons.Filled.WifiOff, "You are offline",
        "Plants can't be identified without internet. Save the sighting now and an expert will name it, " +
            "or find the plant yourself in the offline library.",
        NunuColors.WarningSoft, NunuColors.Warning,
    )
    PrimaryButton("Save sighting without ID", onClick = onSaveWithoutId)
    SecondaryButton("Find it in the library", onClick = onSearchLibrary)
    SecondaryButton("Try again", onClick = onTryAgain)
}

/** The identification result: photo, Plant.id suggestions, and whether the selected one is in the library. */
@Composable
private fun ResultContent(
    ui: IdentifyResultUi,
    vm: IdentifyViewModel,
    onOpenPlant: (Long) -> Unit,
    onSearchLibrary: () -> Unit,
    onLogSighting: (SightingDraft) -> Unit,
) {
    if (ui.outcome.demo) {
        Callout(
            Icons.Filled.Info, "Demo result",
            "The server has no Plant.id key yet, so this is a fixed example answer.",
            NunuColors.InfoSoft, NunuColors.Info,
        )
    }
    PhotoPreview(ui.photo)
    LocationLine(ui.fix, ui.source)

    // The warning depends on Plant.id's best guess, not on whichever candidate the user has picked.
    val top = ui.outcome.candidates.first()
    if (top.probability < LOW_CONFIDENCE) {
        Callout(
            Icons.Filled.Warning, "Low confidence",
            "Plant.id is not sure. Pick the candidate that looks right, or search the library by name.",
            NunuColors.WarningSoft, NunuColors.Warning,
        )
    }

    CandidateList(ui.outcome.candidates, ui.selected, onSelect = vm::selectCandidate)
    LibraryMatchSection(ui.match, ui.selected.scientificName, onOpenPlant, onSearchLibrary)
    SecondaryButton(
        if (ui.match != null) "Log this sighting" else "Log sighting anyway",
        onClick = { onLogSighting(ui.toDraft()) },
    )
    SecondaryButton("Identify another plant", onClick = vm::reset)
}

/** The user's photo as a full-width square (cropped to fill); tapping it opens the whole photo. */
@Composable
private fun PhotoPreview(photo: File) {
    var viewing by remember { mutableStateOf(false) }
    PhotoThumb(photo, contentDescription = "Your photo", onOpen = { viewing = true }, modifier = Modifier.fillMaxWidth())
    if (viewing) PhotoViewer(listOf("Your photo" to photo), startIndex = 0, onClose = { viewing = false })
}

@Composable
private fun LocationLine(fix: LocationFix?, source: PhotoSource) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Filled.LocationOn, null, tint = NunuColors.TextSecondary, modifier = Modifier.size(16.dp))
        Text(
            when {
                source == PhotoSource.GALLERY -> "Gallery photo: no location, cannot go on the map"
                fix == null -> "No location captured: cannot go on the map"
                else -> "Location captured with the photo" + (fix.accuracyM?.let { " · accurate to ${it.toInt()} m" } ?: "")
            },
            color = NunuColors.TextSecondary, fontSize = 13.sp,
        )
    }
}

/** Radio list of Plant.id candidates; tapping a row or its radio button selects that candidate. */
@Composable
private fun CandidateList(candidates: List<Candidate>, selected: Candidate, onSelect: (Candidate) -> Unit) {
    SectionCard {
        Text("PLANT.ID SUGGESTIONS", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NunuColors.TextSecondary)
        candidates.forEach { c ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onSelect(c) },
            ) {
                RadioButton(selected = c == selected, onClick = { onSelect(c) })
                Text(c.scientificName, fontStyle = FontStyle.Italic, modifier = Modifier.weight(1f))
                Pill("${(c.probability * 100).roundToInt()}%", NunuColors.Page, NunuColors.Text)
            }
        }
    }
}

/**
 * The safety-critical part of the result. A library [match] links to its cited profile; no match shows a clear
 * "do not use" warning, because NunuLo only presents traditional uses that published sources document.
 */
@Composable
private fun LibraryMatchSection(
    match: PlantEntity?,
    selectedName: String,
    onOpenPlant: (Long) -> Unit,
    onSearchLibrary: () -> Unit,
) {
    if (match != null) {
        Callout(
            Icons.Filled.CheckCircle, "Found in the Sabah library",
            "${match.localName} · ${match.scientificName}" + if (match.isSample) " (sample entry)" else "",
            NunuColors.SuccessSoft, NunuColors.Success,
        )
        PrimaryButton("View plant profile", onClick = { onOpenPlant(match.id) })
    } else {
        Callout(
            Icons.Filled.Warning, "Not a documented medicinal plant",
            "$selectedName is not in NunuLo's Sabah library, so no traditional use is shown. " +
                "Do not eat or use this plant.",
            NunuColors.DangerSoft, NunuColors.Danger,
        )
        PrimaryButton("Search the library", onClick = onSearchLibrary)
    }
}
