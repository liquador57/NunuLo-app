package my.ums.nunulo.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

// Reads the phone's GPS position at the moment a photo is taken (Google Play services fused location).

/**
 * One GPS reading taken with a camera photo: the position, how accurate it was, and whether Android says it came
 * from a fake-GPS app. The accuracy and the mock flag are shown to the expert as evidence; they come from the
 * phone, so they are signals to weigh, not proof.
 */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    /** Radius in metres the true position is probably within; null when the phone did not report one. */
    val accuracyM: Double?,
    /** True when Android reports the fix was supplied by a mock-location (fake GPS) app. */
    val isMock: Boolean,
)

/** One-shot location reader; returns null instead of throwing when there is no permission or no fix. */
class LocationProvider(private val context: Context) {
    // Created on first use, not when the app starts: most launches never read a GPS fix.
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The current GPS fix, or null if permission is missing or no fix is available. */
    @SuppressLint("MissingPermission")
    suspend fun currentFix(): LocationFix? {
        if (!hasPermission()) return null
        // Turns the callback-based Play services call into a suspend function; cancelling the coroutine
        // also cancels the location request.
        return suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc -> cont.resume(loc?.toFix()) }
                .addOnFailureListener { cont.resume(null) }
            cont.invokeOnCancellation { cts.cancel() }
        }
    }

    private fun Location.toFix() = LocationFix(
        latitude = latitude,
        longitude = longitude,
        accuracyM = if (hasAccuracy()) accuracy.toDouble() else null,
        // Android 12 (API 31) renamed the mock check; older phones use the earlier name.
        isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isMock else @Suppress("DEPRECATION") isFromMockProvider,
    )
}
