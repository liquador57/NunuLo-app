package my.ums.nunulo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/*
 * Room DAO (data access object) for the offline plant library. Screens read from here, never straight from
 * Supabase, so the library works offline. Functions returning Flow re-emit automatically whenever the table changes.
 * It is an abstract class (not an interface) so the insert/clear helpers can stay protected and only replaceAll
 * is visible to the repository.
 */

/** Reads the offline library and replaces it in one go after a sync. */
@Dao
abstract class LibraryDao {

    /**
     * Library search. An empty query returns every plant; otherwise a plant matches if the text appears anywhere
     * in its local, scientific or common name or in the illnesses it treats (`||` joins strings in SQL, so
     * `'%' || :q || '%'` means "contains q"). Sorted by local name.
     */
    @Query(
        """
        SELECT * FROM plants
        WHERE :q = ''
           OR localName LIKE '%' || :q || '%' ESCAPE '!'
           OR scientificName LIKE '%' || :q || '%' ESCAPE '!'
           OR commonName LIKE '%' || :q || '%' ESCAPE '!'
           OR illnessTreated LIKE '%' || :q || '%' ESCAPE '!'
        ORDER BY localName
        """
    )
    abstract fun observePlants(q: String): Flow<List<PlantEntity>>

    @Query("SELECT * FROM plants WHERE id = :id")
    abstract fun observePlant(id: Long): Flow<PlantEntity?>

    @Query("SELECT * FROM plants ORDER BY localName")
    abstract suspend fun allPlants(): List<PlantEntity>

    @Query("SELECT COUNT(*) FROM plants")
    abstract fun observeCount(): Flow<Int>

    /** Entries no real expert has signed off yet (a demo placeholder's sign-off does not count). */
    @Query("SELECT COUNT(*) FROM plants WHERE reviewedByLabel IS NULL OR reviewIsDemo = 1")
    abstract fun observeAwaitingReviewCount(): Flow<Int>

    /**
     * Matches a Plant.id result to a library plant, ignoring case. It matches the main scientific name, or any name
     * in the comma-separated `synonyms` column: the column is normalised to ",name1,name2," (", " becomes ",") and
     * searched for ",name," so "Abc" never falsely matches inside "Abcd".
     */
    @Query(
        "SELECT * FROM plants WHERE lower(scientificName) = lower(:name) " +
            "OR ',' || replace(lower(ifnull(synonyms, '')), ', ', ',') || ',' LIKE '%,' || lower(:name) || ',%' LIMIT 1"
    )
    abstract suspend fun findByScientificName(name: String): PlantEntity?

    @Query("SELECT * FROM name_variants WHERE plantId = :plantId ORDER BY localName")
    abstract fun observeNames(plantId: Long): Flow<List<NameVariantEntity>>

    @Query("SELECT * FROM look_alikes WHERE plantId = :plantId")
    abstract fun observeLookAlikes(plantId: Long): Flow<List<LookAlikeEntity>>

    /** The citations for one plant, joined through the plant_citations link table to get the page number. */
    @Query(
        """
        SELECT c.author, c.year, c.title, c.journalOrDoi, pc.page
        FROM plant_citations pc JOIN citations c ON c.id = pc.citationId
        WHERE pc.plantId = :plantId
        """
    )
    abstract fun observeCitations(plantId: Long): Flow<List<PlantCitation>>

    @Insert protected abstract suspend fun insertPlants(items: List<PlantEntity>)
    @Insert protected abstract suspend fun insertLookAlikes(items: List<LookAlikeEntity>)
    @Insert protected abstract suspend fun insertCitations(items: List<CitationEntity>)
    @Insert protected abstract suspend fun insertPlantCitations(items: List<PlantCitationEntity>)
    @Insert protected abstract suspend fun insertNames(items: List<NameVariantEntity>)

    /** Published records for the map: one plant's, or every plant's when [plantId] is null. */
    @Query("SELECT * FROM reference_localities WHERE :plantId IS NULL OR plantId = :plantId")
    abstract fun observeReferenceLocalities(plantId: Long?): Flow<List<ReferenceLocalityEntity>>

    /** How many published records each plant has (plantId to count), for the admin library list. */
    @Query("SELECT plantId, COUNT(*) AS n FROM reference_localities GROUP BY plantId")
    abstract fun observeReferenceCounts(): Flow<List<ReferenceCount>>

    @Insert protected abstract suspend fun insertReferenceLocalities(items: List<ReferenceLocalityEntity>)
    @Query("DELETE FROM reference_localities") protected abstract suspend fun clearReferenceLocalities()

    /** Replaces every published record in one transaction, so a failed download cannot leave half a set. */
    @Transaction
    open suspend fun replaceReferenceLocalities(rows: List<ReferenceLocalityEntity>) {
        clearReferenceLocalities()
        insertReferenceLocalities(rows)
    }

    @Query("DELETE FROM name_variants") protected abstract suspend fun clearNames()
    @Query("DELETE FROM plants") protected abstract suspend fun clearPlants()
    @Query("DELETE FROM look_alikes") protected abstract suspend fun clearLookAlikes()
    @Query("DELETE FROM citations") protected abstract suspend fun clearCitations()
    @Query("DELETE FROM plant_citations") protected abstract suspend fun clearPlantCitations()

    /**
     * Replaces the whole offline library in one transaction, so it is never half-synced: if anything fails, Room
     * rolls back and the old library stays. Delete-all then insert-all is simpler than diffing, and the library is small.
     */
    @Transaction
    open suspend fun replaceAll(
        plants: List<PlantEntity>,
        lookAlikes: List<LookAlikeEntity>,
        citations: List<CitationEntity>,
        plantCitations: List<PlantCitationEntity>,
        names: List<NameVariantEntity>,
    ) {
        clearNames()
        clearPlantCitations()
        clearLookAlikes()
        clearCitations()
        clearPlants()
        insertPlants(plants)
        insertLookAlikes(lookAlikes)
        insertCitations(citations)
        insertPlantCitations(plantCitations)
        insertNames(names)
    }
}

/** One row of [LibraryDao.observeReferenceCounts]: how many published records a plant has. */
data class ReferenceCount(val plantId: Long, val n: Int)
