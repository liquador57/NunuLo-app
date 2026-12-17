package my.ums.nunulo.ui.map

import android.graphics.drawable.Drawable
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.Motion
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import my.ums.nunulo.ui.components.LocalNameMode
import android.content.Intent
import android.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Info
import my.ums.nunulo.ui.components.Callout
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import my.ums.nunulo.data.local.ReferenceLocalityEntity
import my.ums.nunulo.data.remote.PublicSighting
import my.ums.nunulo.ui.components.HelpButton
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.theme.MIN_TOUCH
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon

// The public map. The OpenStreetMap (osmdroid) map fills the whole screen; the plant filter, the two layer
// switches and the help button float over the top of it, and a card floats over the bottom with the legend and
// the details of whatever was tapped. The data and the filter live in MapViewModel.
// The osmdroid MapView is a classic Android View, embedded in Compose with AndroidView.

/** Rough radius drawn for a blurred sighting (coordinates are rounded to 0.1°, about 11 km). */
private const val BLUR_RADIUS_M = 5_500.0
private val SABAH = GeoPoint(5.55, 116.85)
private const val START_ZOOM = 8.0
private const val MIN_ZOOM = 5.0

// Translucent green for the approximate-area circles (android.graphics.Color ints, because osmdroid draws with Paint).
private val BLUR_FILL = Color.argb(60, 46, 125, 50)
private val BLUR_OUTLINE = Color.argb(160, 46, 125, 50)
private const val BLUR_OUTLINE_WIDTH = 3f

/** Where a published record opens on the web. GBIF gives every record a permanent page. */
private const val GBIF_RECORD_URL = "https://www.gbif.org/occurrence/"

private val MAP_HELP = listOf(
    "Blue squares are published records: herbarium specimens collected in Sabah, taken from GBIF.",
    "Green pins are sightings from app users that an expert confirmed as growing wild.",
    "Herbs planted in a garden or a pot are never green pins. A planted herb does not tell you where the plant grows naturally.",
    "A green dot in a shaded circle is also a confirmed wild sighting, but the contributor hid the exact spot: the plant is somewhere in that area. Rare species are never shown.",
    "A photo chosen from the gallery has no location, so it can never become a green pin.",
    "Orange pins are reported locations: the person who took the photo said where it was, but no GPS measured it. An expert confirmed the plant, not the exact spot. They can be switched off with the Reported locations button.",
)

/** Map tab. [onOpenPlant] opens the library profile of the selected item's plant. */
@Composable
fun MapScreen(vm: MapViewModel, onOpenPlant: (Long) -> Unit) {
    // Key `Unit` = run once when the screen enters composition (each visit to the tab), not on every recomposition.
    LaunchedEffect(Unit) { vm.load() }
    // Plant names follow the setting chosen on Home / Me / Library.
    val nameMode = LocalNameMode.current
    LaunchedEffect(nameMode) { vm.nameMode = nameMode }

    // `remember` with keys: the lists handed to the map only change when the data, the filter or a layer switch
    // changes. Opening a details card must not rebuild several hundred markers.
    val allRecords = remember(vm.records, vm.filterPlantId) { vm.filteredRecords }
    val allSightings = remember(vm.sightings, vm.filterPlantId) { vm.filteredSightings }
    val shownRecords = remember(allRecords, vm.showRecords) { if (vm.showRecords) allRecords else emptyList() }
    val shownSightings = remember(allSightings, vm.showSightings) { if (vm.showSightings) allSightings else emptyList() }
    val allReported = remember(vm.reported, vm.filterPlantId) { vm.filteredReported }
    val shownReported = remember(allReported, vm.showReported) { if (vm.showReported) allReported else emptyList() }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        OsmMap(
            shownRecords, shownSightings + shownReported,
            onSelect = { vm.selected = it },
            onTapEmpty = { vm.selected = null },
        )
        MapControls(vm, allRecords.size, allSightings.size, allReported.size, Modifier.align(Alignment.TopCenter))
        BottomCard(
            vm, nothingForPlant = !vm.loading && allRecords.isEmpty() && allSightings.isEmpty() && allReported.isEmpty(),
            onOpenPlant = onOpenPlant, modifier = Modifier.align(Alignment.BottomCenter).padding(NunuSpace.m),
        )
    }
}

