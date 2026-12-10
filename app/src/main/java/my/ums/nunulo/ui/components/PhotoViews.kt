package my.ums.nunulo.ui.components

import my.ums.nunulo.ui.theme.Motion
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// How every photo in the app is shown: a square thumbnail cropped to fill its frame, which opens a full-screen
// viewer showing the whole, uncropped photo. The same two pieces are used on the identify, log, my-sightings,
// details and expert-review screens, so photos behave the same everywhere (Nielsen heuristic 4).

/** The most a photo can be magnified in the viewer. */
private const val MAX_ZOOM = 5f

/**
 * A square photo, centre-cropped to fill the frame, with an "enlarge" badge. Tapping it calls [onOpen].
 * [model] is anything Coil can load: a File, a URL, or null (shows a leaf placeholder and cannot be opened).
 * The size comes from [modifier] (e.g. `Modifier.fillMaxWidth()` or `Modifier.size(72.dp)`).
 */
@Composable
fun PhotoThumb(
    model: Any?,
    contentDescription: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
) {
    // Where this thumbnail sits on screen, so the full-screen viewer can grow out of it.
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .clip(NunuShapes.photo)
            .background(NunuColors.LeafSoft)
            .onGloballyPositioned { c ->
                val root = c.findRootCoordinates().size
                val centre = c.boundsInRoot().center
                if (root.width > 0 && root.height > 0) origin = TransformOrigin(centre.x / root.width, centre.y / root.height)
            }
            .then(
                if (model != null) {
                    Modifier.clickable(onClickLabel = "View photo") { lastPhotoOrigin = origin; onOpen() }
                } else Modifier,
            ),
    ) {
        // The leaf stays underneath as a placeholder while the photo loads (or when there is no photo).
        Icon(Icons.Filled.Eco, contentDescription = null, tint = NunuColors.Primary)
        if (model != null) {
            AsyncImage(
                model, contentDescription = contentDescription, alignment = alignment,
                contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
            )
            Box(
                contentAlignment = Alignment.Center,
                // Top corner: buttons never sit over the middle or bottom of a photo, where the plant usually is.
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                    .background(NunuColors.Surface, CircleShape),
            ) {
                Icon(Icons.Filled.OpenInFull, contentDescription = null, tint = NunuColors.Text, modifier = Modifier.size(14.dp))
            }
        }
    }
}

/**
 * Full-screen dark viewer for one or more photos. Each entry of [photos] is a label ("Plant photo") and a model
 * Coil can load. Swipe moves between photos; pinch zooms. While a photo is zoomed in, dragging pans it instead
 * of changing page.
 */
@Composable
fun PhotoViewer(photos: List<Pair<String, Any?>>, startIndex: Int, onClose: () -> Unit) {
    if (photos.isEmpty()) return
    // The viewer grows out of the thumbnail that was tapped (or the screen centre) and shrinks back on close.
    val origin = remember { lastPhotoOrigin.also { lastPhotoOrigin = TransformOrigin.Center } }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    val close = { closing = true; shown.targetState = false }
    LaunchedEffect(shown.isIdle, closing) { if (closing && shown.isIdle && !shown.currentState) onClose() }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }
        // Zoom is kept here (not per page) so the pager can be locked while the current photo is zoomed in.
        var zoomed by remember { mutableStateOf(false) }
        AnimatedVisibility(
            visibleState = shown,
            enter = scaleIn(tween(Motion.PHOTO, easing = Motion.EnterEasing), initialScale = 0.6f, transformOrigin = origin) +
                fadeIn(tween(Motion.PHOTO, easing = Motion.EnterEasing)),
            exit = scaleOut(tween(Motion.SCREEN_OUT, easing = Motion.ExitEasing), targetScale = 0.6f, transformOrigin = origin) +
                fadeOut(tween(Motion.SCREEN_OUT, easing = Motion.ExitEasing)),
        ) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(NunuSpace.xs)) {
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, contentDescription = "Close photo", tint = Color.White)
                }
                Text(
                    "${photos[pager.currentPage].first} · ${pager.currentPage + 1} of ${photos.size}",
                    color = Color.White, style = NunuType.body,
                )
            }
            HorizontalPager(pager, userScrollEnabled = !zoomed, modifier = Modifier.weight(1f)) { page ->
                ZoomablePhoto(photos[page].second, photos[page].first, onZoomChange = { zoomed = it })
            }
            Text(
                if (photos.size > 1) "Pinch to zoom · swipe for the next photo" else "Pinch to zoom",
                color = Color.White, style = NunuType.small, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(NunuSpace.m),
            )
        }
        }
    }
}

/** Where the last tapped photo thumbnail sits on screen (as fractions); the next viewer grows from there. */
private var lastPhotoOrigin: TransformOrigin = TransformOrigin.Center

/** One page of the viewer: the whole photo (never cropped), which can be pinched larger and dragged around. */
@Composable
private fun ZoomablePhoto(model: Any?, label: String, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)
        // Back at normal size the photo snaps to the centre again.
        offset = if (scale == 1f) Offset.Zero else offset + panChange
        onZoomChange(scale > 1f)
    }
    AsyncImage(
        model, contentDescription = label,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            // canPan = only when zoomed, so a one-finger swipe at normal size still turns the page.
            .transformable(transform, canPan = { scale > 1f })
            // Read inside the layer block, so a pinch only redraws the photo instead of recomposing it every frame.
            .graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
    )
}
