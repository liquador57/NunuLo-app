package my.ums.nunulo.ui.map

import android.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.remote.PublicSighting
import my.ums.nunulo.data.repository.MapRepository
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon

// Sightings map: expert-confirmed sightings from Supabase drawn on an OpenStreetMap (osmdroid) map, with a filter
// by plant. MapViewModel holds the data in Compose `mutableStateOf` properties, so the screen recomposes when they
// change. The osmdroid MapView is a classic Android View, embedded in Compose with AndroidView.

/** Rough radius drawn for a blurred sighting (coordinates are rounded to 0.1°, about 11 km). */
private const val BLUR_RADIUS_M = 5_500.0
private val SABAH = GeoPoint(5.55, 116.85)
private const val START_ZOOM = 8.0
private const val MIN_ZOOM = 5.0

// Translucent green for the approximate-area circles (android.graphics.Color ints, because osmdroid draws with Paint).
private val BLUR_FILL = Color.argb(60, 46, 125, 50)
private val BLUR_OUTLINE = Color.argb(160, 46, 125, 50)
private const val BLUR_OUTLINE_WIDTH = 3f

/**
 * Loads confirmed sightings and keeps the map's filter and selection.
 *
 * Uses Compose `mutableStateOf` instead of StateFlow: the screen reads these properties directly and Compose
 * recomposes when they change. `private set` means only this class can change the loaded data.
 */
class MapViewModel(private val repo: MapRepository) : ViewModel() {
    var sightings by mutableStateOf<List<PublicSighting>>(emptyList())
        private set
    /** Plant chosen in the filter chips; null = show all plants. */
    var filterPlantId by mutableStateOf<Long?>(null)
    /** Sighting whose details card is open, or null. */
    var selected by mutableStateOf<PublicSighting?>(null)
    var offline by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set

    /** Sightings that pass the current plant filter. Recomputed on each read (the list is small). */
    val visible get() = sightings.filter { filterPlantId == null || it.plantId == filterPlantId }

    /** Plants that have at least one confirmed sighting, for the filter chips: (plantId, localName), A–Z. */
    val plants get() = sightings.distinctBy { it.plantId }.map { it.plantId to it.localName }.sortedBy { it.second }

    /** Fetches sightings. On failure the previous list is kept and [offline] is set, so the map is not wiped. */
    fun load() {
        viewModelScope.launch {
            loading = true
            repo.confirmedSightings()
                .onSuccess { sightings = it; offline = false }
                .onFailure { offline = true }
            loading = false
        }
    }
}

/** Map tab. Layout: header and filters on top, the map filling the rest, and an attribution line at the bottom. */
@Composable
fun MapScreen(vm: MapViewModel, onOpenPlant: (Long) -> Unit) {
    // Key `Unit` = run once when the screen enters composition (each visit to the tab), not on every recomposition.
    LaunchedEffect(Unit) { vm.load() }

    Column(Modifier.fillMaxSize()) {
        MapHeader(vm)
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp).clipToBounds()) {
            OsmMap(vm.visible, onSelect = { vm.selected = it }, onTapEmpty = { vm.selected = null })
            vm.selected?.let { s ->
                SelectedSightingCard(
                    sighting = s,
                    onClose = { vm.selected = null },
                    onOpenPlant = onOpenPlant,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                )
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Rare species are never shown. Shaded circles are approximate. © OpenStreetMap contributors",
                color = NunuColors.TextSecondary, fontSize = 11.sp,
            )
        }
    }
}

/** Title, sighting count, plant filter chips and the offline warning. */
@Composable
private fun MapHeader(vm: MapViewModel) {
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader("Sightings map")
        val count = vm.visible.size
        Text(
            if (vm.loading) {
                "Loading confirmed sightings…"
            } else {
                "$count expert-confirmed " + if (count == 1) "sighting" else "sightings"
            },
            color = NunuColors.TextSecondary, fontSize = 14.sp,
        )
        val plants = vm.plants
        if (plants.isNotEmpty()) {
            // Changing the filter also closes the details card, since that sighting may now be hidden.
            fun choose(plantId: Long?) {
                vm.filterPlantId = plantId
                vm.selected = null
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(vm.filterPlantId == null, { choose(null) }, label = { Text("All") })
                plants.forEach { (id, name) ->
                    FilterChip(vm.filterPlantId == id, { choose(id) }, label = { Text(name) })
                }
            }
        }
        if (vm.offline) {
            Callout(
                Icons.Filled.WifiOff, "You are offline",
                "The map needs internet to load sightings. Map tiles you viewed before may still show.",
                NunuColors.WarningSoft, NunuColors.Warning,
            )
        }
    }
}

