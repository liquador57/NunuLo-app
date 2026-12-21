package my.ums.nunulo.ui.identify

import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.Motion
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.filled.Eco
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Animatable
import my.ums.nunulo.ui.components.shown
import my.ums.nunulo.ui.components.PlantNameText
import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.components.confidenceWords
import my.ums.nunulo.ui.components.HelpButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.foundation.layout.heightIn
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
import my.ums.nunulo.ui.components.copyToDrafts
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
        if (uri != null) copyToDrafts(context, uri)?.let { vm.onPhotoReady(it, PhotoSource.GALLERY) }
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

    // The body scrolls (the square photo is tall); the main actions stay in a bar fixed at the bottom, so they
    // are always within reach of a thumb and never hidden below the photo.
    Column(Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            // Back from a result returns to the camera prompt first; back from the prompt leaves the screen.
            ScreenHeader(
                "Identify plant",
                onBack = { if (state is IdentifyState.Idle) onBack() else vm.reset() },
                actions = { HelpButton("Taking a good photo", PHOTO_TIPS) },
            )
            if (!signedIn) {
                GuestContent(onSignIn, onSearchLibrary)
            } else {
                when (val s = state) {
                    IdentifyState.Idle -> IdleContent(::startCamera, ::startGallery, cameraError, remaining)
                    is IdentifyState.Working -> WorkingContent(s.message)
                    is IdentifyState.Failed -> FailedContent(s.message, onTryAgain = vm::reset, onSearchLibrary)
                    is IdentifyState.NotPlant -> NotPlantContent(s.photo)
                    is IdentifyState.Unsure -> UnsureContent(s.photo)
                    is IdentifyState.Offline -> OfflineContent(s.photo)
                    is IdentifyState.Result -> ResultContent(s.ui, vm)
                }
            }
        }
        if (signedIn) {
            when (val s = state) {
                is IdentifyState.NotPlant -> ActionBar {
                    PrimaryButton("Try again", onClick = vm::reset)
                }
                is IdentifyState.Unsure -> ActionBar {
                    PrimaryButton("Try again", onClick = vm::reset)
                    SecondaryButton("Send to an expert without an ID", onClick = { onLogSighting(s.toDraft()) })
                    TextButton(onClick = onSearchLibrary, modifier = Modifier.fillMaxWidth()) {
                        Text("Search the library", style = NunuType.body)
                    }
                }
                is IdentifyState.Offline -> ActionBar {
                    PrimaryButton("Save sighting without ID", onClick = { onLogSighting(s.toDraft()) })
                    SecondaryButton("Find it in the library", onClick = onSearchLibrary)
                    TextButton(onClick = { vm.onPhotoReady(s.photo, s.source) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Try again", style = NunuType.body)
                    }
                }
                is IdentifyState.Result -> ActionBar {
                    val match = s.ui.match
                    if (match != null) {
                        PrimaryButton("View plant profile", onClick = { onOpenPlant(match.id) })
                        SecondaryButton("Log this sighting", onClick = { onLogSighting(s.ui.toDraft()) })
                    } else {
                        PrimaryButton("Search the library", onClick = onSearchLibrary)
                        SecondaryButton("Log sighting anyway", onClick = { onLogSighting(s.ui.toDraft()) })
                    }
                }
                else -> Unit
            }
        }
    }
}

/** What the "?" button explains: how to take a photo the AI and an expert can both use. */
private val PHOTO_TIPS = listOf(
    "Fill the frame with the leaves or flowers of one plant.",
    "Use good light and hold the phone still, so the photo is sharp.",
    "Take the photo with the camera, not the gallery, if you want the sighting on the map.",
    "The percentage is the AI's guess. An expert still checks every sighting.",
)

