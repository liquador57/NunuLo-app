package my.ums.nunulo

import kotlinx.coroutines.runBlocking
import my.ums.nunulo.data.local.PendingSightingEntity
import my.ums.nunulo.data.repository.FieldLimits
import my.ums.nunulo.data.repository.UploadStep
import my.ums.nunulo.data.repository.remainingUploadSteps
import my.ums.nunulo.data.repository.retrying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MustFixesTest {
    private val fresh = PendingSightingEntity(
        photoPath = "p", latitude = 5.9, longitude = 116.1, blurLocation = true, plantId = 3, apiSpecies = "x",
        apiConfidence = 0.9, localName = "Kumis", district = "Ranau", sourcePerson = null, consentGiven = false,
        claimText = "fever", createdAt = 1,
    )

    // Duplicate sightings: a retry must continue where the last attempt stopped.
    @Test fun freshItemNeedsEveryStep() =
        assertEquals(listOf(UploadStep.PHOTO, UploadStep.SIGHTING, UploadStep.NAME, UploadStep.CLAIM), remainingUploadSteps(fresh))

    @Test fun savedSightingIsNeverInsertedAgain() {
        val afterSighting = fresh.copy(uploadedPath = "u/1.jpg", serverSightingId = 42)
        assertEquals(listOf(UploadStep.NAME, UploadStep.CLAIM), remainingUploadSteps(afterSighting))
    }

    @Test fun onlyTheClaimIsLeftAfterTheName() =
        assertEquals(listOf(UploadStep.CLAIM), remainingUploadSteps(fresh.copy(uploadedPath = "u", serverSightingId = 42, nameSaved = true)))

    @Test fun nothingLeftWhenAllSaved() = assertTrue(
        remainingUploadSteps(fresh.copy(uploadedPath = "u", serverSightingId = 42, nameSaved = true, claimSaved = true)).isEmpty()
    )

    @Test fun noNameStepWithoutALibraryPlant() = assertEquals(
        listOf(UploadStep.PHOTO, UploadStep.SIGHTING),
        remainingUploadSteps(fresh.copy(plantId = null, claimText = null)),
    )

    // The form limits match the database checks (name_variants, community_claims).
    @Test fun formLimitsMatchDatabase() {
        assertEquals(80, FieldLimits.DISTRICT)
        assertEquals(80, FieldLimits.LOCAL_NAME)
        assertEquals(120, FieldLimits.SOURCE_PERSON)
        assertEquals(1000, FieldLimits.CLAIM)
    }

    // Library download: retried after a failure instead of giving up.
    @Test fun retryingStopsAtFirstSuccess() = runBlocking {
        var calls = 0
        val result = retrying(delaysMs = listOf(0, 0, 0)) { calls++; if (calls < 3) error("DNS") else "ok" }
        assertEquals("ok", result.getOrNull())
        assertEquals(3, calls)
    }

    @Test fun retryingGivesUpAfterAllAttempts() = runBlocking {
        var calls = 0
        val result = retrying(delaysMs = listOf(0, 0)) { calls++; error("offline") }
        assertTrue(result.isFailure)
        assertEquals(3, calls) // first try + 2 retries
    }
}

class OfflineSessionTest {
    // Offline start with an expired token: the SDK reports RefreshFailure; the user must stay signed in.
    @Test fun refreshFailureKeepsUserSignedIn() {
        val status = io.github.jan.supabase.auth.status.SessionStatus.RefreshFailure(
            io.github.jan.supabase.auth.status.RefreshFailureCause.NetworkError(java.io.IOException("offline"))
        )
        val ui = my.ums.nunulo.ui.offlineSession(status, my.ums.nunulo.ui.SessionUi())
        assertEquals(true, ui?.signedIn)
        assertEquals(false, ui?.loading)
    }

    @Test fun otherStatusesAreNotHandledHere() =
        assertEquals(null, my.ums.nunulo.ui.offlineSession(
            io.github.jan.supabase.auth.status.SessionStatus.NotAuthenticated(false), my.ums.nunulo.ui.SessionUi()))
}
