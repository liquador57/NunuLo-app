package my.ums.nunulo.data.repository

import android.content.Context
import android.util.Log
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import my.ums.nunulo.data.local.PendingSightingDao
import my.ums.nunulo.data.local.PendingSightingEntity
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.NewClaim
import my.ums.nunulo.data.remote.NewNameVariant
import my.ums.nunulo.data.remote.NewSighting
import my.ums.nunulo.data.remote.ReviewRow
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.work.SightingUploadWorker
import java.io.File
import kotlin.time.Duration.Companion.minutes

// Repository layer for the user's own sightings: the offline upload queue (Room `pending_sightings` table +
// SightingUploadWorker), the "My sightings" list with its offline cache, retakes, withdrawals and photo links.

/** Supabase Storage bucket holding the (private) sighting photos. */
const val PHOTO_BUCKET = "sighting-photos"

/**
 * Uploading and discarding queued sightings never run at the same time. Without it, the user could discard a
 * sighting while the worker is halfway through uploading it, leaving a server sighting with no local record.
 * It is top-level (one per app process) so it also covers two repository instances, and a [Mutex] (not a Java
 * lock) because the work inside suspends on network calls.
 */
private val uploadLock = Mutex()
private const val TAG = "NunuLo"

/** What the user filled in on the "Log a sighting" screen. */
data class SightingDraft(
    val photo: File,
    val location: GeoPoint?,
    val plant: PlantEntity?,
    val apiSpecies: String?,
    val apiConfidence: Double?,
)

/** One row of "My sightings": the server row plus the matching library plant and the latest expert feedback. */
data class MySighting(
    val row: SightingRow,
    val plant: PlantEntity?,
    /** Latest expert feedback (reason for a retake or rejection, or a note). */
    val feedback: String?,
)

/** Last list downloaded, so "My sightings" still shows something offline. */
@Serializable
private data class SightingsCache(val userId: String, val rows: List<SightingRow>, val feedback: Map<Long, String?>)

