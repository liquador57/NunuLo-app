package my.ums.nunulo.data.repository

import kotlinx.coroutines.sync.withLock
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import my.ums.nunulo.data.local.SavedItemEntity
import my.ums.nunulo.data.local.SavedPlant
import my.ums.nunulo.data.local.SearchEntity
import my.ums.nunulo.data.local.WorkspaceDao
import java.time.Instant
import java.time.OffsetDateTime

@Serializable
private data class SavedItemDto(
    val id: Long,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("note_text") val note: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
private data class SavedItemUpsert(
    @SerialName("user_id") val userId: String,
    @SerialName("plant_id") val plantId: Long,
    @SerialName("note_text") val note: String?,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
private data class SearchUpload(
    @SerialName("user_id") val userId: String,
    val query: String,
    @SerialName("created_at") val createdAt: String,
)

/**
 * Personal Workspace: bookmarks with field notes, and search history. Room is the phone's copy, so it all
 * works offline; [sync] exchanges changes with Supabase when signed in and online.
 */
class WorkspaceRepository(
    context: android.content.Context,
    private val dao: WorkspaceDao,
    private val supabase: SupabaseClient,
) {
    /** One sync (or wipe) at a time. */
    private val lock = kotlinx.coroutines.sync.Mutex()
    private val prefs = context.getSharedPreferences("workspace", android.content.Context.MODE_PRIVATE)

    /** The account whose bookmarks and searches are on this phone (null: none yet). */
    private var owner: String?
        get() = prefs.getString("owner", null)
        set(value) { prefs.edit().putString("owner", value).apply() }

    val saved: Flow<List<SavedPlant>> = dao.observeSaved().map { rows -> rows.map { SavedPlant(it.plant, it.savedNote) } }
    fun isSaved(plantId: Long): Flow<Boolean> = dao.observeIsSaved(plantId)
    val recentSearches: Flow<List<String>> = dao.observeRecentSearches()

    fun signedIn(): Boolean = supabase.auth.currentUserOrNull() != null

    suspend fun toggle(plantId: Long) {
        val now = System.currentTimeMillis()
        val current = dao.saved(plantId)
        when {
            current == null -> dao.upsertSaved(SavedItemEntity(plantId, null, null, now, pending = true, deleted = false))
            current.deleted -> dao.upsertSaved(current.copy(deleted = false, pending = true, updatedAt = now))
            current.remoteId == null -> dao.deleteSaved(plantId) // never uploaded: just forget it
            else -> dao.upsertSaved(current.copy(deleted = true, pending = true, updatedAt = now))
        }
        runCatching { sync() }
    }

    suspend fun setNote(plantId: Long, note: String) {
        val current = dao.saved(plantId) ?: return
        dao.upsertSaved(current.copy(note = note.trim().take(1000).ifEmpty { null }, pending = true, updatedAt = System.currentTimeMillis()))
        runCatching { sync() }
    }

    /** Records a finished search (not every keystroke); repeats of the latest search are skipped. */
    suspend fun recordSearch(query: String) {
        val q = query.trim().take(100)
        if (q.length < 2) return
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

    private suspend fun syncLocked(uid: String) {
        // Another account's leftovers (e.g. after a session expired) are never uploaded into this one.
        if (!workspaceBelongsTo(owner, uid)) dao.wipe()
        owner = uid
        val snapshot = dao.allSaved()
        val remote = supabase.from("saved_items").select().decodeList<SavedItemDto>()
            .map { RemoteSaved(it.id, it.plantId, it.note, millis(it.updatedAt)) }
        val merge = mergeSaved(snapshot, remote)
        if (merge.toDeleteRemote.isNotEmpty()) {
            supabase.from("saved_items").delete { filter { isIn("id", merge.toDeleteRemote) } }
        }
        val uploaded = mutableMapOf<Long, Long>()
        val gone = mutableSetOf<Long>()
        for (item in merge.toUpload) {
            runCatching {
                supabase.from("saved_items").upsert(
                    SavedItemUpsert(uid, item.plantId, item.note, Instant.ofEpochMilli(item.updatedAt).toString()),
                ) {
                    onConflict = "user_id,plant_id"
                    select()
                }.decodeSingle<SavedItemDto>()
            }.onSuccess { uploaded[item.plantId] = it.id }
                .onFailure { e ->
                    // The plant was deleted from the library: drop the bookmark instead of retrying forever.
                    if (isMissingPlantError(e.message)) gone += item.plantId else throw e
                }
        }
        dao.finishSync(snapshot, merge.keep.filter { it.plantId !in gone }.map { k ->
            uploaded[k.plantId]?.let { id -> k.copy(remoteId = id, pending = false) } ?: k
        })

        val searches = dao.searchesToUpload()
        if (searches.isNotEmpty()) {
            supabase.from("search_history").insert(searches.map {
                SearchUpload(uid, it.query, Instant.ofEpochMilli(it.createdAt).toString())
            })
            dao.markSearchesUploaded(searches.map { it.id })
        }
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

    private fun millis(iso: String): Long = OffsetDateTime.parse(iso).toInstant().toEpochMilli()
}
