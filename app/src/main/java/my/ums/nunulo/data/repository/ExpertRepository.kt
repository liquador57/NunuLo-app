package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.data.remote.ExpertProfileDto

// Repository layer for expert credentials and library sign-off. Every write is a database function call; the
// `expert_profiles` table cannot be written directly, so the app cannot approve anyone by itself.

/**
 * Applying to be an expert, an admin's decision on an application, and an expert signing off a library entry.
 * The database checks who is calling each function (applicant, admin, or verified expert).
 */
class ExpertRepository(private val supabase: SupabaseClient) {

    /** The signed-in user's own application, or null if they have never applied. */
    suspend fun myApplication(): Result<ExpertProfileDto?> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching null
        supabase.from("expert_profiles").select { filter { eq("user_id", uid) } }.decodeSingleOrNull<ExpertProfileDto>()
    }

    /** Sends (or re-sends after a rejection) the signed-in user's application. It goes to "pending". */
    suspend fun submit(form: ExpertForm): Result<Unit> = runCatching {
        supabase.postgrest.rpc("submit_expert_application", buildJsonObject {
            put("p_title", form.title.trim())
            put("p_full_name", form.fullName.trim())
            put("p_qualification", form.qualification.trim())
            put("p_affiliation", form.affiliation.trim())
            put("p_specialty", form.specialty.trim())
            put("p_evidence", form.evidence.trim())
        })
    }

    /** Admins only: every application, newest first. */
    suspend fun applications(): Result<List<ExpertProfileDto>> = runCatching {
        supabase.from("expert_profiles").select { order("applied_at", Order.DESCENDING) }.decodeList<ExpertProfileDto>()
    }

    /**
     * Admins only: enters an expert's details for them (with their agreement). The result is still a pending
     * application that has to be approved with a note. [isDemo] marks a placeholder account.
     */
    suspend fun enterForUser(userId: String, form: ExpertForm, isDemo: Boolean): Result<Unit> = runCatching {
        supabase.postgrest.rpc("admin_enter_expert", buildJsonObject {
            put("p_user", userId)
            put("p_title", form.title.trim())
            put("p_full_name", form.fullName.trim())
            put("p_qualification", form.qualification.trim())
            put("p_affiliation", form.affiliation.trim())
            put("p_specialty", form.specialty.trim())
            put("p_evidence", form.evidence.trim())
            put("p_is_demo", isDemo)
        })
    }

    /** Admins only: approve or reject. [note] says how the credentials were checked and is required. */
    suspend fun decide(userId: String, approve: Boolean, note: String): Result<Unit> = runCatching {
        supabase.postgrest.rpc("decide_expert_application", buildJsonObject {
            put("p_user", userId)
            put("p_approve", approve)
            put("p_note", note.trim())
        })
    }

    /** Verified experts only: records their name and today's date on a library entry. */
    suspend fun signOffPlant(plantId: Long, note: String?): Result<Unit> = runCatching {
        supabase.postgrest.rpc("sign_off_plant", buildJsonObject {
            put("p_plant_id", plantId)
            put("p_note", note?.trim()?.takeIf { it.isNotEmpty() })
        })
    }
}
