package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Rows as they come from the Supabase (Postgres) tables. */

@Serializable
data class PlantDto(
    val id: Long,
    @SerialName("scientific_name") val scientificName: String,
    @SerialName("local_name") val localName: String,
    @SerialName("common_name") val commonName: String? = null,
    val family: String? = null,
    val category: String = "Herb",
    @SerialName("part_used") val partUsed: String? = null,
    val preparation: String? = null,
    @SerialName("illness_treated") val illnessTreated: String? = null,
    val warnings: String? = null,
    @SerialName("primary_image_url") val primaryImageUrl: String? = null,
    @SerialName("image_credit") val imageCredit: String? = null,
    val synonyms: String? = null,
    @SerialName("ailment_tags") val ailmentTags: String? = null,
    @SerialName("is_sensitive") val isSensitive: Boolean = false,
    @SerialName("is_sample") val isSample: Boolean = false,
)

@Serializable
data class CitationDto(
    val id: Long,
    val author: String,
    val year: Int,
    val title: String,
    @SerialName("journal_or_doi") val journalOrDoi: String? = null,
)

@Serializable
data class PlantCitationDto(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("citation_id") val citationId: Long,
    val page: String? = null,
)

@Serializable
data class LookAlikeDto(
    val id: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("look_alike_name") val name: String,
    @SerialName("is_toxic") val isToxic: Boolean = false,
    @SerialName("distinguishing_feature") val feature: String? = null,
)

@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val role: String,
    @SerialName("reputation_points") val reputationPoints: Int = 0,
    @SerialName("consent_accepted_at") val consentAcceptedAt: String? = null,
)

/** An approved local name from the `public_name_variants` RPC. */
@Serializable
data class PublicNameDto(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("local_name") val localName: String,
    val district: String? = null,
    @SerialName("source_person") val sourcePerson: String? = null,
)
