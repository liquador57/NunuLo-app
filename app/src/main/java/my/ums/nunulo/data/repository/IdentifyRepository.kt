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

// Repository layer for plant identification: sends a photo to the Supabase "identify" Edge Function
// (which calls Plant.id) and turns the reply into ranked species candidates.

/** One species suggestion from Plant.id with its probability (0 to 1). */
data class Candidate(val scientificName: String, val probability: Double)

/** The result shown on the identify screen. */
data class IdentifyOutcome(
    val candidates: List<Candidate>,
    val isPlantProbability: Double?,
    val demo: Boolean,
    /** Identifications left today for this user. */
    val remaining: Int?,
    /** The server gate's decision; [candidates] is empty unless this is [IdentifyKind.IDENTIFIED]. */
    val kind: IdentifyKind,
)

/** Thrown before calling the server when the phone has no internet. */
class OfflineException : Exception("No internet connection")
/** Thrown when the server's daily identification limit for this user is used up. */
class QuotaException(message: String) : Exception(message)

@Serializable
private data class IdentifyRequest(val image: String, val latitude: Double?, val longitude: Double?)

@Serializable
private data class IdentifyResponse(
    val demo: Boolean = false,
    val remaining: Int? = null,
    @SerialName("is_plant") val isPlant: Double? = null,
    /** "identified", "not_plant" or "unsure"; missing from the older server version. */
    val outcome: String? = null,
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
    /** Lenient parser: extra fields in the Edge Function reply must not break the app. */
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
        val kind = identifyKindOf(body.outcome, body.suggestions.size)
        IdentifyOutcome(
            // A refused photo shows no species, whatever the reply contains.
            candidates = if (kind == IdentifyKind.IDENTIFIED) {
                body.suggestions.map { Candidate(it.name, it.probability) }
            } else emptyList(),
            isPlantProbability = body.isPlant,
            demo = body.demo,
            remaining = body.remaining,
            kind = kind,
        )
    }
}