/** Floating over the top of the map: the plant filter and help, then the two layer switches, then the offline note. */
@Composable
private fun MapControls(vm: MapViewModel, recordCount: Int, sightingCount: Int, reportedCount: Int, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(NunuSpace.s),
        modifier = modifier.fillMaxWidth().statusBarsPadding().padding(NunuSpace.m),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s), verticalAlignment = Alignment.CenterVertically) {
            PlantFilter(vm, Modifier.weight(1f))
            Surface(shape = CircleShape, color = NunuColors.Surface, shadowElevation = 2.dp) {
                HelpButton("About this map", MAP_HELP)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            LayerChip("Published records ($recordCount)", vm.showRecords, Modifier.weight(1f)) {
                vm.showRecords = !vm.showRecords
                if (vm.selected is MapSelection.Record) vm.selected = null
            }
            LayerChip("Confirmed sightings ($sightingCount)", vm.showSightings, Modifier.weight(1f)) {
                vm.showSightings = !vm.showSightings
                if ((vm.selected as? MapSelection.Sighting)?.sighting?.reported == false) vm.selected = null
            }
        }
        // The reported layer only appears once there is something in it, so the usual map is unchanged.
        if (reportedCount > 0) {
            LayerChip("Reported locations ($reportedCount)", vm.showReported, Modifier.fillMaxWidth()) {
                vm.showReported = !vm.showReported
                if ((vm.selected as? MapSelection.Sighting)?.sighting?.reported == true) vm.selected = null
            }
        }
        if (vm.offline) {
            FloatingNote(Icons.Filled.WifiOff, "You are offline. Published records still show; confirmed sightings need the internet.")
        }
    }
}

/** The plant filter: one wide button that opens a menu of the plants that have something on the map. */
@Composable
private fun PlantFilter(vm: MapViewModel, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { open = true }, shape = NunuShapes.pill, color = NunuColors.Surface,
            shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = NunuSpace.l)) {
                Text(
                    vm.filterPlantId?.let { vm.plantNames[it] } ?: "All plants",
                    style = NunuType.bodyStrong, modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose a plant")
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("All plants", style = NunuType.body) }, onClick = { vm.choosePlant(null); open = false })
            vm.plants.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name, style = NunuType.body) }, onClick = { vm.choosePlant(id); open = false })
            }
        }
    }
}

/** A switch for one map layer. A tick and a filled background show it is on (not colour alone). */
@Composable
private fun LayerChip(text: String, on: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    Surface(
        checked = on, onCheckedChange = { onToggle() }, shape = NunuShapes.pill,
        color = if (on) NunuColors.PrimarySoft else NunuColors.Surface,
        border = BorderStroke(1.dp, if (on) NunuColors.Primary else NunuColors.Border),
        shadowElevation = 2.dp, modifier = modifier.heightIn(min = MIN_TOUCH),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs),
            modifier = Modifier.padding(horizontal = NunuSpace.m, vertical = NunuSpace.s),
        ) {
            if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = NunuColors.Primary, modifier = Modifier.size(18.dp))
            Text(text, style = NunuType.small, color = NunuColors.Text)
        }
    }
}

@Composable
private fun FloatingNote(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = NunuColors.WarningSoft, shadowElevation = 2.dp) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(NunuSpace.s), verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(NunuSpace.m),
        ) {
            Icon(icon, contentDescription = null, tint = NunuColors.Warning)
            Text(text, style = NunuType.small, color = NunuColors.Text)
        }
    }
}

/**
 * The card over the bottom of the map. With something selected it shows that item's details; otherwise only the
 * legend. The legend is in both, so the user never has to remember what a square or a pin means.
 */
