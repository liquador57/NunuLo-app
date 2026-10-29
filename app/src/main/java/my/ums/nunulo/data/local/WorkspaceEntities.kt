package my.ums.nunulo.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import my.ums.nunulo.data.repository.keepLocalChangesMadeDuringSync

/*
 * Room tables and DAO for the Personal Workspace: bookmarked plants with field notes, and search history.
 * Changes are written here first (so they work offline) and flagged; WorkspaceRepository uploads them to Supabase
 * on the next sync.
 */

/**
 * Table `saved_items`: a bookmarked plant with an optional field note. One per plant (plantId is the primary key).
 * Removing an uploaded bookmark keeps it as a `deleted` row until the next sync tells the server.
 */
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

/** Table `search_history`: one library search; `uploaded` marks rows already copied to Supabase. */
@Entity(tableName = "search_history")
data class SearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    val createdAt: Long,
    val uploaded: Boolean,
)

/** A saved plant joined to its library entry, for the Saved screen. */
data class SavedPlant(val plant: PlantEntity, val note: String?)

/** Reads and writes the Personal Workspace tables. */
@Dao
abstract class WorkspaceDao {
    @Query("SELECT * FROM saved_items")
    abstract suspend fun allSaved(): List<SavedItemEntity>

    @Query("SELECT * FROM saved_items WHERE plantId = :plantId")
    abstract suspend fun saved(plantId: Long): SavedItemEntity?

    /** True while the plant is bookmarked and not marked for deletion (drives the bookmark icon). */
    @Query("SELECT EXISTS(SELECT 1 FROM saved_items WHERE plantId = :plantId AND NOT deleted)")
    abstract fun observeIsSaved(plantId: Long): Flow<Boolean>

    /**
     * Saved plants, newest change first, with each plant's full library row. The note is renamed `savedNote` so it
     * cannot clash with a plant column. Inner join: a bookmark whose plant has left the library is simply not shown.
     */
    @Query(
        """
        SELECT p.*, s.note AS savedNote FROM saved_items s JOIN plants p ON p.id = s.plantId
        WHERE NOT s.deleted ORDER BY s.updatedAt DESC
        """
    )
    protected abstract fun observeSavedRows(): Flow<List<SavedRow>>

    fun observeSaved(): Flow<List<SavedRow>> = observeSavedRows()

    /** Insert, or overwrite the existing row for the same plantId. */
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
        val result = keepLocalChangesMadeDuringSync(snapshot, allSaved(), merged)
        clearSaved()
        insertSaved(result)
    }

    @Insert abstract suspend fun insertSearch(item: SearchEntity)

    @Query("SELECT * FROM search_history ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun latestSearch(): SearchEntity?

    /**
     * The 8 most recent distinct searches. GROUP BY lower(query) merges "Halia" and "halia" into one entry, and
     * ORDER BY MAX(createdAt) sorts each group by the last time it was searched.
     */
    @Query("SELECT query FROM search_history GROUP BY lower(query) ORDER BY MAX(createdAt) DESC LIMIT 8")
    abstract fun observeRecentSearches(): Flow<List<String>>

    @Query("SELECT * FROM search_history WHERE NOT uploaded")
    abstract suspend fun searchesToUpload(): List<SearchEntity>

    @Query("UPDATE search_history SET uploaded = 1 WHERE id IN (:ids)")
    abstract suspend fun markSearchesUploaded(ids: List<Long>)

    @Query("DELETE FROM search_history") abstract suspend fun clearSearches()

    /** Clears both workspace tables (sign-out, account deletion, or another account's leftovers on the phone). */
    @Transaction
    open suspend fun wipe() {
        clearSaved()
        clearSearches()
    }
}

/** Row shape for the Saved screen query: @Embedded spreads the plant's columns into this object. */
data class SavedRow(
    @Embedded val plant: PlantEntity,
    val savedNote: String?,
)
