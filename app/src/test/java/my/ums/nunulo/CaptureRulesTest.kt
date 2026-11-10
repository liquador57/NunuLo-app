package my.ums.nunulo

import my.ums.nunulo.data.local.PendingSightingEntity
import my.ums.nunulo.data.repository.LocationFix
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.data.repository.UploadStep
import my.ums.nunulo.data.repository.locationSourceOf
import my.ums.nunulo.data.repository.remainingUploadSteps
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a sighting's location comes from, and how a two-photo upload resumes after it is interrupted. */
class CaptureRulesTest {
    private fun fix() = LocationFix(latitude = 5.9, longitude = 116.1, accuracyM = 8.0, isMock = false)

    private fun pending(contextPhotoPath: String?) = PendingSightingEntity(
        photoPath = "p.jpg", latitude = 5.9, longitude = 116.1, blurLocation = true, plantId = null, apiSpecies = null,
        apiConfidence = null, localName = null, district = null, sourcePerson = null, consentGiven = false,
        claimText = null, createdAt = 1, contextPhotoPath = contextPhotoPath,
    )

    // A location only counts when it was captured with a camera photo.
    @Test fun cameraWithFixIsGps() = assertEquals("gps_at_capture", locationSourceOf(PhotoSource.CAMERA, fix()))
    @Test fun cameraWithoutFixIsNone() = assertEquals("none", locationSourceOf(PhotoSource.CAMERA, null))
    @Test fun galleryIsNeverLocated() = assertEquals("none", locationSourceOf(PhotoSource.GALLERY, fix()))

    // The upload stops between the two photos: the retry must carry on, not start again.
    @Test fun uploadStepsResumeInOrder() {
        val fresh = pending(contextPhotoPath = "c.jpg")
        assertEquals(UploadStep.PHOTO, remainingUploadSteps(fresh).first())
        assertEquals(UploadStep.CONTEXT_PHOTO, remainingUploadSteps(fresh.copy(uploadedPath = "u/p.jpg")).first())
        assertEquals(
            UploadStep.SIGHTING,
            remainingUploadSteps(fresh.copy(uploadedPath = "u/p.jpg", uploadedContextPath = "u/c.jpg")).first(),
        )
    }

    // A sighting queued by the 1.2.0 app has no surroundings photo and must still upload.
    @Test fun itemWithoutContextPhotoSkipsThatStep() =
        assertEquals(listOf(UploadStep.SIGHTING), remainingUploadSteps(pending(contextPhotoPath = null).copy(uploadedPath = "u/p.jpg")))

    @Test fun finishedItemHasNoSteps() = assertEquals(
        emptyList<UploadStep>(),
        remainingUploadSteps(pending("c.jpg").copy(uploadedPath = "u/p.jpg", uploadedContextPath = "u/c.jpg", serverSightingId = 5)),
    )
}