@Composable
private fun BottomCard(vm: MapViewModel, nothingForPlant: Boolean, onOpenPlant: (Long) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = NunuShapes.leaf(28.dp, 8.dp), color = NunuColors.Surface, shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.animateContentSize(tween(Motion.SHEET, easing = Motion.EnterEasing)).padding(NunuSpace.l),
            verticalArrangement = Arrangement.spacedBy(NunuSpace.s),
        ) {
            // A tapped point's details slide up into the card; closing them fades them out.
            AnimatedContent(
                targetState = vm.selected,
                transitionSpec = {
                    (slideInVertically(tween(Motion.SHEET, easing = Motion.EnterEasing)) { it / 3 } +
                        fadeIn(tween(Motion.SHEET, easing = Motion.EnterEasing))) togetherWith
                        fadeOut(tween(Motion.SCREEN_OUT, easing = Motion.ExitEasing))
                },
                label = "mapDetails",
            ) { selected -> Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            when (selected) {
                is MapSelection.Record -> RecordDetails(
                    selected.record, vm.plantNames[selected.record.plantId], onClose = { vm.selected = null }, onOpenPlant,
                )
                is MapSelection.Sighting -> SightingDetails(
                    selected.sighting, vm.plantNames[selected.sighting.plantId], onClose = { vm.selected = null }, onOpenPlant,
                )
                null -> if (nothingForPlant) {
                    Text("No published records or confirmed sightings for this plant yet.", style = NunuType.body)
                }
            }
            } }
            Legend()
        }
    }
}

/** Square = published record, pin = confirmed wild sighting, dot = the same with its exact spot hidden, plus the map's copyright line. */
@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.l), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(NunuColors.Info))
            Text("Herbarium record", style = NunuType.small)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = NunuColors.Primary, modifier = Modifier.size(18.dp))
            Text("Wild sighting", style = NunuType.small)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.l), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(NunuColors.Primary, CircleShape))
            Text("Approximate area", style = NunuType.small)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = NunuColors.Warning, modifier = Modifier.size(18.dp))
            Text("Reported location", style = NunuType.small)
        }
    }
    Text("Map © OpenStreetMap contributors", style = NunuType.small, color = NunuColors.TextSecondary)
}

@Composable
private fun CardTitle(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = NunuType.heading, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
}

/** Details of a tapped published record, with a link to the record's own page on gbif.org. */
@Composable
private fun RecordDetails(record: ReferenceLocalityEntity, plantName: String?, onClose: () -> Unit, onOpenPlant: (Long) -> Unit) {
    val context = LocalContext.current
    CardTitle(plantName ?: "Published record", onClose)
    Text(
        listOfNotNull(record.label, record.eventYear?.let { "collected $it" }, "via GBIF").joinToString(" · "),
        style = NunuType.body,
    )
    record.localityText?.let { Text(it, style = NunuType.small, color = NunuColors.TextSecondary) }
    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
        record.gbifKey?.let { key ->
            SecondaryButton(
                "Open the record", modifier = Modifier.weight(1f),
                // Opens in the phone's browser; nothing happens if the phone has no browser.
                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, (GBIF_RECORD_URL + key).toUri())) } },
            )
        }
        PrimaryButton("Plant profile", onClick = { onOpenPlant(record.plantId) }, modifier = Modifier.weight(1f))
    }
}

/** Details of a tapped sighting: where, when, and which expert confirmed it. */
@Composable
private fun SightingDetails(
    sighting: PublicSighting,
    plantName: String?,
    onClose: () -> Unit,
    onOpenPlant: (Long) -> Unit,
) {
    CardTitle(plantName ?: sighting.localName, onClose)
    Text(
        // take(10) keeps the yyyy-MM-dd part of the ISO timestamp.
        listOfNotNull(sighting.locationName, "confirmed ${sighting.confirmedAt.take(10)}").joinToString(" · "),
        style = NunuType.body,
    )
    if (sighting.reported) {
        Callout(
            Icons.Filled.Info, null,
            "Location reported by the person who took the photo, not measured by GPS. The expert confirmed the plant, not the exact spot." +
                if (sighting.isWild == false) " It is a planted herb." else "",
            NunuColors.WarningSoft, NunuColors.Warning,
        )
    }
    sighting.confirmedBy?.let { Text("Confirmed by $it", style = NunuType.small, color = NunuColors.TextSecondary) }
    if (sighting.isBlurred) {
        Text("Approximate area only: the contributor hid the exact spot.", style = NunuType.small, color = NunuColors.TextSecondary)
    }
    PrimaryButton("View plant profile", onClick = { onOpenPlant(sighting.plantId) })
}

