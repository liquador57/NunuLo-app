package my.ums.nunulo.data.repository

import my.ums.nunulo.data.local.SavedItemEntity

/** A bookmark as stored in Supabase (`saved_items`), with its time in epoch milliseconds. */
data class RemoteSaved(val id: Long, val plantId: Long, val note: String?, val updatedAt: Long)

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
                keep += item; upload += item
            }
            r != null -> keep += SavedItemEntity(r.plantId, r.id, r.note, r.updatedAt, pending = false, deleted = false)
        }
    }
    val localPlants = local.map { it.plantId }.toSet()
    remote.filter { it.plantId !in localPlants }.forEach { r ->
        keep += SavedItemEntity(r.plantId, r.id, r.note, r.updatedAt, pending = false, deleted = false)
    }
    return MergeResult(keep, upload, deleteRemote)
}
