package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.PublicSighting

// Repository layer for the public sightings map: one call to the `public_sightings` database function.

/**
 * Confirmed sightings for the public map. The database blurs locations the
 * contributor asked to hide and leaves out sensitive species entirely.
 */
class MapRepository(private val supabase: SupabaseClient) {
    /** All confirmed sightings, or only those of [plantId]; a null id is sent as JSON null, meaning "every plant". */
    suspend fun confirmedSightings(plantId: Long? = null): Result<List<PublicSighting>> = runCatching {
        supabase.postgrest.rpc("public_sightings", buildJsonObject { put("p_plant_id", plantId) })
            .decodeList<PublicSighting>()
    }
}
