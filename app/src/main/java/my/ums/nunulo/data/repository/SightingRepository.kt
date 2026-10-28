package my.ums.nunulo.data.repository

import kotlinx.coroutines.sync.withLock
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

const val PHOTO_BUCKET = "sighting-photos"

/** Uploading and discarding queued sightings never run at the same time. */
private val uploadLock = kotlinx.coroutines.sync.Mutex()
private const val TAG = "NunuLo"

/** What the user filled in on the "Log a sighting" screen. */
data class SightingDraft(
    val photo: File,
    val location: GeoPoint?,
    val plant: PlantEntity?,
    val apiSpecies: String?,
    val apiConfidence: Double?,
)

data class MySighting(
    val row: SightingRow,
    val plant: PlantEntity?,
    /** Latest expert feedback (reason for a retake or rejection, or a note). */
    val feedback: String?,
)

/** Last list downloaded, so "My sightings" still shows something offline. */
@Serializable
private data class SightingsCache(val userId: String, val rows: List<SightingRow>, val feedback: Map<Long, String?>)

/**
 * Sightings are saved locally first and uploaded by [SightingUploadWorker],
 * so a sighting logged in the forest without signal is not lost.
 */
class SightingRepository(
    private val context: Context,
    private val supabase: SupabaseClient,
    private val dao: PendingSightingDao,
    private val library: LibraryRepository,
) {
    val pendingCount: Flow<Int> = dao.observeCount()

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
                localName = localName?.trim()?.takeIf { it.isNotEmpty() },
                district = district?.trim()?.takeIf { it.isNotEmpty() },
                sourcePerson = sourcePerson?.trim()?.takeIf { it.isNotEmpty() },
                consentGiven = consentGiven,
                claimText = claimText?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = System.currentTimeMillis(),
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
     */
    private suspend fun uploadOne(item: PendingSightingEntity, uid: String) {
        val photo = File(item.photoPath)
        var current = item
        for (step in remainingUploadSteps(current)) {
            current = when (step) {
                UploadStep.PHOTO -> {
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
                        NewNameVariant(current.plantId!!, current.serverSightingId!!, current.localName!!, current.district,
                            current.sourcePerson, current.consentGiven)
                    )
                    current.copy(nameSaved = true)
                }
                UploadStep.CLAIM -> {
                    supabase.from("community_claims").insert(
                        NewClaim(current.plantId, current.serverSightingId!!, current.claimText!!, current.sourcePerson, current.consentGiven)
                    )
                    current.copy(claimSaved = true)
                }
            }
            dao.update(current)
        }
        dao.delete(current)
        photo.delete()
    }

    private val cacheFile get() = File(context.filesDir, "my_sightings.json")

    suspend fun mySightings(): Result<List<MySighting>> = runCatching {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching emptyList()
        val rows = supabase.from("sightings").select {
            filter { eq("user_id", uid) }
            order("created_at", Order.DESCENDING)
        }.decodeList<SightingRow>()
        val feedback = if (rows.isEmpty()) emptyMap() else supabase.from("expert_reviews").select {
            filter { isIn("sighting_id", rows.map { it.id }) }
            order("created_at", Order.DESCENDING)
        }.decodeList<ReviewRow>().groupBy { it.sightingId }.mapValues { it.value.first().feedback }
        withContext(Dispatchers.IO) {
            runCatching { cacheFile.writeText(Json.encodeToString(SightingsCache(uid, rows, feedback))) }
        }
        toMySightings(rows, feedback)
    }

    /** The last downloaded list for the signed-in user, or null if there is none. */
    suspend fun cachedMySightings(): List<MySighting>? {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return null
        val cache = withContext(Dispatchers.IO) {
            runCatching { Json.decodeFromString<SightingsCache>(cacheFile.readText()) }.getOrNull()
        } ?: return null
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
        val oldPath = supabase.postgrest.rpc("resubmit_sighting", buildJsonObject {
            put("p_sighting_id", sightingId)
            put("p_image_path", path)
        }).decodeAs<JsonElement>().jsonPrimitive.content
        // The replaced photo is no longer needed; a failure here does not undo the resubmission.
        runCatching { supabase.storage.from(PHOTO_BUCKET).delete(oldPath) }
            .onFailure { Log.w(TAG, "Could not delete old photo", it) }
        Unit
    }.onFailure { Log.e(TAG, "Retake upload failed", it) }

    /** Queued sightings not uploaded yet (shown so they can be discarded). */
    val pendingItems: Flow<List<PendingSightingEntity>> = dao.observeAll()

    /** Withdraws an uploaded sighting that is still pending: the server takes back its +10 points. */
    suspend fun withdraw(sightingId: Long): Result<Unit> = runCatching {
        val path = supabase.postgrest.rpc("withdraw_sighting", buildJsonObject { put("p_id", sightingId) })
            .decodeAs<JsonElement>().jsonPrimitive.content
        runCatching { supabase.storage.from(PHOTO_BUCKET).delete(path) }
            .onFailure { Log.w(TAG, "Could not delete withdrawn photo", it) }
        clearCache()
    }

    /**
     * Removes a sighting that is still waiting on the phone. Returns false if it has already started uploading
     * (or has finished): then it may exist on the server, so it must be withdrawn from the list instead.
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
