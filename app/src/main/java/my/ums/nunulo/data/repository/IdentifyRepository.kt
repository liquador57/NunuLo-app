package my.ums.nunulo.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import my.ums.nunulo.data.remote.IdentifyRequest
import my.ums.nunulo.data.remote.PlantIdService
import java.io.ByteArrayOutputStream
import java.io.File

data class Candidate(val scientificName: String, val probability: Double)

data class IdentifyOutcome(
    val candidates: List<Candidate>,
    val isPlantProbability: Double?,
    val demo: Boolean,
)

/**
 * Sends the photo to Plant.id. The AI only suggests species — whether a plant
 * is shown as medicinal is decided by matching against the cited library.
 */
class IdentifyRepository(
    private val service: PlantIdService,
    private val apiKey: String,
) {
    val isDemoMode: Boolean get() = apiKey.isBlank()

    suspend fun identify(photo: File, latitude: Double?, longitude: Double?): Result<IdentifyOutcome> = runCatching {
        if (isDemoMode) {
            // No API key yet: return a fixed answer so the flow can be tested end to end.
            delay(800)
            return@runCatching IdentifyOutcome(
                candidates = listOf(
                    Candidate("Etlingera coccinea", 0.92),
                    Candidate("Etlingera elatior", 0.05),
                    Candidate("Dieffenbachia seguine", 0.02),
                ),
                isPlantProbability = 0.99,
                demo = true,
            )
        }
        val image = withContext(Dispatchers.Default) { encodeScaled(photo) }
        val response = service.identify(apiKey, IdentifyRequest(listOf(image), latitude, longitude))
        IdentifyOutcome(
            candidates = response.result?.classification?.suggestions.orEmpty()
                .take(5)
                .map { Candidate(it.name, it.probability) },
            isPlantProbability = response.result?.isPlant?.probability,
            demo = false,
        )
    }

    /** Downscales to ~1280 px and JPEG-encodes, keeping uploads small on mobile data. */
    private fun encodeScaled(file: File, maxSide: Int = 1280): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Could not read the photo")
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bitmap.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
