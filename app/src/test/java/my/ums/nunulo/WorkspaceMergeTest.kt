package my.ums.nunulo

import my.ums.nunulo.data.local.SavedItemEntity
import my.ums.nunulo.data.repository.RemoteSaved
import my.ums.nunulo.data.repository.mergeSaved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceMergeTest {
    private fun local(plant: Long, remoteId: Long?, note: String?, at: Long, pending: Boolean = false, deleted: Boolean = false) =
        SavedItemEntity(plant, remoteId, note, at, pending, deleted)

    @Test fun remoteRowWithNoLocalCopyIsKeptAsSynced() {
        val r = mergeSaved(emptyList(), listOf(RemoteSaved(7, 1, "wild", 100)))
        assertEquals(listOf(local(1, 7, "wild", 100)), r.keep)
        assertTrue(r.toUpload.isEmpty())
    }

    @Test fun newerLocalEditIsUploaded() {
        val mine = local(1, 7, "mine", 200, pending = true)
        val r = mergeSaved(listOf(mine), listOf(RemoteSaved(7, 1, "old", 100)))
        assertEquals(listOf(mine), r.toUpload)
        assertEquals(listOf(mine), r.keep)
    }

    @Test fun newerRemoteEditWins() {
        val r = mergeSaved(listOf(local(1, 7, "mine", 100, pending = true)), listOf(RemoteSaved(7, 1, "theirs", 300)))
        assertEquals(listOf(local(1, 7, "theirs", 300)), r.keep)
        assertTrue(r.toUpload.isEmpty())
    }

    @Test fun locallyDeletedRowIsDeletedOnServerAndDropped() {
        val r = mergeSaved(listOf(local(1, 7, null, 200, pending = true, deleted = true)), listOf(RemoteSaved(7, 1, null, 100)))
        assertEquals(listOf(7L), r.toDeleteRemote)
        assertTrue(r.keep.isEmpty())
    }

    @Test fun syncedRowMissingFromServerIsDropped() {
        // e.g. an admin deleted the plant and the bookmark cascaded away.
        val r = mergeSaved(listOf(local(1, 7, null, 100)), emptyList())
        assertTrue(r.keep.isEmpty())
        assertTrue(r.toUpload.isEmpty())
    }

    @Test fun newOfflineBookmarkIsUploaded() {
        val mine = local(2, null, null, 50, pending = true)
        val r = mergeSaved(listOf(mine), emptyList())
        assertEquals(listOf(mine), r.toUpload)
        assertEquals(listOf(mine), r.keep)
    }
}
