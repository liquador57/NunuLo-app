package my.ums.nunulo

import my.ums.nunulo.data.repository.LocationFix
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.ui.sightings.LogForm
import my.ums.nunulo.ui.sightings.LogStep
import my.ums.nunulo.ui.sightings.UseSource
import my.ums.nunulo.ui.sightings.blockReason
import my.ums.nunulo.ui.sightings.claimToSend
import my.ums.nunulo.ui.sightings.sourcePersonToSend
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
        shareUse: Boolean = false,
        useSource: UseSource? = null,
        claim: String = "",
    ) = LogForm(
        contextPhoto, habitat, blur = true, localName = "", district = "",
        shareUse = shareUse, useSource = useSource, sourcePerson = sourcePerson, consent = consent, claim = claim,
    )

    @Test fun photosStepNeedsSurroundingsPhoto() =
        assertEquals("Add a photo of the surroundings.", blockReason(LogStep.PHOTOS, form(contextPhoto = null)))
    @Test fun photosStepPassesWithBothPhotos() = assertNull(blockReason(LogStep.PHOTOS, form()))
    @Test fun whereStepNeedsHabitat() = assertEquals("Choose where it is growing.", blockReason(LogStep.WHERE, form(habitat = null)))
    @Test fun namedPersonNeedsConsent() = assertEquals(
        "Tick the box to confirm they agreed to be named.",
        blockReason(LogStep.KNOWLEDGE, form(shareUse = true, claim = "fever", useSource = UseSource.OTHER, sourcePerson = "Aki Gindung")),
    )
    @Test fun knowledgeStepIsOptional() = assertNull(blockReason(LogStep.KNOWLEDGE, form()))

    // Sharing a traditional use: the use, then where it was learned, then (only for someone else) who and consent.
    @Test fun sharedUseNeedsText() = assertEquals(
        "Describe the traditional use, or tap \"Don't share a use\".",
        blockReason(LogStep.KNOWLEDGE, form(shareUse = true)),
    )
    @Test fun sharedUseNeedsSource() = assertEquals(
        "Choose where you learned this use.",
        blockReason(LogStep.KNOWLEDGE, form(shareUse = true, claim = "fever")),
    )
    @Test fun ownKnowledgeNeedsNoHolder() =
        assertNull(blockReason(LogStep.KNOWLEDGE, form(shareUse = true, claim = "fever", useSource = UseSource.SELF)))
    @Test fun someoneElseNeedsAName() = assertEquals(
        "Enter the name of the person who shared it.",
        blockReason(LogStep.KNOWLEDGE, form(shareUse = true, claim = "fever", useSource = UseSource.OTHER)),
    )
    @Test fun someoneElseWithNameAndConsentPasses() = assertNull(
        blockReason(LogStep.KNOWLEDGE, form(shareUse = true, claim = "fever", useSource = UseSource.OTHER, sourcePerson = "Aki", consent = true)),
    )
    // Text left behind after "Don't share a use", or a name left after switching to "my own knowledge", is not sent.
    @Test fun cancelledUseIsNotSent() = assertEquals("", claimToSend(form(shareUse = false, claim = "fever")))
    @Test fun ownKnowledgeSendsNoHolder() = assertEquals(
        "", sourcePersonToSend(form(shareUse = true, claim = "fever", useSource = UseSource.SELF, sourcePerson = "Aki")),
    )
    @Test fun someoneElseSendsHolder() = assertEquals(
        "Aki", sourcePersonToSend(form(shareUse = true, claim = "fever", useSource = UseSource.OTHER, sourcePerson = " Aki ")),
    )
    // The Send step re-checks everything, so nothing incomplete can be sent by jumping steps.
    @Test fun sendStepRechecksEarlierSteps() = assertEquals("Choose where it is growing.", blockReason(LogStep.SEND, form(habitat = null)))

    @Test fun gardenPlantIsNotMapped() = assertFalse(willBeMapped(PhotoSource.CAMERA, fix(), "garden_pot"))
    @Test fun galleryPhotoIsNotMapped() = assertFalse(willBeMapped(PhotoSource.GALLERY, fix(), "forest"))
    @Test fun photoWithoutFixIsNotMapped() = assertFalse(willBeMapped(PhotoSource.CAMERA, null, "forest"))
    @Test fun wildCameraPhotoWithFixCanBeMapped() = assertTrue(willBeMapped(PhotoSource.CAMERA, fix(), "forest"))
}
