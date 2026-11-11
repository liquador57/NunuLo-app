package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * DTOs only the admin screens use: the analytics dashboard and the Plant.id credit balance.
 * Top-level fields have defaults so a missing value from the server still decodes instead of failing.
 */

/** Plant.id credit balance, read by the admin-only `plant-id-usage` Edge Function. */
@Serializable
data class PlantIdUsage(
    val configured: Boolean = false,
    val remaining: Int? = null,
    val used: Int? = null,
    val limit: Int? = null,
    @SerialName("can_use") val canUse: Boolean? = null,
)

/** Reply of the `import-gbif` Edge Function: how many herbarium records were fetched, and which plants failed. */
@Serializable
data class GbifImportResult(
    val imported: Int = 0,
    val plants: Int = 0,
    val failed: List<String> = emptyList(),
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
    /** What the identify gate decided, counted per outcome: "identified", "not_plant", "unsure". */
    @SerialName("identify_gate") val identifyGate: Map<String, Int> = emptyMap(),
) {
    /** Hours from submission to expert review; `n` is how many reviewed sightings were measured. */
    @Serializable data class Turnaround(val avg: Double? = null, val median: Double? = null, val n: Int = 0)

    /** How often the expert's decision matched Plant.id's suggestion. */
    @Serializable data class Agreement(val matched: Int = 0, val total: Int = 0)

    /** Number of sightings in one district. */
    @Serializable data class DistrictCount(val district: String, val n: Int)

    /** Number of reviews done by one expert. */
    @Serializable data class ExpertCount(val name: String, val n: Int)
}
