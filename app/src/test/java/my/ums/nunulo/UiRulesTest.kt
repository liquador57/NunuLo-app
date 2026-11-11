package my.ums.nunulo

import my.ums.nunulo.ui.components.confidenceWords
import my.ums.nunulo.ui.components.sightingStatusText
import org.junit.Assert.assertEquals
import org.junit.Test

/** The plain words the app shows for a sighting's status and for an AI confidence. */
class UiRulesTest {
    @Test fun pendingReadsAsWaiting() = assertEquals("Waiting for an expert", sightingStatusText("pending", null))
    @Test fun wildConfirmedIsOnTheMap() = assertEquals("Confirmed · on the map", sightingStatusText("confirmed", true))
    @Test fun cultivatedConfirmedIsNotMapped() =
        assertEquals("Confirmed · cultivated, not mapped", sightingStatusText("confirmed", false))
    @Test fun oldConfirmedHasPlainLabel() = assertEquals("Confirmed", sightingStatusText("confirmed", null))
    @Test fun retakeReadsAsRetakeNeeded() = assertEquals("Retake needed", sightingStatusText("retake_requested", null))
    @Test fun rejectedReadsAsNotAccepted() = assertEquals("Not accepted", sightingStatusText("rejected", null))
    @Test fun highConfidenceWords() = assertEquals("Very likely", confidenceWords(0.85))
    @Test fun mediumConfidenceWords() = assertEquals("Likely", confidenceWords(0.5))
    @Test fun lowConfidenceWords() = assertEquals("Possible", confidenceWords(0.49))
}