/** Details card shown over the map after tapping a marker or circle. */
@Composable
private fun SelectedSightingCard(
    sighting: PublicSighting,
    onClose: () -> Unit,
    onOpenPlant: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sighting.localName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
        }
        Text(
            // take(10) keeps the yyyy-MM-dd part of the ISO timestamp.
            listOfNotNull(sighting.locationName, "confirmed ${sighting.confirmedAt.take(10)}").joinToString(" · "),
            color = NunuColors.TextSecondary, fontSize = 13.sp,
        )
        if (sighting.isBlurred) {
            Text(
                "Approximate area only: the contributor hid the exact spot.",
                color = NunuColors.TextSecondary, fontSize = 12.sp,
            )
        }
        PrimaryButton("View plant profile", onClick = { onOpenPlant(sighting.plantId) })
    }
}

/**
 * The osmdroid map inside Compose.
 *
 * - `remember { MapView(...) }` creates the Android View once and keeps it across recompositions, so the map does
 *   not reset its zoom/position every time the sightings list changes.
 * - `AndroidView(factory)` hands that view to Compose. The `update` lambda runs once after the view is created and
 *   again whenever OsmMap recomposes with new values (e.g. a new [sightings] list after filtering); each run clears
 *   and rebuilds all overlays, which is simple and fast enough for the small number of sightings.
 */
@Composable
private fun OsmMap(sightings: List<PublicSighting>, onSelect: (PublicSighting) -> Unit, onTapEmpty: () -> Unit) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(START_ZOOM)
            controller.setCenter(SABAH)
            minZoomLevel = MIN_ZOOM
        }
    }
    // osmdroid needs the activity lifecycle to pause and resume its tile loading.
    // DisposableEffect keyed on the lifecycle: the observer is added once and removed (with the map detached)
    // when the composable leaves the screen, so nothing leaks.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); mapView.onDetach() }
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize().clipToBounds(), update = { map ->
        map.overlays.clear()
        // Added first so markers and circles (drawn on top) get taps before the empty map does.
        map.overlays.add(emptyTapOverlay(onTapEmpty))
        sightings.forEach { s ->
            val overlay = if (s.isBlurred) blurredAreaOverlay(map, s, onSelect) else exactMarker(map, s, onSelect)
            map.overlays.add(overlay)
        }
        map.invalidate() // Redraw now that the overlays changed.
    })

    if (sightings.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Callout(
                Icons.Filled.Info, null, "No confirmed sightings to show yet.",
                NunuColors.InfoSoft, NunuColors.Info, modifier = Modifier.padding(12.dp),
            )
        }
    }
}

/** Catches taps on empty map so the details card can close. */
private fun emptyTapOverlay(onTapEmpty: () -> Unit): Overlay = MapEventsOverlay(object : MapEventsReceiver {
    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { onTapEmpty(); return true }
    override fun longPressHelper(p: GeoPoint?): Boolean = false
})

/** A shaded circle for a sighting whose exact spot the contributor hid (privacy blur). */
private fun blurredAreaOverlay(map: MapView, s: PublicSighting, onSelect: (PublicSighting) -> Unit): Overlay =
    Polygon(map).apply {
        points = Polygon.pointsAsCircle(GeoPoint(s.latitude, s.longitude), BLUR_RADIUS_M)
        fillPaint.color = BLUR_FILL
        outlinePaint.color = BLUR_OUTLINE
        outlinePaint.strokeWidth = BLUR_OUTLINE_WIDTH
        title = s.localName
        setOnClickListener { _, _, _ -> onSelect(s); true }
    }

/** A pin at the exact sighting location. The click listener returns true to say the tap was handled. */
private fun exactMarker(map: MapView, s: PublicSighting, onSelect: (PublicSighting) -> Unit): Overlay =
    Marker(map).apply {
        position = GeoPoint(s.latitude, s.longitude)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        title = s.localName
        setOnMarkerClickListener { _, _ -> onSelect(s); true }
    }
