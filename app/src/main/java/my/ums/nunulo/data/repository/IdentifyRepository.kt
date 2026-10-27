package my.ums.nunulo.data.repository

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import my.ums.nunulo.data.remote.IdentifyRequest
import my.ums.nunulo.data.remote.PlantIdService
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
        val image = withContext(Dispatchers.Default) { Base64.encodeToString(ImageEncoder.jpeg(photo), Base64.NO_WRAP) }
        val response = service.identify(apiKey, IdentifyRequest(listOf(image), latitude, longitude))
        IdentifyOutcome(
            candidates = response.result?.classification?.suggestions.orEmpty()
                .take(5)
                .map { Candidate(it.name, it.probability) },
            isPlantProbability = response.result?.isPlant?.probability,
            demo = false,
        )
    }
}