/**
 * The osmdroid map inside Compose.
 *
 * - `remember { MapView(...) }` creates the Android View once and keeps it across recompositions, so the map does
 *   not reset its zoom/position every time the lists change.
 * - `AndroidView(factory)` hands that view to Compose. The `update` lambda runs once after the view is created and
 *   again whenever OsmMap recomposes with new lists (a filter or layer change); each run clears and rebuilds all
 *   overlays, which is simple and fast enough for a few hundred markers.
 */
@Composable
private fun OsmMap(
    records: List<ReferenceLocalityEntity>,
    sightings: List<PublicSighting>,
    onSelect: (MapSelection) -> Unit,
    onTapEmpty: () -> Unit,
) {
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

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(), update = { map ->
        map.overlays.clear()
        // Added first so markers and circles (drawn on top) get taps before the empty map does.
        map.overlays.add(emptyTapOverlay(onTapEmpty))
        // One square drawable is shared by every record marker.
        val square = recordSquare(map)
        records.forEach { r ->
            map.overlays.add(Marker(map).apply {
                position = GeoPoint(r.latitude, r.longitude)
                icon = square
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = r.label
                setOnMarkerClickListener { _, _ -> onSelect(MapSelection.Record(r)); true }
            })
        }
        // Sightings are added after the records, so a pin is drawn on top of a square at the same place.
        // Like the square, one green pin drawable is shared by every exact sighting marker.
        val pin = sightingPin(map)
        val disc = approximateDisc(map)
        // Reported locations get their own orange pin, so they are never mistaken for GPS sightings.
        val reportedPin = sightingPin(map, NunuColors.Warning)
        sightings.forEach { s ->
            if (s.isBlurred) {
                map.overlays.add(blurredAreaOverlay(map, s, onSelect))
                map.overlays.add(sightingMarker(map, s, if (s.reported) reportedPin else disc, Marker.ANCHOR_CENTER, onSelect))
            } else {
                map.overlays.add(sightingMarker(map, s, if (s.reported) reportedPin else pin, Marker.ANCHOR_BOTTOM, onSelect))
            }
        }
        map.invalidate() // Redraw now that the overlays changed.
    })
}

/** Catches taps on empty map so the details card can close. */
private fun emptyTapOverlay(onTapEmpty: () -> Unit): Overlay = MapEventsOverlay(object : MapEventsReceiver {
    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { onTapEmpty(); return true }
    override fun longPressHelper(p: GeoPoint?): Boolean = false
})

/** A shaded circle for a sighting whose exact spot the contributor hid (privacy blur). */
private fun blurredAreaOverlay(map: MapView, s: PublicSighting, onSelect: (MapSelection) -> Unit): Overlay =
    Polygon(map).apply {
        points = Polygon.pointsAsCircle(GeoPoint(s.latitude, s.longitude), BLUR_RADIUS_M)
        fillPaint.color = BLUR_FILL
        outlinePaint.color = BLUR_OUTLINE
        outlinePaint.strokeWidth = BLUR_OUTLINE_WIDTH
        title = s.localName
        setOnClickListener { _, _, _ -> onSelect(MapSelection.Sighting(s)); true }
    }

/** osmdroid's own pin, tinted to the app's green. `mutate` keeps the tint from leaking to osmdroid's default pin. */
private fun sightingPin(map: MapView, color: androidx.compose.ui.graphics.Color = NunuColors.Primary): Drawable? =
    ContextCompat.getDrawable(map.context, org.osmdroid.library.R.drawable.marker_default)?.mutate()?.apply {
        setTint(color.toArgb())
    }

/** A sighting's marker: the pin stands on the exact spot, the disc sits in the middle of the approximate area. The click listener returns true to say the tap was handled. */
private fun sightingMarker(map: MapView, s: PublicSighting, image: Drawable?, anchorY: Float, onSelect: (MapSelection) -> Unit): Overlay =
    Marker(map).apply {
        position = GeoPoint(s.latitude, s.longitude)
        image?.let { icon = it }
        setAnchor(Marker.ANCHOR_CENTER, anchorY)
        title = s.localName
        setOnMarkerClickListener { _, _ -> onSelect(MapSelection.Sighting(s)); true }
    }
