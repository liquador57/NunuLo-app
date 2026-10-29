package my.ums.nunulo.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Room tables for the offline copy of the verified plant library. The whole library is downloaded from Supabase and
 * stored on the phone so users can browse plants, look-alikes and citations in the field without a signal.
 * The phone never edits these tables itself; LibraryDao.replaceAll overwrites them on every sync.
 */

/** Table `plants`: one verified medicinal plant (copy of Supabase `verified_plants`). */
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

/** Table `look_alikes`: a plant that can be mistaken for a library plant. Indexed by plantId for the profile page. */
@Entity(tableName = "look_alikes", indices = [Index("plantId")])
data class LookAlikeEntity(
    @PrimaryKey val id: Long,
    val plantId: Long,
    val name: String,
    val isToxic: Boolean,
    val feature: String?,
)

/** Table `citations`: a published source (book, paper) that backs the library data. */
@Entity(tableName = "citations")
data class CitationEntity(
    @PrimaryKey val id: Long,
    val author: String,
    val year: Int,
    val title: String,
    val journalOrDoi: String?,
)

/**
 * Table `plant_citations`: many-to-many link between plants and citations, with the page number.
 * The composite primary key stops the same plant-citation pair being stored twice.
 */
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

/** Table `name_variants`: an expert-approved local name; the person who shared it is kept only with their consent. */
@Entity(tableName = "name_variants", indices = [Index("plantId")])
data class NameVariantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long,
    val localName: String,
    val district: String?,
    val sourcePerson: String?,
)

/** Not a table: the result shape of LibraryDao.observeCitations (a citation joined to its page for one plant). */
data class PlantCitation(
    val author: String,
    val year: Int,
    val title: String,
    val journalOrDoi: String?,
    val page: String?,
)
