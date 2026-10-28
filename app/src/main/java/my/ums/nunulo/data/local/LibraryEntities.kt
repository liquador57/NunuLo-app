package my.ums.nunulo.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Offline copy of the verified library, synced from Supabase. */

@Entity(tableName = "plants")
data class PlantEntity(
    @PrimaryKey val id: Long,
    val scientificName: String,
    val localName: String,
    val commonName: String?,
    val family: String?,
    val category: String,
    val partUsed: String?,
    val preparation: String?,
    val illnessTreated: String?,
    val warnings: String?,
    val imageUrl: String?,
    /** Photo author, licence and source page (shown under the photo). */
    val imageCredit: String?,
    /** Other scientific names for this species, comma-separated (newer or older names Plant.id may return). */
    val synonyms: String?,
    val isSensitive: Boolean,
    val isSample: Boolean,
    /** Ailment groups for the library filter, comma-separated (e.g. "Digestive, Pain & fever"). */
    val ailmentTags: String? = null,
)

@Entity(tableName = "look_alikes", indices = [Index("plantId")])
data class LookAlikeEntity(
    @PrimaryKey val id: Long,
    val plantId: Long,
    val name: String,
    val isToxic: Boolean,
    val feature: String?,
)

@Entity(tableName = "citations")
data class CitationEntity(
    @PrimaryKey val id: Long,
    val author: String,
    val year: Int,
    val title: String,
    val journalOrDoi: String?,
)

@Entity(
    tableName = "plant_citations",
    primaryKeys = ["plantId", "citationId"],
    indices = [Index("citationId")],
)
data class PlantCitationEntity(
    val plantId: Long,
    val citationId: Long,
    val page: String?,
)

/** An expert-approved local name; the person who shared it is kept only with their consent. */
@Entity(tableName = "name_variants", indices = [Index("plantId")])
data class NameVariantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long,
    val localName: String,
    val district: String?,
    val sourcePerson: String?,
)

/** A citation joined to the page it supports for one plant. */
data class PlantCitation(
    val author: String,
    val year: Int,
    val title: String,
    val journalOrDoi: String?,
    val page: String?,
)
