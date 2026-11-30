package my.ums.nunulo

import my.ums.nunulo.ui.admin.PlantField
import my.ums.nunulo.ui.admin.plantFormErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which fields of the add / edit plant form are wrong, so each message is shown beside its own field. */
class PlantFormRulesTest {
    private fun errors(
        localName: String = "Tuhau", scientificName: String = "Etlingera coccinea", warnings: String = "None recorded in source",
        isSample: Boolean = false, linkedSources: Int = 1, imageUrl: String = "", imageCredit: String = "",
        imageFocus: String = "",
    ) = plantFormErrors(localName, scientificName, warnings, isSample, linkedSources, imageUrl, imageCredit, imageFocus)

    @Test fun completeFormHasNoErrors() = assertTrue(errors().isEmpty())

    @Test fun everyMissingRequiredFieldIsReportedAtOnce() = assertEquals(
        setOf(PlantField.LOCAL_NAME, PlantField.SCIENTIFIC_NAME, PlantField.WARNINGS, PlantField.SOURCES),
        errors(localName = " ", scientificName = "", warnings = "", linkedSources = 0).keys,
    )

    // A sample entry is the one case allowed without a published source.
    @Test fun sampleEntryNeedsNoSource() = assertTrue(errors(isSample = true, linkedSources = 0).isEmpty())

    @Test fun photoLinkMustBeHttps() =
        assertEquals(setOf(PlantField.IMAGE_URL), errors(imageUrl = "http://example.com/a.jpg", imageCredit = "A, CC BY").keys)

    @Test fun photoNeedsACredit() =
        assertEquals(setOf(PlantField.IMAGE_CREDIT), errors(imageUrl = "https://example.com/a.jpg").keys)

    // The photo focus is optional; when given it must be a number from 0 (top) to 1 (bottom).
    @Test fun photoFocusIsOptional() = assertTrue(errors(imageFocus = "").isEmpty())

    @Test fun photoFocusInRangeIsAccepted() = assertTrue(errors(imageFocus = "0.88").isEmpty())

    @Test fun photoFocusOutOfRangeOrNotANumberIsRejected() {
        assertEquals(setOf(PlantField.IMAGE_FOCUS), errors(imageFocus = "1.5").keys)
        assertEquals(setOf(PlantField.IMAGE_FOCUS), errors(imageFocus = "top").keys)
    }
}