/** The bar fixed under the scrolling body: one to three stacked actions on a white surface. */
@Composable
private fun ActionBar(content: @Composable () -> Unit) {
    Surface(color = NunuColors.Surface, shadowElevation = 8.dp) {
        Column(
            verticalArrangement = Arrangement.spacedBy(NunuSpace.s),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = NunuSpace.m),
        ) { content() }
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
        PulsingLeaf()
        Text(message, color = NunuColors.TextSecondary)
    }
}

/**
 * The only movement that runs without a tap: one leaf gently fading in and out while the photo is being
 * identified. It exists only in the Working state, so it stops the moment a result (or an error) arrives.
 */
@Composable
private fun PulsingLeaf() {
    val pulse = rememberInfiniteTransition(label = "identifying")
    val alpha by pulse.animateFloat(
        initialValue = 0.45f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = Motion.StandardEasing), RepeatMode.Reverse),
        label = "leaf",
    )
    Icon(
        Icons.Filled.Eco, contentDescription = "Identifying",
        tint = NunuColors.Primary, modifier = Modifier.size(56.dp).graphicsLayer { this.alpha = alpha },
    )
}

@Composable
private fun FailedContent(message: String, onTryAgain: () -> Unit, onSearchLibrary: () -> Unit) {
    Callout(Icons.Filled.Warning, "Could not identify", message, NunuColors.WarningSoft, NunuColors.Warning)
    PrimaryButton("Try again", onClick = onTryAgain)
    SecondaryButton("Search the library", onClick = onSearchLibrary)
}

/**
 * The server's gate says this is not a plant. No species is shown and there is deliberately no way to log a
 * sighting from here. "Try again" (in the action bar) goes back to the camera, so the same photo is never sent twice.
 */
@Composable
private fun NotPlantContent(photo: File) {
    PhotoPreview(photo)
    Callout(
        Icons.Filled.Warning, "This doesn't look like a plant",
        "No species is suggested for this photo. Fill the frame with the leaves or flowers of one plant, " +
            "in good light, and try again.",
        NunuColors.WarningSoft, NunuColors.Warning,
    )
}

/** It is a plant, but the photo was too unclear to name. An expert can still be asked to name it. */
@Composable
private fun UnsureContent(photo: File) {
    PhotoPreview(photo)
    Callout(
        Icons.Filled.Warning, "We couldn't identify this plant",
        "The photo wasn't clear enough to name a species. Try a closer photo of the leaves or flowers in " +
            "good light, or send it to an expert to name.",
        NunuColors.WarningSoft, NunuColors.Warning,
    )
}

/** No internet: the photo is kept so the user can still log the sighting for an expert to name later. */
@Composable
private fun OfflineContent(photo: File) {
    PhotoPreview(photo)
    Callout(
        Icons.Filled.WifiOff, "You are offline",
        "Plants can't be identified without internet. Save the sighting now and an expert will name it, " +
            "or find the plant yourself in the offline library.",
        NunuColors.WarningSoft, NunuColors.Warning,
    )
}

/**
 * The identification result: the photo, then the best match as one card (name, how sure the AI is, and what the
 * Sabah library says about it), then the other candidates folded away. The actions are in the bar at the bottom.
 */
@Composable
private fun ResultContent(ui: IdentifyResultUi, vm: IdentifyViewModel) {
    if (ui.outcome.demo) {
        Callout(
            Icons.Filled.Info, "Demo result",
            "The server has no Plant.id key yet, so this is a fixed example answer.",
            NunuColors.InfoSoft, NunuColors.Info,
        )
    }
    PhotoPreview(ui.photo)
    LocationLine(ui.fix, ui.source)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("POSSIBLE MATCHES", style = NunuType.label, color = NunuColors.TextSecondary, modifier = Modifier.weight(1f))
        ui.outcome.remaining?.let { Text("$it identifications left today", style = NunuType.small, color = NunuColors.TextSecondary) }
    }

    // The warning depends on the AI's best guess, not on whichever candidate the user has picked.
    val top = ui.outcome.candidates.first()
    if (top.probability < LOW_CONFIDENCE) {
        Callout(
            Icons.Filled.Warning, "The AI is not sure",
            "Open \"Other possible matches\" and pick the one that looks right, or search the library by name.",
            NunuColors.WarningSoft, NunuColors.Warning,
        )
    }

    BestMatchCard(ui.selected, ui.match)
    OtherMatches(ui.outcome.candidates.filter { it != ui.selected }, onSelect = vm::selectCandidate)
    TextButton(onClick = vm::reset, modifier = Modifier.fillMaxWidth()) {
        Text("Identify another plant", style = NunuType.body)
    }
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

