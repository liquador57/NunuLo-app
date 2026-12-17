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
/** How many of the signed-in user's own submissions are waiting. Nobody can review their own, so another expert must. */
data class OwnWaiting(val sightings: Int = 0, val names: Int = 0, val claims: Int = 0)

/** Just the id of a row, for counting rows or reading the id of a new one. */
@Serializable
data class IdRow(val id: Long)

@Serializable
data class SightingRow(
    val id: Long,
    @SerialName("user_id") val userId: String,
    @SerialName("plant_id") val plantId: Long? = null,
    /** Null when the sighting has no captured location (gallery photo, no GPS fix, or sent by an older app). */
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("blur_location") val blurLocation: Boolean = false,
    @SerialName("image_path") val imagePath: String,
    @SerialName("api_species") val apiSpecies: String? = null,
    @SerialName("api_confidence") val apiConfidence: Double? = null,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    // --- Capture evidence and the expert's decision (version 2.0.0); all null for older sightings ---
    /** "camera" or "gallery". */
    @SerialName("photo_source") val photoSource: String? = null,
    /** "gps_at_capture" or "none". */
    @SerialName("location_source") val locationSource: String? = null,
    @SerialName("gps_accuracy_m") val gpsAccuracyM: Double? = null,
    @SerialName("captured_at") val capturedAt: String? = null,
    @SerialName("is_mock_location") val isMockLocation: Boolean? = null,
    /** The user's answer to "Where is it growing?". */
    val habitat: String? = null,
    /** The second, wider photo of the surroundings. */
    @SerialName("context_image_path") val contextImagePath: String? = null,
    /** The expert's decision on a confirmed sighting: true = wild (mapped), false = cultivated (not mapped). */
    @SerialName("is_wild") val isWild: Boolean? = null,
)

/** Body sent to insert a row in `sightings` (`user_id`, `status` and `created_at` are not sent). No defaults. */
@Serializable
data class NewSighting(
    @SerialName("plant_id") val plantId: Long?,
    val latitude: Double?,
    val longitude: Double?,
    @SerialName("location_name") val locationName: String?,
    @SerialName("blur_location") val blurLocation: Boolean,
    @SerialName("image_path") val imagePath: String,
    @SerialName("api_species") val apiSpecies: String?,
    @SerialName("api_confidence") val apiConfidence: Double?,
    @SerialName("photo_source") val photoSource: String?,
    @SerialName("location_source") val locationSource: String?,
    @SerialName("gps_accuracy_m") val gpsAccuracyM: Double?,
    @SerialName("captured_at") val capturedAt: String?,
    @SerialName("is_mock_location") val isMockLocation: Boolean?,
    val habitat: String?,
    @SerialName("context_image_path") val contextImagePath: String?,
)

/** One row of the `expert_reviews` table (an expert's decision and feedback on a sighting). */
@Serializable
data class ReviewRow(
    @SerialName("sighting_id") val sightingId: Long,
    val decision: String,
    val feedback: String? = null,
    @SerialName("created_at") val createdAt: String,
    /** The reviewing expert's byline; only filled by the server function `my_sighting_reviews`. */
    @SerialName("reviewed_by") val reviewedBy: String? = null,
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
    /** Who confirmed it, as shown to users (e.g. "Dr Jane Doe, UMS"). */
    @SerialName("confirmed_by") val confirmedBy: String? = null,
    /** Only from `public_reported_sightings`: whether the expert judged it wild (true) or planted (false). */
    @SerialName("is_wild") val isWild: Boolean? = null,
    /**
     * True for the "Reported" layer: the place was reported by the photographer, not measured by GPS.
     * Not sent by the server; set by [my.ums.nunulo.data.repository.MapRepository.reportedSightings].
     */
    val reported: Boolean = false,
)

/** One confirmed sighting for the researcher CSV export, from the `export_confirmed_sightings` RPC. */
@Serializable
data class ExportRow(
    @SerialName("sighting_id") val sightingId: Long,
    @SerialName("scientific_name") val scientificName: String,
    @SerialName("local_name") val localName: String,
    /** Null for a confirmed sighting with no captured location. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("is_blurred") val isBlurred: Boolean,
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("api_confidence") val apiConfidence: Double? = null,
    /** true = growing wild (on the map), false = cultivated (not mapped). */
    @SerialName("is_wild") val isWild: Boolean? = null,
    @SerialName("location_source") val locationSource: String? = null,
    @SerialName("gps_accuracy_m") val gpsAccuracyM: Double? = null,
    @SerialName("confirmed_by") val confirmedBy: String? = null,
    @SerialName("confirmed_at") val confirmedAt: String,
)

/** One published record near a sighting, for the expert's evidence map. */
@Serializable
data class NearbyRecord(val latitude: Double, val longitude: Double, val label: String = "")

/**
 * What the server function `sighting_review_context` returns: the published records of a species compared with
 * one sighting. [nearestDistanceM] is null when the species has no record or the sighting has no location.
 */
@Serializable
data class ReviewContext(
    @SerialName("record_count") val recordCount: Int = 0,
    @SerialName("nearest_distance_m") val nearestDistanceM: Double? = null,
    @SerialName("nearest_label") val nearestLabel: String? = null,
    @SerialName("nearest_year") val nearestYear: Int? = null,
    val nearby: List<NearbyRecord> = emptyList(),
)
