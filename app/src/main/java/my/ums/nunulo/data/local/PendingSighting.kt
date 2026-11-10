package my.ums.nunulo.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/*
 * The offline upload queue for sightings. A sighting logged without signal is saved here first; SightingRepository
 * uploads it later and deletes the row once every part is on the server. The progress columns let an interrupted
 * upload resume where it stopped instead of creating duplicates.
 */

/** Table `pending_sightings`: a sighting saved on the phone, waiting to be uploaded when the phone is online. */
@Entity(tableName = "pending_sightings")
data class PendingSightingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val photoPath: String,
    val latitude: Double,
    val longitude: Double,
    val blurLocation: Boolean,
    val plantId: Long?,
    val apiSpecies: String?,
    val apiConfidence: Double?,
    val localName: String?,
    val district: String?,
    val sourcePerson: String?,
    val consentGiven: Boolean,
    val claimText: String?,
    val createdAt: Long,
    /** Set once the photo is in storage, so a retry never uploads it twice. */
    val uploadedPath: String? = null,
    /** Account that logged it, so it is never uploaded under someone else who signs in later. */
    val ownerId: String? = null,
    /** Set once the sighting row exists on the server, so a retry never inserts it twice. */
    val serverSightingId: Long? = null,
    /** Set once the suggested local name is saved; the default matches Migration(7, 8). */
    @ColumnInfo(defaultValue = "0") val nameSaved: Boolean = false,
    /** Set once the community claim is saved; the default matches Migration(7, 8). */
    @ColumnInfo(defaultValue = "0") val claimSaved: Boolean = false,

    // --- Added in version 2.0.0 (Migration 8 to 9). All are null/false for a sighting queued by an older app. ---

    /** The second, wider photo showing where the plant is growing; the expert uses it to judge wild or planted. */
    val contextPhotoPath: String? = null,
    /** Set once the surroundings photo is in storage, so a retry never uploads it twice. */
    val uploadedContextPath: String? = null,
    /** "camera" or "gallery"; null for a sighting queued before 2.0.0. */
    val photoSource: String? = null,
    /**
     * "gps_at_capture" (a camera photo with a GPS fix) or "none". When it is not "gps_at_capture", [latitude] and
     * [longitude] hold 0.0, are ignored, and nothing is sent as a location.
     */
    val locationSource: String? = null,
    /** How accurate the GPS fix was, in metres. */
    val gpsAccuracyM: Double? = null,
    /** True when Android reported the fix came from a fake-GPS app. */
    @ColumnInfo(defaultValue = "0") val isMockLocation: Boolean = false,
    /** When the photo was taken (milliseconds since 1970). */
    val capturedAt: Long? = null,
    /** The user's answer to "Where is it growing?": forest, roadside_field, riverbank or garden_pot. */
    val habitat: String? = null,
)

/** Reads and writes the upload queue. An interface is enough here: Room generates every function. */
@Dao
interface PendingSightingDao {
    @Insert suspend fun insert(item: PendingSightingEntity): Long
    @Update suspend fun update(item: PendingSightingEntity)
    @Delete suspend fun delete(item: PendingSightingEntity)

    /** Oldest first, so sightings upload in the order they were logged. */
    @Query("SELECT * FROM pending_sightings ORDER BY createdAt")
    suspend fun all(): List<PendingSightingEntity>

    @Query("SELECT COUNT(*) FROM pending_sightings")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM pending_sightings ORDER BY createdAt")
    fun observeAll(): Flow<List<PendingSightingEntity>>

    @Query("SELECT * FROM pending_sightings WHERE id = :id")
    suspend fun byId(id: Long): PendingSightingEntity?
}
