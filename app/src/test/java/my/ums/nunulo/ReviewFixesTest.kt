package my.ums.nunulo

import my.ums.nunulo.data.local.PendingSightingEntity
import my.ums.nunulo.data.local.SavedItemEntity
import my.ums.nunulo.data.repository.canDiscard
import my.ums.nunulo.data.repository.isMissingPlantError
import my.ums.nunulo.data.repository.keepLocalChangesMadeDuringSync
import my.ums.nunulo.data.repository.workspaceBelongsTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests for the findings of the final code review (sync races, stuck sync, discard race, account switch). */
class ReviewFixesTest {
    private fun saved(plant: Long, note: String?, at: Long, pending: Boolean = false, deleted: Boolean = false) =
        SavedItemEntity(plant, 7, note, at, pending, deleted)

    // Important #1: a Remove tapped while a sync was running must not be undone by that sync.
    @Test fun removeMadeDuringSyncSurvives() {
        val snapshot = listOf(saved(1, null, 100))
        val current = listOf(saved(1, null, 200, pending = true, deleted = true))
        val merged = listOf(saved(1, null, 100))
        assertEquals(current, keepLocalChangesMadeDuringSync(snapshot, current, merged))
    }

    @Test fun bookmarkAddedDuringSyncSurvives() {
        val added = saved(2, null, 300, pending = true)
        val result = keepLocalChangesMadeDuringSync(emptyList(), listOf(added), emptyList())
        assertEquals(listOf(added), result)
    }

    @Test fun unchangedRowsTakeTheMergeResult() {
        val snapshot = listOf(saved(1, "old", 100, pending = true))
        val merged = listOf(saved(1, "old", 100))
        assertEquals(merged, keepLocalChangesMadeDuringSync(snapshot, snapshot, merged))
    }

    // Important #3: a bookmark for a plant deleted on the server is dropped instead of blocking every sync.
    @Test fun foreignKeyViolationMeansPlantIsGone() {
        assertTrue(isMissingPlantError("insert or update on table \"saved_items\" violates foreign key constraint (23503)"))
        assertFalse(isMissingPlantError("Unable to resolve host"))
        assertFalse(isMissingPlantError(null))
    }

    // Important #2: once the photo is uploading, a queued sighting can no longer be discarded on the phone.
    @Test fun onlyNotYetUploadedSightingsCanBeDiscarded() {
        val queued = PendingSightingEntity(photoPath = "p", latitude = 0.0, longitude = 0.0, blurLocation = false,
            plantId = null, apiSpecies = null, apiConfidence = null, localName = null, district = null,
            sourcePerson = null, consentGiven = false, claimText = null, createdAt = 1)
        assertTrue(canDiscard(queued))
        assertFalse(canDiscard(queued.copy(uploadedPath = "u/sighting_1.jpg")))
    }

    // Important #5: the phone's workspace belongs to one account; another account (or none) must not inherit it.
    @Test fun workspaceOwnership() {
        assertTrue(workspaceBelongsTo(stored = "a", current = "a"))
        assertFalse(workspaceBelongsTo(stored = "a", current = "b"))
        assertTrue(workspaceBelongsTo(stored = null, current = "b")) // first use on this phone
    }
}
