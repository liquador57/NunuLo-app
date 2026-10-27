package my.ums.nunulo.data.repository

import android.content.Context
import android.util.Base64
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

data class Candidate(val scientificName: String, val probability: Double)

data class IdentifyOutcome(
    val candidates: List<Candidate>,
    val isPlantProbability: Double?,
    val demo: Boolean,
    /** Identifications left today for this user. */
    val remaining: Int?,
)

class OfflineException : Exception("No internet connection")
class QuotaException(message: String) : Exception(message)

@Serializable
private data class IdentifyRequest(val image: String, val latitude: Double?, val longitude: Double?)

@Serializable
private data class IdentifyResponse(
    val demo: Boolean = false,
    val remaining: Int? = null,
    @SerialName("is_plant") val isPlant: Double? = null,
    val suggestions: List<SuggestionDto> = emptyList(),
)

@Serializable
private data class SuggestionDto(val name: String, val probability: Double)

/**
 * Sends the photo to the "identify" Edge Function, which calls Plant.id with a key
 * kept on the server and enforces a daily limit per user. The AI only suggests
 * species — whether a plant is shown as medicinal is decided by the cited library.
 */
class IdentifyRepository(
    private val context: Context,
    private val supabase: SupabaseClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun identify(photo: File, latitude: Double?, longitude: Double?): Result<IdentifyOutcome> = runCatching {
        if (!context.isOnline()) throw OfflineException()
        val image = withContext(Dispatchers.Default) { Base64.encodeToString(ImageEncoder.jpeg(photo), Base64.NO_WRAP) }
        val response = try {
            supabase.functions.invoke("identify", IdentifyRequest(image, latitude, longitude))
        } catch (e: Exception) {
            if (e.message.orEmpty().contains("limit", ignoreCase = true)) {
                throw QuotaException("You have used today's identifications. Try again tomorrow, or search the library.")
            }
            throw e
        }
        val body = json.decodeFromString<IdentifyResponse>(response.body<String>())
        IdentifyOutcome(
            candidates = body.suggestions.map { Candidate(it.name, it.probability) },
            isPlantProbability = body.isPlant,
            demo = body.demo,
            remaining = body.remaining,
        )
    }
}
