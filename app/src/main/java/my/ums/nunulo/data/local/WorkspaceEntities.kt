package my.ums.nunulo.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** A bookmarked plant with an optional field note (Personal Workspace). One per plant. */
@Entity(tableName = "saved_items")
data class SavedItemEntity(
    @PrimaryKey val plantId: Long,
    /** Row id in Supabase, or null until it has been uploaded. */
    val remoteId: Long?,
    val note: String?,
    /** Last change, in epoch milliseconds (the newer side wins when syncing). */
    val updatedAt: Long,
    /** Changed on this phone and not uploaded yet. */
    val pending: Boolean,
    /** Removed on this phone; deleted from the server on the next sync. */
    val deleted: Boolean,
)

@Entity(tableName = "search_history")
data class SearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    val createdAt: Long,
    val uploaded: Boolean,
)

/** A saved plant joined to its library entry, for the Saved screen. */
data class SavedPlant(val plant: PlantEntity, val note: String?)

@Dao
abstract class WorkspaceDao {
    @Query("SELECT * FROM saved_items")
    abstract suspend fun allSaved(): List<SavedItemEntity>

    @Query("SELECT * FROM saved_items WHERE plantId = :plantId")
    abstract suspend fun saved(plantId: Long): SavedItemEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM saved_items WHERE plantId = :plantId AND NOT deleted)")
    abstract fun observeIsSaved(plantId: Long): Flow<Boolean>

    // Inner join: a bookmark whose plant has left the library is simply not shown.
    @Query(
        """
        SELECT p.*, s.note AS savedNote FROM saved_items s JOIN plants p ON p.id = s.plantId
        WHERE NOT s.deleted ORDER BY s.updatedAt DESC
        """
    )
    protected abstract fun observeSavedRows(): Flow<List<SavedRow>>

    fun observeSaved(): Flow<List<SavedRow>> = observeSavedRows()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSaved(item: SavedItemEntity)

    @Query("DELETE FROM saved_items WHERE plantId = :plantId")
    abstract suspend fun deleteSaved(plantId: Long)

    @Query("DELETE FROM saved_items") protected abstract suspend fun clearSaved()
    @Insert protected abstract suspend fun insertSaved(items: List<SavedItemEntity>)

    @Transaction
    open suspend fun replaceSaved(items: List<SavedItemEntity>) {
        clearSaved()
        insertSaved(items)
    }

    /** Writes a sync result, keeping any change the user made while the sync was running (one transaction). */
    @Transaction
    open suspend fun finishSync(snapshot: List<SavedItemEntity>, merged: List<SavedItemEntity>) {
        val result = my.ums.nunulo.data.repository.keepLocalChangesMadeDuringSync(snapshot, allSaved(), merged)
        clearSaved()
        insertSaved(result)
    }

    @Insert abstract suspend fun insertSearch(item: SearchEntity)

    @Query("SELECT * FROM search_history ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun latestSearch(): SearchEntity?

    @Query("SELECT query FROM search_history GROUP BY lower(query) ORDER BY MAX(createdAt) DESC LIMIT 8")
    abstract fun observeRecentSearches(): Flow<List<String>>

    @Query("SELECT * FROM search_history WHERE NOT uploaded")
    abstract suspend fun searchesToUpload(): List<SearchEntity>

    @Query("UPDATE search_history SET uploaded = 1 WHERE id IN (:ids)")
    abstract suspend fun markSearchesUploaded(ids: List<Long>)

    @Query("DELETE FROM search_history") abstract suspend fun clearSearches()

    @Transaction
    open suspend fun wipe() {
        clearSaved()
        clearSearches()
    }
}

/** Row shape for the Saved screen query. */
data class SavedRow(
    @androidx.room.Embedded val plant: PlantEntity,
    val savedNote: String?,
)