/**
 * The selected candidate as one card. The library answer is the safety-critical part: a [match] says the plant is
 * documented (its profile has the cited uses); no match shows a clear "do not use" warning, because NunuLo only
 * presents traditional uses that published sources document.
 */
@Composable
private fun BestMatchCard(candidate: Candidate, match: PlantEntity?) {
    SectionCard {
        if (match != null) PlantNameText(match.shown(), NunuType.title, color = NunuColors.Deep)
        else Text(candidate.scientificName, style = NunuType.title, color = NunuColors.Deep, fontStyle = FontStyle.Italic)
        if (match != null) {
            Text(candidate.scientificName, style = NunuType.body, fontStyle = FontStyle.Italic, color = NunuColors.TextSecondary)
        }
        Text(
            "${confidenceWords(candidate.probability)} · ${(candidate.probability * 100).roundToInt()}% match",
            style = NunuType.bodyStrong,
        )
        // The bar fills from empty the moment the result arrives; then the library verdict fades in. The verdict
        // keeps its space from the start (only its opacity changes), so nothing on screen jumps.
        val fill = remember(candidate) { Animatable(0f) }
        var verdictShown by remember(candidate) { mutableStateOf(false) }
        LaunchedEffect(candidate) {
            fill.animateTo(candidate.probability.toFloat().coerceIn(0f, 1f), tween(Motion.BAR, easing = Motion.EnterEasing))
            verdictShown = true
        }
        val verdictAlpha by animateFloatAsState(if (verdictShown) 1f else 0f, tween(Motion.CHIP), label = "verdict")
        LinearProgressIndicator(
            progress = { fill.value },
            color = NunuColors.Success, trackColor = NunuColors.Border, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(NunuShapes.pill),
        )
        if (match != null) {
            Callout(
                Icons.Filled.CheckCircle, "In the Sabah library",
                "Its profile has the documented uses, safety notes and sources." +
                    if (match.isSample) " (Sample entry.)" else "",
                NunuColors.SuccessSoft, NunuColors.Success,
                modifier = Modifier.graphicsLayer { alpha = verdictAlpha },
            )
        } else {
            Callout(
                Icons.Filled.Warning, "Not a documented medicinal plant",
                "${candidate.scientificName} is not in NunuLo's Sabah library, so no traditional use is shown. " +
                    "Do not eat or use this plant.",
                NunuColors.DangerSoft, NunuColors.Danger,
                modifier = Modifier.graphicsLayer { alpha = verdictAlpha },
            )
        }
    }
}

/** The other candidates, folded away until asked for. Tapping one makes it the selected match. */
@Composable
private fun OtherMatches(others: List<Candidate>, onSelect: (Candidate) -> Unit) {
    if (others.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    SectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH).clickable { open = !open },
        ) {
            Text("Other possible matches (${others.size})", style = NunuType.bodyStrong, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (open) "Hide" else "Show",
            )
        }
        if (open) others.forEach { c ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH).clickable(onClickLabel = "Choose this match") { onSelect(c) },
            ) {
                Text(c.scientificName, style = NunuType.body, fontStyle = FontStyle.Italic, modifier = Modifier.weight(1f))
                Pill("${(c.probability * 100).roundToInt()}%", NunuColors.Page, NunuColors.Text)
            }
        }
    }
}
