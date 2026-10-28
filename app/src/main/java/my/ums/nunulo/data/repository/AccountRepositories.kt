package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.ExportRow
import my.ums.nunulo.data.remote.LookAlikeDto
import my.ums.nunulo.data.remote.NewCitation
import my.ums.nunulo.data.remote.NewLookAlike
import my.ums.nunulo.data.remote.NewPlantCitation
import my.ums.nunulo.data.remote.PlantCitationDto
import my.ums.nunulo.data.remote.PlantIdUsage
import my.ums.nunulo.data.remote.NotificationRow
import my.ums.nunulo.data.remote.PlantUpsert
import my.ums.nunulo.data.remote.ProfileDto

/** In-app notifications written by the database when an expert reviews a sighting. */
class NotificationRepository(private val supabase: SupabaseClient) {
    suspend fun list(): Result<List<NotificationRow>> = runCatching {
        supabase.from("notifications").select { order("created_at", Order.DESCENDING) }.decodeList<NotificationRow>()
    }

    /** Unread notifications for the badge (row-level security limits it to the signed-in user). */
    suspend fun unreadCount(): Result<Int> = runCatching {
        supabase.from("notifications").select { filter { eq("is_read", false) } }.decodeList<NotificationRow>().size
    }

    suspend fun delete(id: Long): Result<Unit> = runCatching {
        supabase.from("notifications").delete { filter { eq("id", id) } }
    }

    suspend fun clearAll(): Result<Unit> = runCatching {
        // Row-level security limits this to the signed-in user's own notifications.
        supabase.from("notifications").delete { filter { gt("id", 0) } }
    }

    suspend fun markAllRead(): Result<Unit> = runCatching {
        supabase.from("notifications").update({ set("is_read", true) }) { filter { eq("is_read", false) } }
    }
}

/** Admin-only actions; the database rejects them for anyone else. */
class AdminRepository(private val supabase: SupabaseClient) {

    suspend fun savePlant(id: Long?, plant: PlantUpsert): Result<Unit> = runCatching {
        if (id == null) supabase.from("verified_plants").insert(plant)
        else supabase.from("verified_plants").update(plant) { filter { eq("id", id) } }
    }

    /** Refused by the database if the plant has sightings, claims or reviews. */
    suspend fun deletePlant(id: Long): Result<Unit> = runCatching {
        supabase.postgrest.rpc("delete_plant", buildJsonObject { put("p_id", id) })
    }

    suspend fun addLookAlike(item: NewLookAlike): Result<Unit> = runCatching {
        supabase.from("look_alikes").insert(item)
    }

    suspend fun lookAlikes(plantId: Long): Result<List<LookAlikeDto>> = runCatching {
        supabase.from("look_alikes").select { filter { eq("plant_id", plantId) } }.decodeList<LookAlikeDto>()
    }

    suspend fun updateLookAlike(id: Long, item: NewLookAlike): Result<Unit> = runCatching {
        supabase.from("look_alikes").update(item) { filter { eq("id", id) } }
    }

    suspend fun deleteLookAlike(id: Long): Result<Unit> = runCatching {
        supabase.from("look_alikes").delete { filter { eq("id", id) } }
    }

    suspend fun citations(): Result<List<CitationDto>> = runCatching {
        supabase.from("source_citations").select { order("author", Order.ASCENDING) }.decodeList<CitationDto>()
    }

    suspend fun updateCitation(id: Long, c: NewCitation): Result<Unit> = runCatching {
        supabase.from("source_citations").update(c) { filter { eq("id", id) } }
    }

    /** Refused by the database if a real plant would be left without a source. */
    suspend fun deleteCitation(id: Long): Result<Unit> = runCatching {
        supabase.postgrest.rpc("delete_citation", buildJsonObject { put("p_id", id) })
    }

    /** The plant's linked sources: citation id → page. */
    suspend fun linkedCitations(plantId: Long): Result<Map<Long, String?>> = runCatching {
        supabase.from("plant_citations").select { filter { eq("plant_id", plantId) } }
            .decodeList<PlantCitationDto>().associate { it.citationId to it.page }
    }

    suspend fun addCitation(citation: NewCitation): Result<CitationDto> = runCatching {
        supabase.from("source_citations").insert(citation) { select() }.decodeSingle<CitationDto>()
    }

    /** Makes the plant's citation links exactly [pages] (citation id → page). */
    suspend fun setPlantCitations(plantId: Long, pages: Map<Long, String?>): Result<Unit> = runCatching {
        val current = linkedCitations(plantId).getOrThrow()
        val removed = current.keys - pages.keys
        if (removed.isNotEmpty()) supabase.from("plant_citations").delete {
            filter { eq("plant_id", plantId); isIn("citation_id", removed.toList()) }
        }
        val added = pages.keys - current.keys
        if (added.isNotEmpty()) supabase.from("plant_citations").insert(added.map { NewPlantCitation(plantId, it, pages[it]) })
        (pages.keys intersect current.keys).filter { pages[it] != current[it] }.forEach { id ->
            supabase.from("plant_citations").update({ set("page", pages[id]) }) {
                filter { eq("plant_id", plantId); eq("citation_id", id) }
            }
        }
    }

    /** Confirmed sightings for researchers; blurred points stay blurred in the export. */
    suspend fun exportConfirmed(): Result<List<ExportRow>> = runCatching {
        supabase.postgrest.rpc("export_confirmed_sightings").decodeList<ExportRow>()
    }

    /** Plant.id credits left on the project's key (the key itself never leaves the server). */
    suspend fun plantIdUsage(): Result<PlantIdUsage> = runCatching {
        val body = supabase.functions.invoke("plant-id-usage").body<String>()
        kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<PlantIdUsage>(body)
    }

    suspend fun analytics(): Result<my.ums.nunulo.data.remote.AnalyticsDto> = runCatching {
        supabase.postgrest.rpc("admin_analytics").decodeAs<my.ums.nunulo.data.remote.AnalyticsDto>()
    }

    suspend fun users(): Result<List<ProfileDto>> = runCatching {
        supabase.from("profiles").select { order("created_at", Order.DESCENDING) }.decodeList<ProfileDto>()
    }

    suspend fun setRole(userId: String, role: String): Result<Unit> = runCatching {
        supabase.postgrest.rpc("set_user_role", buildJsonObject {
            put("p_user", userId)
            put("p_role", role)
        })
    }
}
