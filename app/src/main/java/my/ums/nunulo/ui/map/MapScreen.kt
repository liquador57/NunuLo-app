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
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

/** Rough radius drawn for a blurred sighting (coordinates are rounded to 0.1°, about 11 km). */
private const val BLUR_RADIUS_M = 5_500.0
private val SABAH = GeoPoint(5.55, 116.85)

class MapViewModel(private val repo: MapRepository) : ViewModel() {
    var sightings by mutableStateOf<List<PublicSighting>>(emptyList())
        private set
    var filterPlantId by mutableStateOf<Long?>(null)
    var selected by mutableStateOf<PublicSighting?>(null)
    var offline by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set

    val visible get() = sightings.filter { filterPlantId == null || it.plantId == filterPlantId }

    /** Plants that have at least one confirmed sighting, for the filter chips. */
    val plants get() = sightings.distinctBy { it.plantId }.map { it.plantId to it.localName }.sortedBy { it.second }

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

@Composable
fun MapScreen(vm: MapViewModel, onOpenPlant: (Long) -> Unit) {
    LaunchedEffect(Unit) { vm.load() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenHeader("Sightings map")
            Text(
                when {
                    vm.loading -> "Loading confirmed sightings…"
                    else -> "${vm.visible.size} expert-confirmed " + if (vm.visible.size == 1) "sighting" else "sightings"
                },
                color = NunuColors.TextSecondary, fontSize = 14.sp,
            )
            if (vm.plants.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(vm.filterPlantId == null, { vm.filterPlantId = null; vm.selected = null }, label = { Text("All") })
                    vm.plants.forEach { (id, name) ->
                        FilterChip(vm.filterPlantId == id, { vm.filterPlantId = id; vm.selected = null }, label = { Text(name) })
                    }
                }
            }
            if (vm.offline) {
                Callout(Icons.Filled.WifiOff, "You are offline",
                    "The map needs internet to load sightings. Map tiles you viewed before may still show.",
                    NunuColors.WarningSoft, NunuColors.Warning)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp).clipToBounds()) {
            OsmMap(vm.visible, onSelect = { vm.selected = it }, onTapEmpty = { vm.selected = null })
            vm.selected?.let { s ->
                SectionCard(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.localName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.selected = null }) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    }
                    Text(
                        listOfNotNull(s.locationName, "confirmed ${s.confirmedAt.take(10)}").joinToString(" · "),
                        color = NunuColors.TextSecondary, fontSize = 13.sp,
                    )
                    if (s.isBlurred) {
                        Text("Approximate area only: the contributor hid the exact spot.",
                            color = NunuColors.TextSecondary, fontSize = 12.sp)
                    }
                    PrimaryButton("View plant profile", onClick = { onOpenPlant(s.plantId) })
                }
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Rare species are never shown. Shaded circles are approximate. © OpenStreetMap contributors",
                color = NunuColors.TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun OsmMap(sightings: List<PublicSighting>, onSelect: (PublicSighting) -> Unit, onTapEmpty: () -> Unit) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(8.0)
            controller.setCenter(SABAH)
            minZoomLevel = 5.0
        }
    }
    // osmdroid needs the activity lifecycle to pause and resume its tile loading.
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
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { onTapEmpty(); return true }
            override fun longPressHelper(p: GeoPoint?): Boolean = false
        }))
        sightings.forEach { s ->
            val point = GeoPoint(s.latitude, s.longitude)
            if (s.isBlurred) {
                map.overlays.add(Polygon(map).apply {
                    points = Polygon.pointsAsCircle(point, BLUR_RADIUS_M)
                    fillPaint.color = Color.argb(60, 46, 125, 50)
                    outlinePaint.color = Color.argb(160, 46, 125, 50)
                    outlinePaint.strokeWidth = 3f
                    title = s.localName
                    setOnClickListener { _, _, _ -> onSelect(s); true }
                })
            } else {
                map.overlays.add(Marker(map).apply {
                    position = point
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = s.localName
                    setOnMarkerClickListener { _, _ -> onSelect(s); true }
                })
            }
        }
        map.invalidate()
    })

    if (sightings.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Callout(Icons.Filled.Info, null, "No confirmed sightings to show yet.",
                NunuColors.InfoSoft, NunuColors.Info, modifier = Modifier.padding(12.dp))
        }
    }
}
