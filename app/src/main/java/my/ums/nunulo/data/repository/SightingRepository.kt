package my.ums.nunulo.data.repository

import my.ums.nunulo.data.remote.ClaimRow
import my.ums.nunulo.data.remote.NameVariantRow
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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
import java.util.concurrent.ConcurrentHashMap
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
/** How long a signed photo link is reused: 10 minutes, so every link handed out has 20+ minutes left. */
private const val SIGNED_URL_REUSE_MS = 10 * 60 * 1000L

/** A photo on its way to becoming a sighting: how it was taken, where, and what the AI made of it. */
data class SightingDraft(
    val photo: File,
    /** The GPS fix read when a camera photo was taken; always null for a gallery photo. */
    val fix: LocationFix?,
    val plant: PlantEntity?,
    val apiSpecies: String?,
    val apiConfidence: Double?,
    val photoSource: PhotoSource = PhotoSource.CAMERA,
    /** When the photo was taken or chosen (milliseconds since 1970). */
    val capturedAt: Long = System.currentTimeMillis(),
)

/** One row of "My sightings": the server row plus the matching library plant and the latest expert feedback. */
data class MySighting(
    val row: SightingRow,
    val plant: PlantEntity?,
    /** Latest expert feedback (reason for a retake or rejection, or a note). */
    val feedback: String?,
    /** Byline of the expert who made the latest decision, or null when not reviewed yet. */
    val reviewedBy: String? = null,
)

/** What the contributor wrote down with a sighting: a local name and a use they heard, if any. */
data class SightingKnowledge(val localName: String?, val claimText: String?)

