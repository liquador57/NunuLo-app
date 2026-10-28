package my.ums.nunulo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LibraryDao {

    @Query(
        """
        SELECT * FROM plants
        WHERE :q = ''
           OR localName LIKE '%' || :q || '%'
           OR scientificName LIKE '%' || :q || '%'
           OR commonName LIKE '%' || :q || '%'
           OR illnessTreated LIKE '%' || :q || '%'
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

    @Query(
        "SELECT * FROM plants WHERE lower(scientificName) = lower(:name) " +
            "OR ',' || replace(lower(ifnull(synonyms, '')), ', ', ',') || ',' LIKE '%,' || lower(:name) || ',%' LIMIT 1"
    )
    abstract suspend fun findByScientificName(name: String): PlantEntity?

    @Query("SELECT * FROM name_variants WHERE plantId = :plantId ORDER BY localName")
    abstract fun observeNames(plantId: Long): Flow<List<NameVariantEntity>>

    @Query("SELECT * FROM look_alikes WHERE plantId = :plantId")
    abstract fun observeLookAlikes(plantId: Long): Flow<List<LookAlikeEntity>>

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
    @Query("DELETE FROM name_variants") protected abstract suspend fun clearNames()

    @Query("DELETE FROM plants") protected abstract suspend fun clearPlants()
    @Query("DELETE FROM look_alikes") protected abstract suspend fun clearLookAlikes()
    @Query("DELETE FROM citations") protected abstract suspend fun clearCitations()
    @Query("DELETE FROM plant_citations") protected abstract suspend fun clearPlantCitations()

    /** Replaces the whole offline library in one transaction, so it is never half-synced. */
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
