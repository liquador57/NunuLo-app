package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * DTOs for community sightings and what is attached to them: expert reviews, suggested local names and community
 * claims, plus the public map and the research export. They mirror Supabase tables and RPC results.
 *
 * Insert DTOs (NewSighting, NewNameVariant, NewClaim) have NO default values on purpose: kotlinx.serialization skips
 * any field whose value equals its default, so without defaults every field (including nulls) is sent explicitly.
 */

/** One row of the `sightings` table (a user's photo + location, with its review status). */
@Serializable
data class SightingRow(
    val id: Long,
    @SerialName("user_id") val userId: String,
    @SerialName("plant_id") val plantId: Long? = null,
    val latitude: Double,
    val longitude: Double,
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("blur_location") val blurLocation: Boolean = false,
    @SerialName("image_path") val imagePath: String,
    @SerialName("api_species") val apiSpecies: String? = null,
    @SerialName("api_confidence") val apiConfidence: Double? = null,
    val status: String,
    @SerialName("created_at") val createdAt: String,
)

/** Body sent to insert a row in `sightings` (`user_id`, `status` and `created_at` are not sent). No defaults. */
@Serializable
data class NewSighting(
    @SerialName("plant_id") val plantId: Long?,
    val latitude: Double,
    val longitude: Double,
    @SerialName("location_name") val locationName: String?,
    @SerialName("blur_location") val blurLocation: Boolean,
    @SerialName("image_path") val imagePath: String,
    @SerialName("api_species") val apiSpecies: String?,
    @SerialName("api_confidence") val apiConfidence: Double?,
)

/** One row of the `expert_reviews` table (an expert's decision and feedback on a sighting). */
@Serializable
data class ReviewRow(
    @SerialName("sighting_id") val sightingId: Long,
    val decision: String,
    val feedback: String? = null,
    @SerialName("created_at") val createdAt: String,
)

/** One row of the `name_variants` table: a local name suggested by a user, waiting for or past expert review. */
@Serializable
data class NameVariantRow(
    val id: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("local_name") val localName: String,
    val district: String? = null,
    @SerialName("source_person") val sourcePerson: String? = null,
    @SerialName("consent_given") val consentGiven: Boolean = false,
    val status: String,
    @SerialName("created_at") val createdAt: String,
)

/** Body sent to insert a row in `name_variants`. No defaults: see file header. */
@Serializable
data class NewNameVariant(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("local_name") val localName: String,
    val district: String?,
    @SerialName("source_person") val sourcePerson: String?,
    @SerialName("consent_given") val consentGiven: Boolean,
)

/** One row of the `community_claims` table: a traditional-use claim, labelled by an expert. */
@Serializable
data class ClaimRow(
    val id: Long,
    @SerialName("plant_id") val plantId: Long? = null,
    @SerialName("claim_text") val claimText: String,
    @SerialName("source_person") val sourcePerson: String? = null,
    @SerialName("consent_given") val consentGiven: Boolean = false,
    val label: String,
    @SerialName("created_at") val createdAt: String,
)

/** Body sent to insert a row in `community_claims`. No defaults: see file header. */
@Serializable
data class NewClaim(
    @SerialName("plant_id") val plantId: Long?,
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("claim_text") val claimText: String,
    @SerialName("source_person") val sourcePerson: String?,
    @SerialName("consent_given") val consentGiven: Boolean,
)

/** A confirmed sighting for the map, from the `public_sightings` RPC (location already blurred on the server). */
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

/** One confirmed sighting for the researcher CSV export, from the `export_confirmed_sightings` RPC. */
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
