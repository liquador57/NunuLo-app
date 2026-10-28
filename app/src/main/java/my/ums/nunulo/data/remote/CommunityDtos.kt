package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Rows for community data. Insert DTOs have no default values on purpose:
 * kotlinx.serialization skips fields equal to their default, so every field is sent explicitly.
 */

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

@Serializable
data class ReviewRow(
    @SerialName("sighting_id") val sightingId: Long,
    val decision: String,
    val feedback: String? = null,
    @SerialName("created_at") val createdAt: String,
)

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

@Serializable
data class NewNameVariant(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("local_name") val localName: String,
    val district: String?,
    @SerialName("source_person") val sourcePerson: String?,
    @SerialName("consent_given") val consentGiven: Boolean,
)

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

@Serializable
data class NewClaim(
    @SerialName("plant_id") val plantId: Long?,
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("claim_text") val claimText: String,
    @SerialName("source_person") val sourcePerson: String?,
    @SerialName("consent_given") val consentGiven: Boolean,
)

@Serializable
data class NotificationRow(
    val id: Long,
    val title: String,
    val message: String,
    @SerialName("is_read") val isRead: Boolean,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class PlantUpsert(
    @SerialName("scientific_name") val scientificName: String,
    @SerialName("local_name") val localName: String,
    @SerialName("common_name") val commonName: String?,
    val family: String?,
    val category: String,
    @SerialName("part_used") val partUsed: String?,
    val preparation: String?,
    @SerialName("illness_treated") val illnessTreated: String?,
    val warnings: String?,
    @SerialName("is_sensitive") val isSensitive: Boolean,
    @SerialName("is_sample") val isSample: Boolean,
    // No defaults: the serializer skips default values, and a cleared field must still be sent as null.
    @SerialName("primary_image_url") val primaryImageUrl: String?,
    @SerialName("image_credit") val imageCredit: String?,
    val synonyms: String?,
    @SerialName("ailment_tags") val ailmentTags: String?,
)

@Serializable
data class NewLookAlike(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("look_alike_name") val name: String,
    @SerialName("is_toxic") val isToxic: Boolean,
    @SerialName("distinguishing_feature") val feature: String?,
)
