package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.BadgeRow
import my.ums.nunulo.data.remote.LeaderRow
import my.ums.nunulo.data.remote.ProgressRow
import my.ums.nunulo.data.remote.PublicSighting
import my.ums.nunulo.data.remote.UserBadgeRow

/**
 * Confirmed sightings for the public map. The database blurs locations the
 * contributor asked to hide and leaves out sensitive species entirely.
 */
class MapRepository(private val supabase: SupabaseClient) {
    suspend fun confirmedSightings(plantId: Long? = null): Result<List<PublicSighting>> = runCatching {
        supabase.postgrest.rpc("public_sightings", buildJsonObject { put("p_plant_id", plantId) })
            .decodeList<PublicSighting>()
    }
}

data class Progress(
    val stats: ProgressRow,
    val badges: List<BadgeRow>,
    /** Badge id -> date earned. */
    val earned: Map<Long, String>,
    val leaders: List<LeaderRow>,
    val myUserId: String?,
)

/** Points, badges and the leaderboard. Points are only ever changed by the database. */
class ProgressRepository(private val supabase: SupabaseClient) {
    suspend fun load(): Result<Progress> = runCatching {
        val stats = supabase.postgrest.rpc("my_progress").decodeList<ProgressRow>().firstOrNull()
            ?: ProgressRow(0, 0, 0)
        val badges = supabase.from("gamification_badges").select { order("points_threshold", Order.ASCENDING) }
            .decodeList<BadgeRow>()
        val earned = supabase.from("user_badges").select().decodeList<UserBadgeRow>()
            .associate { it.badgeId to it.awardedAt }
        val leaders = supabase.postgrest.rpc("leaderboard", buildJsonObject { put("p_limit", 10) })
            .decodeList<LeaderRow>()
        Progress(stats, badges, earned, leaders, supabase.auth.currentUserOrNull()?.id)
    }
}
