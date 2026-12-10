package my.ums.nunulo.data.repository

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import my.ums.nunulo.data.local.SavedItemEntity
import my.ums.nunulo.data.local.SavedPlant
import my.ums.nunulo.data.local.SearchEntity
import my.ums.nunulo.data.local.WorkspaceDao
import java.time.Instant
import java.time.OffsetDateTime

// Repository layer for the Personal Workspace (bookmarked plants with field notes, and search history).
// Room holds the phone's copy; this class keeps it in step with the Supabase `saved_items` and
// `search_history` tables. The merge rules themselves live in WorkspaceMerge.kt so they can be unit-tested.

private const val MAX_NOTE_LENGTH = 1000
private const val MAX_QUERY_LENGTH = 100
private const val MIN_QUERY_LENGTH = 2

/** A `saved_items` row as read from Supabase. */
@Serializable
private data class SavedItemDto(
    val id: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("note_text") val note: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

/** A `saved_items` row as sent to Supabase (insert or update). */
@Serializable
private data class SavedItemUpsert(
    @SerialName("user_id") val userId: String,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("note_text") val note: String?,
    @SerialName("updated_at") val updatedAt: String,
)

/** A `search_history` row as sent to Supabase. */
@Serializable
private data class SearchUpload(
    @SerialName("user_id") val userId: String,
    val query: String,
    @SerialName("created_at") val createdAt: String,
)

/**
 * Personal Workspace: bookmarks with field notes, and search history. Room is the phone's copy, so it all
 * works offline; [sync] exchanges changes with Supabase when signed in and online.
 *
 * How offline edits work: every change is written to Room first and marked `pending` (a removal is kept as a
 * `deleted` row until the server has been told). [sync] then does a two-way merge with the server copy
 * ([mergeSaved]): for each plant the newer change wins, pending changes are uploaded, and the result is written
 * back to Room. Searches are simpler: they are only ever added, so un-uploaded ones are just inserted.
 */
class WorkspaceRepository(
    context: Context,
    private val dao: WorkspaceDao,
    private val supabase: SupabaseClient,
) {
    /**
     * One sync (or wipe) at a time. A bookmark toggle, a note edit and the sign-out cleanup can all start a sync;
     * without the lock two syncs could upload the same change twice or a wipe could run mid-sync.
     * A coroutine [Mutex] is used because the work inside suspends on network calls.
     */
    private val lock = Mutex()
    private val prefs = context.getSharedPreferences("workspace", Context.MODE_PRIVATE)

    /** The account whose bookmarks and searches are on this phone (null: none yet). */
    private var owner: String?
        get() = prefs.getString("owner", null)
        set(value) { prefs.edit().putString("owner", value).apply() }

    // The saved list joins the plants table, so a library refresh re-emits it unchanged; skip those repeats.
    val saved: Flow<List<SavedPlant>> = dao.observeSaved().map { rows -> rows.map { SavedPlant(it.plant, it.savedNote) } }
        .distinctUntilChanged()
    fun isSaved(plantId: Long): Flow<Boolean> = dao.observeIsSaved(plantId).distinctUntilChanged()
    // Marking searches as uploaded rewrites the table without changing this list.
    val recentSearches: Flow<List<String>> = dao.observeRecentSearches().distinctUntilChanged()

    fun signedIn(): Boolean = supabase.auth.currentUserOrNull() != null

    /** Bookmarks or un-bookmarks [plantId] locally, then tries to sync (failures are retried on the next sync). */
    suspend fun toggle(plantId: Long) {
        val now = System.currentTimeMillis()
        val current = dao.saved(plantId)
        when {
            // Not saved yet: add it.
            current == null -> dao.upsertSaved(SavedItemEntity(plantId, null, null, now, pending = true, deleted = false))
            // Marked as removed but not synced yet: bring it back.
            current.deleted -> dao.upsertSaved(current.copy(deleted = false, pending = true, updatedAt = now))
            // Never uploaded: just forget it.
            current.remoteId == null -> dao.deleteSaved(plantId)
            // On the server: keep a "deleted" marker until the next sync removes it there too.
            else -> dao.upsertSaved(current.copy(deleted = true, pending = true, updatedAt = now))
        }
        runCatching { sync() }
    }

    /** Saves the field note on a bookmark (blank removes it), then tries to sync. */
    suspend fun setNote(plantId: Long, note: String) {
        val current = dao.saved(plantId) ?: return
        val cleanNote = note.trim().take(MAX_NOTE_LENGTH).ifEmpty { null }
        dao.upsertSaved(current.copy(note = cleanNote, pending = true, updatedAt = System.currentTimeMillis()))
        runCatching { sync() }
    }

    /** Records a finished search (not every keystroke); repeats of the latest search are skipped. */
    suspend fun recordSearch(query: String) {
        val q = query.trim().take(MAX_QUERY_LENGTH)
        if (q.length < MIN_QUERY_LENGTH) return
        if (dao.latestSearch()?.query.equals(q, ignoreCase = true)) return
        // A guest's searches stay on the phone: mark them as already handled so no account uploads them later.
        val guest = supabase.auth.currentUserOrNull() == null
        dao.insertSearch(SearchEntity(query = q, createdAt = System.currentTimeMillis(), uploaded = guest))
    }

    suspend fun clearSearches() {
        dao.clearSearches()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return
        runCatching { supabase.from("search_history").delete { filter { eq("user_id", uid) } } }
    }

    /** Pushes local changes and pulls the server copy. Does nothing for guests. */
    suspend fun sync(): Result<Unit> = runCatching {
        supabase.auth.awaitInitialization()
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching
        lock.withLock { syncLocked(uid) }
    }

    /** The body of [sync]; must only run while holding [lock]. */
    private suspend fun syncLocked(uid: String) {
        // Another account's leftovers (e.g. after a session expired) are never uploaded into this one.
        if (!workspaceBelongsTo(owner, uid)) dao.wipe()
        owner = uid
        syncBookmarks(uid)
        uploadSearches(uid)
    }

    /**
     * Two-way bookmark sync:
     * 1. Take a snapshot of Room and download the server rows.
     * 2. [mergeSaved] decides what to keep, upload and delete on the server.
     * 3. Send the deletes and uploads. A bookmark whose plant was deleted from the library is dropped.
     * 4. [WorkspaceDao.finishSync] writes the result, keeping any change the user made during steps 1–3.
     */
    private suspend fun syncBookmarks(uid: String) {
        val snapshot = dao.allSaved()
        val remote = supabase.from("saved_items").select().decodeList<SavedItemDto>()
            .map { RemoteSaved(it.id, it.plantId, it.note, millis(it.updatedAt)) }
        val merge = mergeSaved(snapshot, remote)

        if (merge.toDeleteRemote.isNotEmpty()) {
            supabase.from("saved_items").delete { filter { isIn("id", merge.toDeleteRemote) } }
        }

        val uploadedIds = mutableMapOf<Long, Long>() // plant id -> server row id
        val plantsGone = mutableSetOf<Long>()
        for (item in merge.toUpload) {
            runCatching { uploadBookmark(uid, item) }
                .onSuccess { uploadedIds[item.plantId] = it.id }
                .onFailure { e ->
                    // The plant was deleted from the library: drop the bookmark instead of retrying forever.
                    if (isMissingPlantError(e.message)) plantsGone += item.plantId else throw e
                }
        }

        // Uploaded rows are no longer pending and now know their server id.
        val result = merge.keep
            .filter { it.plantId !in plantsGone }
            .map { item ->
                val serverId = uploadedIds[item.plantId]
                if (serverId != null) item.copy(remoteId = serverId, pending = false) else item
            }
        dao.finishSync(snapshot, result)
    }

    /**
     * Inserts or updates one bookmark on the server. `onConflict = "user_id,plant_id"` makes it an upsert on the
     * (user, plant) pair, so sending the same bookmark twice updates it instead of creating a duplicate.
     */
    private suspend fun uploadBookmark(uid: String, item: SavedItemEntity): SavedItemDto =
        supabase.from("saved_items").upsert(
            SavedItemUpsert(uid, item.plantId, item.note, Instant.ofEpochMilli(item.updatedAt).toString()),
        ) {
            onConflict = "user_id,plant_id"
            select()
        }.decodeSingle<SavedItemDto>()

    /** Uploads searches made while signed in that are not on the server yet, then marks them uploaded. */
    private suspend fun uploadSearches(uid: String) {
        val searches = dao.searchesToUpload()
        if (searches.isEmpty()) return
        supabase.from("search_history").insert(searches.map {
            SearchUpload(uid, it.query, Instant.ofEpochMilli(it.createdAt).toString())
        })
        dao.markSearchesUploaded(searches.map { it.id })
    }

    /** On sign-out: try one last upload, then remove this account's workspace from the phone. */
    suspend fun signOutCleanup() {
        runCatching { sync() }
        wipe()
    }

    /** Removes the account's workspace from the phone (sign-out, account deletion, expired session). */
    suspend fun wipe() = lock.withLock {
        dao.wipe()
        owner = null
    }

    /** After the session ends some other way: clear an account's data, but keep a guest's own searches. */
    suspend fun wipeIfAccountData() {
        if (owner != null) wipe()
    }

    /** Server timestamps are ISO-8601 text; the merge compares epoch milliseconds. */
    private fun millis(iso: String): Long = OffsetDateTime.parse(iso).toInstant().toEpochMilli()
}
