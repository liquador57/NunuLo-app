package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * DTOs for the signed-in user's account: profile, notifications and gamification (progress, badges, leaderboard).
 * They mirror Supabase tables and RPC results; `@SerialName` maps snake_case columns to camelCase fields.
 */

/** One row of the `profiles` table (display name, role and reputation points). */
@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val role: String,
    @SerialName("reputation_points") val reputationPoints: Int = 0,
    @SerialName("consent_accepted_at") val consentAcceptedAt: String? = null,
)

/** One row of the `notifications` table (in-app inbox; the same events are also sent as push messages). */
@Serializable
data class NotificationRow(
    val id: Long,
    val title: String,
    val message: String,
    @SerialName("is_read") val isRead: Boolean,
    @SerialName("created_at") val createdAt: String,
)

/** The user's points and sighting counts, from the `my_progress` RPC. */
@Serializable
data class ProgressRow(
    @SerialName("reputation_points") val points: Int,
    @SerialName("confirmed_sightings") val confirmed: Long,
    @SerialName("total_sightings") val total: Long,
)

/** One row of the `gamification_badges` table: a badge unlocked at a points threshold. */
@Serializable
data class BadgeRow(
    val id: Long,
    val name: String,
    val description: String? = null,
    @SerialName("points_threshold") val threshold: Int,
)

/** One row of the `user_badges` table: a badge this user has earned, and when. */
@Serializable
data class UserBadgeRow(
    @SerialName("badge_id") val badgeId: Long,
    @SerialName("awarded_at") val awardedAt: String,
)

/** One leaderboard entry from the `leaderboard` RPC (ranked by points). */
@Serializable
data class LeaderRow(
    /** Only filled in for your own row; other people's account ids are not shared. */
    @SerialName("user_id") val userId: String? = null,
    @SerialName("display_name") val displayName: String,
    @SerialName("confirmed_sightings") val confirmed: Long,
    @SerialName("reputation_points") val points: Int,
)
