package my.ums.nunulo.data.repository

import my.ums.nunulo.data.local.SavedItemEntity

// Pure merge rules for the Personal Workspace sync (used by WorkspaceRepository and WorkspaceDao).
// No Android or network code here, so every rule is covered by plain unit tests (WorkspaceMergeTest).

/** A bookmark as stored in Supabase (`saved_items`), with its time in epoch milliseconds. */
data class RemoteSaved(val id: Long, val plantId: Long, val note: String?, val updatedAt: Long)

/** The three outputs of [mergeSaved]. */
data class MergeResult(
    /** What the phone keeps after the sync. */
    val keep: List<SavedItemEntity>,
    /** Local changes to send to the server. */
    val toUpload: List<SavedItemEntity>,
    /** Server row ids to delete. */
    val toDeleteRemote: List<Long>,
)

/**
 * Two-way merge of bookmarks. The newer change wins; a synced bookmark that has gone from the server
 * (for example because an admin deleted the plant) is dropped on the phone too.
 *
 * For each local bookmark, matched to the server row for the same plant:
 * - deleted locally → ask the server to delete its row (by the known server id) and drop it;
 * - not pending and missing on the server → it was removed elsewhere, drop it;
 * - pending and newer than (or equal to) the server, or not on the server → keep it and upload it;
 * - otherwise (no local change, or the server's change is newer) → keep the server copy.
 * Server bookmarks the phone has never seen (e.g. saved on another phone) are added.
 */
fun mergeSaved(local: List<SavedItemEntity>, remote: List<RemoteSaved>): MergeResult {
    val remoteByPlant = remote.associateBy { it.plantId }
    val keep = mutableListOf<SavedItemEntity>()
    val upload = mutableListOf<SavedItemEntity>()
    val deleteRemote = mutableListOf<Long>()

    for (l in local) {
        val r = remoteByPlant[l.plantId]
        when {
            l.deleted -> (l.remoteId ?: r?.id)?.let(deleteRemote::add)
            !l.pending && r == null -> Unit // gone from the server
            l.pending && (r == null || l.updatedAt >= r.updatedAt) -> {
                val item = l.copy(remoteId = l.remoteId ?: r?.id)
                keep += item
                upload += item
            }
            r != null -> keep += fromServer(r)
        }
    }
    val localPlants = local.map { it.plantId }.toSet()
    remote.filter { it.plantId !in localPlants }.forEach { r -> keep += fromServer(r) }
    return MergeResult(keep, upload, deleteRemote)
}

/** A server bookmark as a local row that is already in sync. */
private fun fromServer(r: RemoteSaved): SavedItemEntity =
    SavedItemEntity(r.plantId, r.id, r.note, r.updatedAt, pending = false, deleted = false)

/**
 * Final step of a sync: the merge was computed from [snapshot], but the user may have changed bookmarks while the
 * network calls ran. Rows that changed since the snapshot keep their current (newer) local value; the rest take
 * the merge result.
 */
fun keepLocalChangesMadeDuringSync(
    snapshot: List<SavedItemEntity>,
    current: List<SavedItemEntity>,
    merged: List<SavedItemEntity>,
): List<SavedItemEntity> {
    val before = snapshot.associateBy { it.plantId }
    val now = current.associateBy { it.plantId }
    val changed = now.values.filter { before[it.plantId] != it }
    val changedIds = changed.map { it.plantId }.toSet()
    // Rows removed locally during the sync stay removed.
    val removedIds = before.keys - now.keys
    return changed + merged.filter { it.plantId !in changedIds && it.plantId !in removedIds }
}

/** True when an upload failed because the plant no longer exists on the server (foreign key, code 23503). */
fun isMissingPlantError(message: String?): Boolean =
    message != null && ("23503" in message || "foreign key" in message.lowercase())

/** The workspace on this phone belongs to [stored]; null means nobody has used it yet. */
fun workspaceBelongsTo(stored: String?, current: String): Boolean = stored == null || stored == current
