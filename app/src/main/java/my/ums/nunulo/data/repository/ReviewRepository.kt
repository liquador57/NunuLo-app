package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.ClaimRow
import my.ums.nunulo.data.remote.NameVariantRow
import my.ums.nunulo.data.remote.SightingRow

enum class ReviewDecision(val value: String) {
    CONFIRMED("confirmed"),
    RETAKE("retake_requested"),
    REJECTED("rejected"),
}

/**
 * Expert verification. Every decision goes through a database function that checks
 * the caller is an expert, blocks self-review and awards points — the app cannot fake it.
 */
class ReviewRepository(private val supabase: SupabaseClient) {

    private fun uid() = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")

    suspend fun pendingSightings(): Result<List<SightingRow>> = runCatching {
        supabase.from("sightings").select {
            filter {
                eq("status", "pending")
                neq("user_id", uid())
            }
            order("created_at", Order.ASCENDING)
        }.decodeList<SightingRow>()
    }

    suspend fun sighting(id: Long): Result<SightingRow> = runCatching {
        supabase.from("sightings").select { filter { eq("id", id) } }.decodeSingle<SightingRow>()
    }

    suspend fun reviewSighting(id: Long, decision: ReviewDecision, plantId: Long?, feedback: String?): Result<Unit> = runCatching {
        supabase.postgrest.rpc("review_sighting", buildJsonObject {
            put("p_sighting_id", id)
            put("p_decision", decision.value)
            if (plantId != null) put("p_confirmed_plant_id", plantId) else put("p_confirmed_plant_id", JsonNull)
            put("p_feedback", feedback?.trim()?.takeIf { it.isNotEmpty() })
        })
    }

    suspend fun pendingNames(): Result<List<NameVariantRow>> = runCatching {
        supabase.from("name_variants").select {
            filter {
                eq("status", "pending")
                neq("submitted_by", uid())
            }
            order("created_at", Order.ASCENDING)
        }.decodeList<NameVariantRow>()
    }

    suspend fun reviewName(id: Long, approve: Boolean): Result<Unit> = runCatching {
        supabase.postgrest.rpc("review_name_variant", buildJsonObject {
            put("p_id", id)
            put("p_status", if (approve) "approved" else "rejected")
        })
    }

    suspend fun unlabelledClaims(): Result<List<ClaimRow>> = runCatching {
        supabase.from("community_claims").select {
            filter {
                eq("label", "unverified")
                neq("submitted_by", uid())
            }
            order("created_at", Order.ASCENDING)
        }.decodeList<ClaimRow>()
    }

    /** label: "unverified", "needs_research" or "rejected". Claims are never published as advice. */
    /** Deletes a submitted local name ("name") or claim ("claim"); experts and admins only. */
    suspend fun deleteCommunityItem(kind: String, id: Long): Result<Unit> = runCatching {
        supabase.postgrest.rpc("delete_community_item", buildJsonObject {
            put("p_kind", kind)
            put("p_id", id)
        })
    }

    suspend fun labelClaim(id: Long, label: String): Result<Unit> = runCatching {
        supabase.postgrest.rpc("label_claim", buildJsonObject {
            put("p_id", id)
            put("p_label", label)
        })
    }
}
