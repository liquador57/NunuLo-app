package my.ums.nunulo

import my.ums.nunulo.data.repository.LocationFix
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.ui.sightings.LogForm
import my.ums.nunulo.ui.sightings.LogStep
import my.ums.nunulo.ui.sightings.blockReason
import my.ums.nunulo.ui.sightings.willBeMapped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What stops each step of "Log a sighting", and whether a sighting can ever reach the map. */
class LogSightingRulesTest {
    private fun fix() = LocationFix(5.9, 116.1, 8.0, false)

    private fun form(
        contextPhoto: File? = File("c.jpg"),
        habitat: String? = "forest",
        sourcePerson: String = "",
        consent: Boolean = false,
    ) = LogForm(contextPhoto, habitat, blur = true, localName = "", district = "", sourcePerson = sourcePerson, consent = consent, claim = "")

    @Test fun photosStepNeedsSurroundingsPhoto() =
        assertEquals("Add a photo of the surroundings.", blockReason(LogStep.PHOTOS, form(contextPhoto = null)))
    @Test fun photosStepPassesWithBothPhotos() = assertNull(blockReason(LogStep.PHOTOS, form()))
    @Test fun whereStepNeedsHabitat() = assertEquals("Choose where it is growing.", blockReason(LogStep.WHERE, form(habitat = null)))
    @Test fun namedPersonNeedsConsent() = assertEquals(
        "Tick the box to confirm they agreed to be named.",
        blockReason(LogStep.KNOWLEDGE, form(sourcePerson = "Aki Gindung", consent = false)),
    )
    @Test fun knowledgeStepIsOptional() = assertNull(blockReason(LogStep.KNOWLEDGE, form()))
    // The Send step re-checks everything, so nothing incomplete can be sent by jumping steps.
    @Test fun sendStepRechecksEarlierSteps() = assertEquals("Choose where it is growing.", blockReason(LogStep.SEND, form(habitat = null)))

    @Test fun gardenPlantIsNotMapped() = assertFalse(willBeMapped(PhotoSource.CAMERA, fix(), "garden_pot"))
    @Test fun galleryPhotoIsNotMapped() = assertFalse(willBeMapped(PhotoSource.GALLERY, fix(), "forest"))
    @Test fun photoWithoutFixIsNotMapped() = assertFalse(willBeMapped(PhotoSource.CAMERA, null, "forest"))
    @Test fun wildCameraPhotoWithFixCanBeMapped() = assertTrue(willBeMapped(PhotoSource.CAMERA, fix(), "forest"))
}
