package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Rows returned by the map, progress, leaderboard and export functions. */

@Serializable
data class PublicSighting(
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("local_name") val localName: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("is_blurred") val isBlurred: Boolean,
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("confirmed_at") val confirmedAt: String,
)

@Serializable
data class ProgressRow(
    @SerialName("reputation_points") val points: Int,
    @SerialName("confirmed_sightings") val confirmed: Long,
    @SerialName("total_sightings") val total: Long,
)

@Serializable
data class BadgeRow(
    val id: Long,
    val name: String,
    val description: String? = null,
    @SerialName("points_threshold") val threshold: Int,
)

@Serializable
data class UserBadgeRow(
    @SerialName("badge_id") val badgeId: Long,
    @SerialName("awarded_at") val awardedAt: String,
)

@Serializable
data class LeaderRow(
    /** Only filled in for your own row; other people's account ids are not shared. */
    @SerialName("user_id") val userId: String? = null,
    @SerialName("display_name") val displayName: String,
    @SerialName("confirmed_sightings") val confirmed: Long,
    @SerialName("reputation_points") val points: Int,
)

@Serializable
data class ExportRow(
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("scientific_name") val scientificName: String,
    @SerialName("local_name") val localName: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("is_blurred") val isBlurred: Boolean,
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("api_confidence") val apiConfidence: Double? = null,
    @SerialName("confirmed_at") val confirmedAt: String,
)

@Serializable
data class NewCitation(
    val author: String,
    val year: Int,
    val title: String,
    @SerialName("journal_or_doi") val journalOrDoi: String?,
)

@Serializable
data class NewPlantCitation(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("citation_id") val citationId: Long,
    val page: String?,
)

/** Plant.id credit balance, read by the admin-only `plant-id-usage` function. */
@Serializable
data class PlantIdUsage(
    val configured: Boolean = false,
    val remaining: Int? = null,
    val used: Int? = null,
    val limit: Int? = null,
    @SerialName("can_use") val canUse: Boolean? = null,
)

/** Admin analytics from the `admin_analytics` RPC (counts, review turnaround, AI-vs-expert agreement). */
@Serializable
data class AnalyticsDto(
    @SerialName("by_status") val byStatus: Map<String, Int> = emptyMap(),
    val queue: Map<String, Int> = emptyMap(),
    @SerialName("turnaround_hours") val turnaround: Turnaround = Turnaround(),
    @SerialName("ai_agreement") val aiAgreement: Agreement = Agreement(),
    @SerialName("confirmed_outside_library") val confirmedOutsideLibrary: Int = 0,
    @SerialName("by_district") val byDistrict: List<DistrictCount> = emptyList(),
    @SerialName("active_contributors_30d") val activeContributors: Int = 0,
    @SerialName("reviews_per_expert") val reviewsPerExpert: List<ExpertCount> = emptyList(),
    val library: Map<String, Int> = emptyMap(),
) {
    @Serializable data class Turnaround(val avg: Double? = null, val median: Double? = null, val n: Int = 0)
    @Serializable data class Agreement(val matched: Int = 0, val total: Int = 0)
    @Serializable data class DistrictCount(val district: String, val n: Int)
    @Serializable data class ExpertCount(val name: String, val n: Int)
}