/** Last list downloaded, so "My sightings" still shows something offline. */
@Serializable
private data class SightingsCache(
    val userId: String,
    val rows: List<SightingRow>,
    val feedback: Map<Long, String?>,
    val reviewers: Map<Long, String?> = emptyMap(),
)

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
        // The upload saves progress on the row after every step; the count only changes when a row comes or goes.
        .distinctUntilChanged()

    /** Queued sightings not uploaded yet (shown so they can be discarded). */
    val pendingItems: Flow<List<PendingSightingEntity>> = dao.observeAll()

    /** Saves a new sighting in the local queue and schedules the upload. Works with no internet. */
    suspend fun queue(
        draft: SightingDraft,
        /** The wider photo of where the plant is growing. */
        contextPhoto: File?,
        /** The user's answer to "Where is it growing?". */
        habitat: String?,
        blurLocation: Boolean,
        localName: String?,
        district: String?,
        sourcePerson: String?,
        consentGiven: Boolean,
        claimText: String?,
    ) {
        // Keep the photo apart from the drafts, which are deleted after a day (see DraftPhotos.kt).
        // Copying photos is disk work, so it runs on the IO threads rather than the caller's (often the UI) thread.
        val (kept, keptContext) = withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "pending").apply { mkdirs() }
            val kept = File(dir, draft.photo.name)
            if (!kept.exists()) draft.photo.copyTo(kept)
            val keptContext = contextPhoto?.let { source ->
                File(dir, "context_" + source.name).also { if (!it.exists()) source.copyTo(it) }
            }
            kept to keptContext
        }
        // Only a camera photo with a GPS fix keeps a location (see CaptureRules.kt); otherwise nothing is stored.
        val locationSource = locationSourceOf(draft.photoSource, draft.fix)
        val located = locationSource == LOCATION_GPS_AT_CAPTURE
        dao.insert(
            PendingSightingEntity(
                photoPath = kept.path,
                latitude = if (located) draft.fix!!.latitude else 0.0,
                longitude = if (located) draft.fix!!.longitude else 0.0,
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
                contextPhotoPath = keptContext?.path,
                photoSource = draft.photoSource.value,
                locationSource = locationSource,
                gpsAccuracyM = if (located) draft.fix!!.accuracyM else null,
                isMockLocation = located && draft.fix!!.isMock,
                capturedAt = draft.capturedAt,
                habitat = habitat,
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
     * Uploads one queued sighting step by step (plant photo, surroundings photo, sighting, local name, claim). Each finished step is saved on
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
                UploadStep.CONTEXT_PHOTO -> {
                    // Same idea as the plant photo: a fixed name plus upsert, so a retry overwrites.
                    val path = "$uid/sighting_${item.createdAt}_context.jpg"
                    supabase.storage.from(PHOTO_BUCKET).upload(path, ImageEncoder.jpeg(File(current.contextPhotoPath!!))) { upsert = true }
                    current.copy(uploadedContextPath = path)
                }
                UploadStep.SIGHTING -> {
                    // No location is sent unless it was captured with the photo; the server checks this again.
                    val located = current.locationSource == LOCATION_GPS_AT_CAPTURE
                    val sighting = supabase.from("sightings").insert(
                        NewSighting(
                            plantId = current.plantId,
                            latitude = if (located) current.latitude else null,
                            longitude = if (located) current.longitude else null,
                            locationName = current.district,
                            blurLocation = current.blurLocation,
                            imagePath = current.uploadedPath!!,
                            apiSpecies = current.apiSpecies,
                            apiConfidence = current.apiConfidence,
                            photoSource = current.photoSource,
                            locationSource = current.locationSource,
                            gpsAccuracyM = current.gpsAccuracyM,
                            capturedAt = current.capturedAt?.let { java.time.Instant.ofEpochMilli(it).toString() },
                            isMockLocation = if (current.photoSource == null) null else current.isMockLocation,
                            habitat = current.habitat,
                            contextImagePath = current.uploadedContextPath,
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
        current.contextPhotoPath?.let { File(it).delete() }
    }

    private val cacheFile get() = File(context.filesDir, "my_sightings.json")

    /** Downloads the user's sightings with the latest expert feedback on each, and refreshes the offline cache. */
    suspend fun mySightings(): Result<List<MySighting>> = runCatching {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching emptyList()
        val (rows, reviews) = coroutineScope {
            // The reviews do not depend on the rows, so both are fetched at the same time. Its failure is held
            // until it is needed, so (as before) a user with no sightings never fails on the reviews call.
            val reviewsJob = async { runCatching { latestReviews() } }
            val rows = supabase.from("sightings").select {
                filter { eq("user_id", uid) }
                order("created_at", Order.DESCENDING)
            }.decodeList<SightingRow>()
            // No sightings means no reviews to show; stop that request instead of waiting for it.
            val reviews: Map<Long, ReviewRow> = if (rows.isEmpty()) {
                reviewsJob.cancel()
                emptyMap()
            } else reviewsJob.await().getOrThrow()
            rows to reviews
        }
        val feedback = reviews.mapValues { it.value.feedback }
        val reviewers = reviews.mapValues { it.value.reviewedBy }
        withContext(Dispatchers.IO) {
            // Failing to write the cache must not fail the download.
            runCatching { cacheFile.writeText(Json.encodeToString(SightingsCache(uid, rows, feedback, reviewers))) }
        }
        toMySightings(rows, feedback, reviewers)
    }

    /**
     * Sighting id → its newest review. The server function `my_sighting_reviews` returns the reviews of the
     * caller's own sightings, newest first (so `first()` is the latest), each with the expert's public byline.
     */
    private suspend fun latestReviews(): Map<Long, ReviewRow> =
        supabase.postgrest.rpc("my_sighting_reviews").decodeList<ReviewRow>()
            .groupBy { it.sightingId }.mapValues { it.value.first() }

    /** One of the user's sightings from the cached list (so it opens offline), or from the server if not cached. */
    suspend fun mySighting(id: Long): MySighting? =
        cachedMySightings()?.find { it.row.id == id } ?: mySightings().getOrNull()?.find { it.row.id == id }

    /** The local name and heard use the user sent with sighting [sightingId]; both null when offline or not given. */
    suspend fun knowledgeFor(sightingId: Long): SightingKnowledge = coroutineScope {
        // Two independent reads, fetched at the same time; each one failing on its own still gives null.
        val name = async {
            runCatching {
                supabase.from("name_variants").select { filter { eq("sighting_id", sightingId) } }
                    .decodeList<NameVariantRow>().firstOrNull()?.localName
            }.getOrNull()
        }
        val claim = async {
            runCatching {
                supabase.from("community_claims").select { filter { eq("sighting_id", sightingId) } }
                    .decodeList<ClaimRow>().firstOrNull()?.claimText
            }.getOrNull()
        }
        SightingKnowledge(name.await(), claim.await())
    }

    /** The last downloaded list for the signed-in user, or null if there is none. */
    suspend fun cachedMySightings(): List<MySighting>? {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return null
        val cache = withContext(Dispatchers.IO) {
            runCatching { Json.decodeFromString<SightingsCache>(cacheFile.readText()) }.getOrNull()
        } ?: return null
        // Never show one account's cached list to another account on the same phone.
        return if (cache.userId == uid) toMySightings(cache.rows, cache.feedback, cache.reviewers) else null
    }

    private suspend fun toMySightings(
        rows: List<SightingRow>, feedback: Map<Long, String?>, reviewers: Map<Long, String?>,
    ): List<MySighting> {
        val plants = library.plantsById()
        return rows.map { MySighting(it, it.plantId?.let(plants::get), feedback[it.id], reviewers[it.id]) }
    }

    /** Removes the cached list (on sign-out or account deletion). */
    fun clearCache() {
        cacheFile.delete()
        signedUrls.clear()
    }

    /**
     * After a retake request: upload both new photos, put the sighting back in the queue, delete the old photos.
     * [old] is the sighting as it is now, which is where the old photo paths come from.
     */
    suspend fun resubmit(old: SightingRow, photo: File, contextPhoto: File): Result<Unit> = runCatching {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")
        val stamp = System.currentTimeMillis()
        val path = "$uid/sighting_${old.id}_retake_$stamp.jpg"
        val contextPath = "$uid/sighting_${old.id}_retake_${stamp}_context.jpg"
        val bytes = withContext(Dispatchers.Default) { ImageEncoder.jpeg(photo) }
        val contextBytes = withContext(Dispatchers.Default) { ImageEncoder.jpeg(contextPhoto) }
        supabase.storage.from(PHOTO_BUCKET).upload(path, bytes) { upsert = true }
        supabase.storage.from(PHOTO_BUCKET).upload(contextPath, contextBytes) { upsert = true }
        // The database function swaps in the new photo paths and puts the sighting back to "pending".
        supabase.postgrest.rpc("resubmit_sighting_photos", buildJsonObject {
            put("p_sighting_id", old.id)
            put("p_image_path", path)
            put("p_context_image_path", contextPath)
        })
        // The replaced photos are no longer needed; a failure here does not undo the resubmission.
        runCatching { supabase.storage.from(PHOTO_BUCKET).delete(listOfNotNull(old.imagePath, old.contextImagePath)) }
            .onFailure { Log.w(TAG, "Could not delete old photos", it) }
        Unit
    }.onFailure { Log.e(TAG, "Retake upload failed", it) }

    /** Withdraws an uploaded sighting that is still pending: the server takes back its +10 points. */
    suspend fun withdraw(sighting: SightingRow): Result<Unit> = runCatching {
        // The database function returns the plant photo's path; the surroundings photo's path is on the row.
        val path = supabase.postgrest.rpc("withdraw_sighting", buildJsonObject { put("p_id", sighting.id) })
            .decodeAs<JsonElement>().jsonPrimitive.content
        runCatching { supabase.storage.from(PHOTO_BUCKET).delete(listOfNotNull(path, sighting.contextImagePath)) }
            .onFailure { Log.w(TAG, "Could not delete withdrawn photos", it) }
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
            withContext(Dispatchers.IO) {
                File(item.photoPath).delete()
                item.contextPhotoPath?.let { File(it).delete() }
            }
            true
        }
    }

    /**
     * Signed links handed out recently: photo path -> (link, when it was made). Reusing a link saves a network call
     * per photo on every visit to a list, and because the link text is the same, Coil shows the photo straight from
     * its cache instead of downloading it again.
     */
    private val signedUrls = ConcurrentHashMap<String, Pair<String, Long>>()

    /** Short-lived link to a private sighting photo (owner, experts and admins only). */
    suspend fun photoUrl(path: String): String? {
        val now = System.currentTimeMillis()
        // A cached link is reused only while it still has at least 20 of its 30 minutes left.
        signedUrls[path]?.let { (url, madeAt) -> if (now - madeAt < SIGNED_URL_REUSE_MS) return url }
        return runCatching { supabase.storage.from(PHOTO_BUCKET).createSignedUrl(path, 30.minutes) }.getOrNull()
            ?.also { signedUrls[path] = it to now }
    }
}
