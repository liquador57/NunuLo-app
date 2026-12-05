package my.ums.nunulo.data.repository

import my.ums.nunulo.data.remote.ReviewContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.ClaimRow
import my.ums.nunulo.data.remote.IdRow
import my.ums.nunulo.data.remote.NameVariantRow
import my.ums.nunulo.data.remote.OwnWaiting
import my.ums.nunulo.data.remote.SightingRow

// Repository layer for the expert review screens: the queues of pending sightings, local names and claims,
// and the decisions on them. Every decision is a database function call, never a direct table write.

/** An expert's decision on a sighting; [value] is the text the database stores. */
enum class ReviewDecision(val value: String) {
    CONFIRMED("confirmed"),
    RETAKE("retake_requested"),
    REJECTED("rejected"),
}

/**
 * Expert verification. Every decision goes through a database function that checks
 * the caller is an expert, blocks self-review and awards points — the app cannot fake it.
 * The review queues also leave out the expert's own submissions (`neq(..., uid())`).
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

    /** How many of the signed-in user's own submissions wait for a decision (the queues leave these out). */
    suspend fun ownWaiting(): Result<OwnWaiting> = runCatching {
        suspend fun count(table: String, statusColumn: String, status: String, ownerColumn: String): Int =
            supabase.from(table).select(Columns.list("id")) {
                filter {
                    eq(statusColumn, status)
                    eq(ownerColumn, uid())
                }
            }.decodeList<IdRow>().size
        OwnWaiting(
            sightings = count("sightings", "status", "pending", "user_id"),
            names = count("name_variants", "status", "pending", "submitted_by"),
            claims = count("community_claims", "label", "unverified", "submitted_by"),
        )
    }

    suspend fun sighting(id: Long): Result<SightingRow> = runCatching {
        supabase.from("sightings").select { filter { eq("id", id) } }.decodeSingle<SightingRow>()
    }

    /**
     * Records the decision. [plantId] is the species the expert confirmed (sent as JSON null when there is none);
     * blank [feedback] is sent as null. [isWild] is the expert's wild-or-cultivated judgment for a confirmation
     * (true puts the sighting on the map); null for a retake or a rejection.
     */
    suspend fun reviewSighting(
        id: Long, decision: ReviewDecision, plantId: Long?, feedback: String?, isWild: Boolean?,
    ): Result<Unit> =
        runCatching {
            supabase.postgrest.rpc("review_sighting", buildJsonObject {
                put("p_sighting_id", id)
                put("p_decision", decision.value)
                put("p_confirmed_plant_id", plantId)
                put("p_feedback", feedback?.trim()?.takeIf { it.isNotEmpty() })
                put("p_is_wild", isWild)
            })
        }

    /**
     * The published records of plant [plantId] compared with sighting [id]: how many there are, the nearest one
     * and the ones to draw on the evidence map. With a null [plantId] the server uses the sighting's own plant.
     */
    suspend fun reviewContext(id: Long, plantId: Long?): Result<ReviewContext> = runCatching {
        supabase.postgrest.rpc("sighting_review_context", buildJsonObject {
            put("p_sighting_id", id)
            put("p_plant_id", plantId)
        }).decodeAs<ReviewContext>()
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

    /** Deletes a submitted local name ("name") or claim ("claim"); experts and admins only. */
    suspend fun deleteCommunityItem(kind: String, id: Long): Result<Unit> = runCatching {
        supabase.postgrest.rpc("delete_community_item", buildJsonObject {
            put("p_kind", kind)
            put("p_id", id)
        })
    }

    /** label: "unverified", "needs_research" or "rejected". Claims are never published as advice. */
    suspend fun labelClaim(id: Long, label: String): Result<Unit> = runCatching {
        supabase.postgrest.rpc("label_claim", buildJsonObject {
            put("p_id", id)
            put("p_label", label)
        })
    }
}
