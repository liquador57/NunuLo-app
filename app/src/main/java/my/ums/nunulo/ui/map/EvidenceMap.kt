package my.ums.nunulo.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import my.ums.nunulo.data.remote.NearbyRecord
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuType
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

// A small read-only map used as evidence: one sighting (a pin) beside the published records of the same species
// (blue squares). The expert's review screen and the "Sighting details" screen both use it.
// The public map (MapScreen.kt) draws published records with the same square, so the two always look alike.

/** Zoom used when there is only one point to show (about a district). */
private const val SINGLE_POINT_ZOOM = 11.0
private const val SABAH_ZOOM = 7.0
private val SABAH_CENTRE = GeoPoint(5.55, 116.85)
/** Blank space kept around the points when the map zooms to fit them, in pixels. */
private const val FIT_PADDING_PX = 60
/** Side of the square drawn for a published record, in dp. */
private const val SQUARE_DP = 14
/** Width of the disc drawn for a sighting whose exact spot is hidden, in dp. */
private const val DISC_DP = 20

/**
 * The marker for a published record: a blue square with a white edge. A square (not a pin) so that the two layers
 * differ by shape as well as colour, which still works for colour-blind users and on a sunlit screen.
 */
fun recordSquare(map: MapView): Drawable {
    val density = map.context.resources.displayMetrics.density
    val size = (SQUARE_DP * density).toInt()
    val edge = 2 * density
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
    paint.color = NunuColors.Info.toArgb()
    canvas.drawRect(edge, edge, size - edge, size - edge, paint)
    return BitmapDrawable(map.context.resources, bitmap)
}

/**
 * The marker for a sighting whose exact spot is hidden: a green disc with a white edge. It keeps its size at every
 * zoom, because the shaded area itself is only a few pixels wide when the map shows the whole of Sabah.
 */
fun approximateDisc(map: MapView): Drawable {
    val density = map.context.resources.displayMetrics.density
    val size = (DISC_DP * density).toInt()
    val centre = size / 2f
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(centre, centre, centre, paint)
    paint.color = NunuColors.Primary.toArgb()
    canvas.drawCircle(centre, centre, centre - 2 * density, paint)
    return BitmapDrawable(map.context.resources, bitmap)
}

/**
 * Shows the sighting at ([latitude], [longitude]) as a pin and each of the [nearby] published records as a square,
 * zoomed so that all of them fit. A sighting without a location shows only the records, with a line saying so.
 */
@Composable
fun EvidenceMap(latitude: Double?, longitude: Double?, nearby: List<NearbyRecord>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(SABAH_ZOOM)
            controller.setCenter(SABAH_CENTRE)
        }
    }
    // Free the map's tile threads when this composable leaves the screen.
    DisposableEffect(Unit) { onDispose { mapView.onDetach() } }

    Box(modifier.clipToBounds()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(), update = { map ->
            map.overlays.clear()
            val points = mutableListOf<GeoPoint>()
            val square = recordSquare(map)
            nearby.forEach { record ->
                val point = GeoPoint(record.latitude, record.longitude)
                points += point
                map.overlays.add(Marker(map).apply {
                    position = point
                    icon = square
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    title = record.label
                })
            }
            if (latitude != null && longitude != null) {
                val point = GeoPoint(latitude, longitude)
                points += point
                // Added last so the sighting's pin is drawn on top of the records.
                map.overlays.add(Marker(map).apply {
                    position = point
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = "This sighting"
                })
            }
            // `post` waits until the map has a size; zooming to a bounding box before that does nothing.
            map.post {
                when {
                    points.size > 1 -> map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, FIT_PADDING_PX)
                    points.size == 1 -> { map.controller.setZoom(SINGLE_POINT_ZOOM); map.controller.setCenter(points[0]) }
                }
            }
            map.invalidate()
        })
        if (latitude == null || longitude == null) {
            Text(
                "This sighting has no location", style = NunuType.small, color = NunuColors.Text,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}
