package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.BadgeRow
import my.ums.nunulo.data.remote.LeaderRow
import my.ums.nunulo.data.remote.ProgressRow
import my.ums.nunulo.data.remote.UserBadgeRow

// Repository layer for the Progress screen (gamification): the user's points, all badges, the badges they
// earned, and the top-10 leaderboard, loaded together from Supabase.

private const val LEADERBOARD_SIZE = 10

/** Everything the Progress screen shows, loaded in one go. */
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
    suspend fun load(): Result<Progress> = runCatching { coroutineScope {
        // The four reads are independent, so they run at the same time instead of one after another.
        // If the function returns no row, show zero points instead of failing.
        val stats = async {
            supabase.postgrest.rpc("my_progress").decodeList<ProgressRow>().firstOrNull() ?: ProgressRow(0, 0, 0)
        }
        val badges = async {
            supabase.from("gamification_badges").select { order("points_threshold", Order.ASCENDING) }
                .decodeList<BadgeRow>()
        }
        val earned = async {
            supabase.from("user_badges").select().decodeList<UserBadgeRow>().associate { it.badgeId to it.awardedAt }
        }
        val leaders = async {
            supabase.postgrest.rpc("leaderboard", buildJsonObject { put("p_limit", LEADERBOARD_SIZE) })
                .decodeList<LeaderRow>()
        }
        Progress(stats.await(), badges.await(), earned.await(), leaders.await(), supabase.auth.currentUserOrNull()?.id)
    } }
}
