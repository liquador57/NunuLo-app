package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.ktor.client.call.body
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.AnalyticsDto
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.ExportRow
import my.ums.nunulo.data.remote.GbifImportResult
import my.ums.nunulo.data.remote.IdRow
import my.ums.nunulo.data.remote.LookAlikeDto
import my.ums.nunulo.data.remote.NewCitation
import my.ums.nunulo.data.remote.NewLookAlike
import my.ums.nunulo.data.remote.NewPlantCitation
import my.ums.nunulo.data.remote.PlantCitationDto
import my.ums.nunulo.data.remote.PlantIdUsage
import my.ums.nunulo.data.remote.PlantUpsert
import my.ums.nunulo.data.remote.ProfileDto

// Repository layer for the admin screens: editing the verified plant library and its sources, user roles,
// analytics and the research export. All calls go straight to Supabase (no local copy).

/**
 * Admin-only actions; the database rejects them for anyone else. The app only hides the admin screens from
 * other roles, so the real protection is row-level security and the checks inside the database functions.
 */
class AdminRepository(private val supabase: SupabaseClient) {

    /** Lenient parser for the Edge Function reply: extra fields added on the server must not break the app. */
    private val json = Json { ignoreUnknownKeys = true }

    /** Inserts a new plant when [id] is null, otherwise updates that plant. Returns the plant's id. */
    suspend fun savePlant(id: Long?, plant: PlantUpsert): Result<Long> = runCatching {
        if (id == null) {
            supabase.from("verified_plants").insert(plant) { select(Columns.list("id")) }.decodeSingle<IdRow>().id
        } else {
            supabase.from("verified_plants").update(plant) { filter { eq("id", id) } }
            id
        }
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

    /**
     * Makes the plant's citation links exactly [pages] (citation id → page). Instead of deleting and re-inserting
     * everything, it compares with what is stored and sends only the differences: removed links are deleted,
     * new links inserted, and links whose page changed are updated.
     */
    suspend fun setPlantCitations(plantId: Long, pages: Map<Long, String?>): Result<Unit> = runCatching {
        val current = linkedCitations(plantId).getOrThrow()

        val removed = current.keys - pages.keys
        if (removed.isNotEmpty()) {
            supabase.from("plant_citations").delete {
                filter { eq("plant_id", plantId); isIn("citation_id", removed.toList()) }
            }
        }

        val added = pages.keys - current.keys
        if (added.isNotEmpty()) {
            supabase.from("plant_citations").insert(added.map { NewPlantCitation(plantId, it, pages[it]) })
        }

        val pageChanged = (pages.keys intersect current.keys).filter { pages[it] != current[it] }
        for (citationId in pageChanged) {
            supabase.from("plant_citations").update({ set("page", pages[citationId]) }) {
                filter { eq("plant_id", plantId); eq("citation_id", citationId) }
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
        json.decodeFromString<PlantIdUsage>(body)
    }

    /**
     * Fetches herbarium specimen records from GBIF into the map's "published records" (admins only; the
     * server does the fetching and writing). [plantId] null means every plant. Safe to run again.
     */
    suspend fun importGbif(plantId: Long? = null): Result<GbifImportResult> = runCatching {
        val body = supabase.functions.invoke("import-gbif", buildJsonObject { put("plant_id", plantId) }).body<String>()
        json.decodeFromString<GbifImportResult>(body)
    }

    suspend fun analytics(): Result<AnalyticsDto> = runCatching {
        supabase.postgrest.rpc("admin_analytics").decodeAs<AnalyticsDto>()
    }

    suspend fun users(): Result<List<ProfileDto>> = runCatching {
        supabase.from("profiles").select { order("created_at", Order.DESCENDING) }.decodeList<ProfileDto>()
    }

    /** Changes a user's role through a database function that checks the caller is an admin. */
    suspend fun setRole(userId: String, role: String): Result<Unit> = runCatching {
        supabase.postgrest.rpc("set_user_role", buildJsonObject {
            put("p_user", userId)
            put("p_role", role)
        })
    }
}