/** Trims [text]; returns null if nothing is left, so empty form fields are stored as "no value". */
private fun textOrNull(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Sightings are saved locally first and uploaded by [SightingUploadWorker],
 * so a sighting logged in the forest without signal is not lost.
 *
 * Offline queue, in short:
 * 1. [queue] copies the photo into app storage, inserts a row into Room and asks WorkManager to run the worker.
 * 2. The worker (only when there is internet) calls [uploadPending], which uploads each queued row with
 *    [uploadOne]. A row is deleted from the queue only after every step succeeded.
 * 3. If anything fails, [uploadPending] returns false and WorkManager retries later with back-off.
 */
class SightingRepository(
    private val context: Context,
    private val supabase: SupabaseClient,
    private val dao: PendingSightingDao,
    private val library: LibraryRepository,
) {
    /** Number of sightings still waiting on the phone (shown as a badge). */
    val pendingCount: Flow<Int> = dao.observeCount()

    /** Queued sightings not uploaded yet (shown so they can be discarded). */
    val pendingItems: Flow<List<PendingSightingEntity>> = dao.observeAll()

    /** Saves a new sighting in the local queue and schedules the upload. Works with no internet. */
    suspend fun queue(
        draft: SightingDraft,
        location: GeoPoint,
        blurLocation: Boolean,
        localName: String?,
        district: String?,
        sourcePerson: String?,
        consentGiven: Boolean,
        claimText: String?,
    ) {
        // Keep the photo in app storage (the cache can be cleared before upload).
        val dir = File(context.filesDir, "pending").apply { mkdirs() }
        val kept = File(dir, draft.photo.name)
        if (!kept.exists()) draft.photo.copyTo(kept)
        dao.insert(
            PendingSightingEntity(
                photoPath = kept.path,
                latitude = location.latitude,
                longitude = location.longitude,
                blurLocation = blurLocation,
                plantId = draft.plant?.id,
                apiSpecies = draft.apiSpecies,
                apiConfidence = draft.apiConfidence,
                localName = textOrNull(localName),
                district = textOrNull(district),
                sourcePerson = textOrNull(sourcePerson),
                consentGiven = consentGiven,
                claimText = textOrNull(claimText),
                createdAt = System.currentTimeMillis(),
                // Remembered so a sighting queued by one account is never uploaded under another.
                ownerId = supabase.auth.currentUserOrNull()?.id,
            )
        )
        SightingUploadWorker.enqueue(context)
    }

    /** Uploads every queued sighting. Returns false if any is left for a later retry. */
    suspend fun uploadPending(): Boolean = uploadLock.withLock { uploadPendingLocked() }

    private suspend fun uploadPendingLocked(): Boolean {
        val queued = dao.all()
        if (queued.isEmpty()) return true
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return false
        var allDone = true
        // Another account's queued sightings wait until that person signs in again.
        for (item in queued.filter { it.ownerId == null || it.ownerId == uid }) {
            // One failed sighting must not stop the others from uploading.
            runCatching { uploadOne(item, uid) }.onFailure {
                Log.e(TAG, "Sighting upload failed, will retry", it)
                allDone = false
            }
        }
        return allDone
    }

    /**
     * Uploads one queued sighting step by step (photo, sighting, local name, claim). Each finished step is saved on
     * the queued row straight away, so if a later step fails the retry carries on instead of inserting a duplicate.
     *
     * Example: the photo and sighting are uploaded, then the signal drops before the claim. The row now holds
     * `uploadedPath` and `serverSightingId`, so on the next try [remainingUploadSteps] returns only CLAIM and the
     * sighting is not inserted a second time (which would also award its points twice).
     */
    private suspend fun uploadOne(item: PendingSightingEntity, uid: String) {
        val photo = File(item.photoPath)
        var current = item
        for (step in remainingUploadSteps(current)) {
            current = when (step) {
                UploadStep.PHOTO -> {
                    // A fixed file name plus upsert: re-uploading after a failure overwrites instead of duplicating.
                    val path = "$uid/sighting_${item.createdAt}.jpg"
                    supabase.storage.from(PHOTO_BUCKET).upload(path, ImageEncoder.jpeg(photo)) { upsert = true }
                    current.copy(uploadedPath = path)
                }
                UploadStep.SIGHTING -> {
                    val sighting = supabase.from("sightings").insert(
                        NewSighting(
                            plantId = current.plantId,
                            latitude = current.latitude,
                            longitude = current.longitude,
                            locationName = current.district,
                            blurLocation = current.blurLocation,
                            imagePath = current.uploadedPath!!,
                            apiSpecies = current.apiSpecies,
                            apiConfidence = current.apiConfidence,
                        )
                    ) { select() }.decodeSingle<SightingRow>()
                    current.copy(serverSightingId = sighting.id)
                }
                UploadStep.NAME -> {
                    supabase.from("name_variants").insert(
                        NewNameVariant(
                            current.plantId!!, current.serverSightingId!!, current.localName!!, current.district,
                            current.sourcePerson, current.consentGiven,
                        )
                    )
                    current.copy(nameSaved = true)
                }
                UploadStep.CLAIM -> {
                    supabase.from("community_claims").insert(
                        NewClaim(
                            current.plantId, current.serverSightingId!!, current.claimText!!, current.sourcePerson,
                            current.consentGiven,
                        )
                    )
                    current.copy(claimSaved = true)
                }
            }
            // Save progress after every step (see the KDoc above).
            dao.update(current)
        }
        dao.delete(current)
        photo.delete()
    }

    private val cacheFile get() = File(context.filesDir, "my_sightings.json")

    /** Downloads the user's sightings with the latest expert feedback on each, and refreshes the offline cache. */
    suspend fun mySightings(): Result<List<MySighting>> = runCatching {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching emptyList()
        val rows = supabase.from("sightings").select {
            filter { eq("user_id", uid) }
            order("created_at", Order.DESCENDING)
        }.decodeList<SightingRow>()
        val feedback = if (rows.isEmpty()) emptyMap() else latestFeedback(rows.map { it.id })
        withContext(Dispatchers.IO) {
            // Failing to write the cache must not fail the download.
            runCatching { cacheFile.writeText(Json.encodeToString(SightingsCache(uid, rows, feedback))) }
        }
        toMySightings(rows, feedback)
    }

    /** Sighting id → the newest review's feedback (reviews are sorted newest first, so `first()` is the latest). */
    private suspend fun latestFeedback(sightingIds: List<Long>): Map<Long, String?> =
        supabase.from("expert_reviews").select {
            filter { isIn("sighting_id", sightingIds) }
            order("created_at", Order.DESCENDING)
        }.decodeList<ReviewRow>().groupBy { it.sightingId }.mapValues { it.value.first().feedback }

    /** The last downloaded list for the signed-in user, or null if there is none. */
    suspend fun cachedMySightings(): List<MySighting>? {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return null
        val cache = withContext(Dispatchers.IO) {
            runCatching { Json.decodeFromString<SightingsCache>(cacheFile.readText()) }.getOrNull()
        } ?: return null
        // Never show one account's cached list to another account on the same phone.
        return if (cache.userId == uid) toMySightings(cache.rows, cache.feedback) else null
    }

    private suspend fun toMySightings(rows: List<SightingRow>, feedback: Map<Long, String?>): List<MySighting> {
        val plants = library.plantsById()
        return rows.map { MySighting(it, it.plantId?.let(plants::get), feedback[it.id]) }
    }

    /** Removes the cached list (on sign-out or account deletion). */
    fun clearCache() {
        cacheFile.delete()
    }

    /** After a retake request: upload the new photo, put the sighting back in the queue, delete the old photo. */
    suspend fun resubmit(sightingId: Long, photo: File): Result<Unit> = runCatching {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")
        val path = "$uid/sighting_${sightingId}_retake_${System.currentTimeMillis()}.jpg"
        val bytes = withContext(Dispatchers.Default) { ImageEncoder.jpeg(photo) }
        supabase.storage.from(PHOTO_BUCKET).upload(path, bytes) { upsert = true }
        // The database function swaps in the new photo path and returns the old one.
        val oldPath = supabase.postgrest.rpc("resubmit_sighting", buildJsonObject {
            put("p_sighting_id", sightingId)
            put("p_image_path", path)
        }).decodeAs<JsonElement>().jsonPrimitive.content
        // The replaced photo is no longer needed; a failure here does not undo the resubmission.
        runCatching { supabase.storage.from(PHOTO_BUCKET).delete(oldPath) }
            .onFailure { Log.w(TAG, "Could not delete old photo", it) }
        Unit
    }.onFailure { Log.e(TAG, "Retake upload failed", it) }

    /** Withdraws an uploaded sighting that is still pending: the server takes back its +10 points. */
    suspend fun withdraw(sightingId: Long): Result<Unit> = runCatching {
        // The database function returns the photo path so the app can remove the photo from Storage.
        val path = supabase.postgrest.rpc("withdraw_sighting", buildJsonObject { put("p_id", sightingId) })
            .decodeAs<JsonElement>().jsonPrimitive.content
        runCatching { supabase.storage.from(PHOTO_BUCKET).delete(path) }
            .onFailure { Log.w(TAG, "Could not delete withdrawn photo", it) }
        clearCache()
    }

    /**
     * Removes a sighting that is still waiting on the phone. Returns false if it has already started uploading
     * (or has finished): then it may exist on the server, so it must be withdrawn from the list instead.
     * Runs under [uploadLock] so the worker cannot start uploading this row while it is being discarded.
     */
    suspend fun discardPending(localId: Long): Result<Boolean> = runCatching {
        uploadLock.withLock {
            val item = dao.byId(localId) ?: return@withLock false
            if (!canDiscard(item)) return@withLock false
            dao.delete(item)
            withContext(Dispatchers.IO) { File(item.photoPath).delete() }
            true
        }
    }

    /** Short-lived link to a private sighting photo (owner, experts and admins only). */
    suspend fun photoUrl(path: String): String? =
        runCatching { supabase.storage.from(PHOTO_BUCKET).createSignedUrl(path, 30.minutes) }.getOrNull()
}
