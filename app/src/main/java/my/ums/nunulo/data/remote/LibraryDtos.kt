package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Data transfer objects (DTOs) for the verified plant library: plants, look-alikes, citations and approved local
 * names. They mirror Supabase (Postgres) rows; repositories turn them into Room entities for the offline library.
 *
 * `@SerialName` maps the database's snake_case column to a camelCase Kotlin field.
 *
 * Insert/update DTOs (PlantUpsert, NewLookAlike, NewCitation, NewPlantCitation) have NO default values on purpose:
 * kotlinx.serialization skips any field whose value equals its default, so a field the user cleared to null would
 * silently not be sent. Without defaults every field is always sent explicitly.
 */

/** One row of the `verified_plants` table (read side). */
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
    /** How far down the photo the plant sits (0 top – 1 bottom), so crops keep it in view; null = centre. */
    @SerialName("image_focus_y") val imageFocusY: Float? = null,
)

/** Body sent to insert or update a row in `verified_plants` (admin plant editor). No defaults: see file header. */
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
    // The one field with a default, on purpose: left out when empty, so saving still works on a database that does
    // not have the column yet (supabase/migrations/iteration7_image_focus.sql). The cost: emptying the field does not
    // clear a focus already saved; type 0.5 for the centre instead.
    @SerialName("image_focus_y") val imageFocusY: Float? = null,
)

/** One row of the `look_alikes` table: a plant that can be confused with a library plant. */
@Serializable
data class LookAlikeDto(
    val id: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("look_alike_name") val name: String,
    @SerialName("is_toxic") val isToxic: Boolean = false,
    @SerialName("distinguishing_feature") val feature: String? = null,
)

/** Body sent to insert or update a row in `look_alikes`. No defaults: see file header. */
@Serializable
data class NewLookAlike(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("look_alike_name") val name: String,
    @SerialName("is_toxic") val isToxic: Boolean,
    @SerialName("distinguishing_feature") val feature: String?,
)

/** One row of the `source_citations` table: a published source backing the library data. */
@Serializable
data class CitationDto(
    val id: Long,
    val author: String,
    val year: Int,
    val title: String,
    @SerialName("journal_or_doi") val journalOrDoi: String? = null,
)

/** Body sent to insert or update a row in `source_citations`. No defaults: see file header. */
@Serializable
data class NewCitation(
    val author: String,
    val year: Int,
    val title: String,
    @SerialName("journal_or_doi") val journalOrDoi: String?,
)

/** One row of the `plant_citations` link table: which citation supports which plant, and on which page. */
@Serializable
data class PlantCitationDto(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("citation_id") val citationId: Long,
    val page: String? = null,
)

/** Body sent to insert a row in `plant_citations`. No defaults: see file header. */
@Serializable
data class NewPlantCitation(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("citation_id") val citationId: Long,
    val page: String?,
)

/** One published record from the `public_reference_localities` RPC (sensitive plants are left out by the server). */
@Serializable
data class ReferenceLocalityDto(
    val id: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("source_type") val sourceType: String,
    val latitude: Double,
    val longitude: Double,
    val precision: String = "exact",
    @SerialName("locality_text") val localityText: String? = null,
    val label: String,
    @SerialName("event_year") val eventYear: Int? = null,
    @SerialName("gbif_key") val gbifKey: Long? = null,
)

/** Who signed a library entry off, from the `public_plant_reviews` RPC (only signed-off entries are returned). */
@Serializable
data class PlantReviewDto(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("reviewed_by_label") val reviewedByLabel: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("is_demo") val isDemo: Boolean = false,
)

/** An approved local name from the `public_name_variants` RPC (only names the expert accepted are returned). */
@Serializable
data class PublicNameDto(
    @SerialName("plant_id") val plantId: Long,
    @SerialName("local_name") val localName: String,
    val district: String? = null,
    @SerialName("source_person") val sourcePerson: String? = null,
)
