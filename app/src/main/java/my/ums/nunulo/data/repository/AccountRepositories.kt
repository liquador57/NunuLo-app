package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.NewLookAlike
import my.ums.nunulo.data.remote.NotificationRow
import my.ums.nunulo.data.remote.PlantUpsert
import my.ums.nunulo.data.remote.ProfileDto

/** In-app notifications written by the database when an expert reviews a sighting. */
class NotificationRepository(private val supabase: SupabaseClient) {
    suspend fun list(): Result<List<NotificationRow>> = runCatching {
        supabase.from("notifications").select { order("created_at", Order.DESCENDING) }.decodeList<NotificationRow>()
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

    suspend fun addLookAlike(item: NewLookAlike): Result<Unit> = runCatching {
        supabase.from("look_alikes").insert(item)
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
