package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

/** Plant.id v3 identification endpoint (Kindwise). */
interface PlantIdService {
    @POST("api/v3/identification")
    suspend fun identify(
        @Header("Api-Key") apiKey: String,
        @Body body: IdentifyRequest,
    ): IdentifyResponse

    companion object {
        fun create(): PlantIdService {
            val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl("https://plant.id/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(PlantIdService::class.java)
        }
    }
}

@Serializable
data class IdentifyRequest(
    val images: List<String>,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("similar_images") val similarImages: Boolean = false,
)

@Serializable
data class IdentifyResponse(val result: IdentifyResult? = null)

@Serializable
data class IdentifyResult(
    @SerialName("is_plant") val isPlant: PlantProbability? = null,
    val classification: Classification? = null,
)

@Serializable
data class PlantProbability(val probability: Double = 0.0)

@Serializable
data class Classification(val suggestions: List<Suggestion> = emptyList())

@Serializable
data class Suggestion(val name: String, val probability: Double)
