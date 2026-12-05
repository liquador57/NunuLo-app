package my.ums.nunulo

import my.ums.nunulo.ui.admin.newSourceError
import my.ums.nunulo.data.remote.ReviewContext
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.ui.admin.dbMessage
import my.ums.nunulo.ui.expert.ReviewFlag
import my.ums.nunulo.ui.expert.reviewFlags
import my.ums.nunulo.ui.expert.nearestRecordText
import my.ums.nunulo.ui.home.countOf
import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.data.remote.OwnWaiting
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.data.repository.escapeLike
import my.ums.nunulo.data.repository.photoRotation
import my.ums.nunulo.ui.admin.parseSourceYear
import my.ums.nunulo.ui.auth.signInErrors
import my.ums.nunulo.ui.expert.QueueTab
import my.ums.nunulo.ui.expert.emptyQueueText
import my.ums.nunulo.ui.expert.ownWaitingText
import my.ums.nunulo.ui.expert.validateExpertForm
import my.ums.nunulo.ui.home.countText
import my.ums.nunulo.ui.profileToShow
import my.ums.nunulo.ui.sightings.localNameToSuggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Bugs found when every module was checked on 4 December 2026, so they cannot come back. */
class ModuleCheckFixesTest {

    // The expert's own submission was left out of the review queue without any explanation.
    @Test fun ownSightingIsExplained() = assertEquals(
        "1 sighting you sent is waiting for another expert", ownWaitingText(QueueTab.SIGHTINGS, OwnWaiting(sightings = 1)),
    )
    @Test fun ownClaimsAreExplained() = assertEquals(
        "2 claims you sent are waiting for another expert", ownWaitingText(QueueTab.CLAIMS, OwnWaiting(claims = 2)),
    )
    @Test fun nothingOfYoursMeansNoMessage() = assertNull(ownWaitingText(QueueTab.NAMES, OwnWaiting(sightings = 3)))

    // While loading, and after a failed load, the queue said that nothing was waiting.
    @Test fun loadedEmptyQueueSaysSo() = assertEquals("No claims waiting.", emptyQueueText(QueueTab.CLAIMS, loaded = true, failed = false))
    @Test fun loadingQueueSaysLoading() = assertEquals("Loading…", emptyQueueText(QueueTab.SIGHTINGS, loaded = false, failed = false))
    @Test fun failedQueueNeverClaimsToBeEmpty() = assertNull(emptyQueueText(QueueTab.SIGHTINGS, loaded = false, failed = true))
    @Test fun unknownCountIsNotZero() = assertEquals("–", countText(null))
    @Test fun knownCountIsShown() = assertEquals("0", countText(0))

    // These were refused by the database, and the app blamed the internet connection.
    private fun form(title: String = "Dr", evidence: String = "") =
        ExpertForm(title, "Jane Doe", "PhD Botany", "Universiti Malaysia Sabah", "", evidence)
    @Test fun title31IsRefused() = assertEquals("Use 30 characters or fewer for the title.", validateExpertForm(form(title = "a".repeat(31))))
    @Test fun title30Passes() = assertNull(validateExpertForm(form(title = "a".repeat(30))))
    @Test fun proof501IsRefused() = assertEquals("Use 500 characters or fewer for the proof.", validateExpertForm(form(evidence = "a".repeat(501))))
    @Test fun proof500Passes() = assertNull(validateExpertForm(form(evidence = "a".repeat(500))))

    // Signing up had no name limit, although renaming did.
    @Test fun longNameIsRefusedAtSignUp() = assertEquals(
        "Use 40 characters or fewer.", signInErrors(isRegister = true, name = "a".repeat(41), email = "a@b.my", password = "12345678").name,
    )

    // A space after the library's own name was sent to the experts as a new local name.
    @Test fun sameNameWithSpaceIsNotSuggested() = assertNull(localNameToSuggest("Misai kucing ", "Misai kucing"))
    @Test fun sameNameInCapitalsIsNotSuggested() = assertNull(localNameToSuggest("MISAI KUCING", "Misai kucing"))
    @Test fun blankNameIsNotSuggested() = assertNull(localNameToSuggest("  ", "Misai kucing"))
    @Test fun newNameIsSuggestedTrimmed() = assertEquals("Kumis kucing", localNameToSuggest(" Kumis kucing ", "Misai kucing"))
    @Test fun plantOutsideTheLibraryHasNoName() = assertNull(localNameToSuggest("Kumis kucing", null))

    // Adding a source accepted years up to 2100; editing one did not.
    @Test fun futureYearIsRefused() = assertNull(parseSourceYear("2027", currentYear = 2026))
    @Test fun thisYearPasses() = assertEquals(2026, parseSourceYear(" 2026 ", currentYear = 2026))
    @Test fun yearBefore1800IsRefused() = assertNull(parseSourceYear("1799", currentYear = 2026))
    @Test fun wordsAreNotAYear() = assertNull(parseSourceYear("n.d.", currentYear = 2026))

    // Portrait photos store "rotate me" in the file (EXIF); re-encoding dropped it, so they were uploaded sideways.
    @Test fun uprightPhotoIsNotTurned() = assertEquals(0f, photoRotation(1))
    @Test fun portraitPhotoIsTurned() = assertEquals(90f, photoRotation(6))
    @Test fun upsideDownPhotoIsTurned() = assertEquals(180f, photoRotation(3))
    @Test fun otherPortraitPhotoIsTurned() = assertEquals(270f, photoRotation(8))
    @Test fun missingOrientationIsNotTurned() = assertEquals(0f, photoRotation(0))

    // Searching for "%" matched every plant.
    @Test fun searchSymbolsAreLiteral() = assertEquals("50!% a!_b !!", escapeLike("50% a_b !"))

    // Opening the app offline showed a signed-in expert as "Guest" with the citizen tabs.
    private val expert = ProfileDto("e1", "Jane", "expert")
    private val other = ProfileDto("c1", "Ali", "citizen")
    @Test fun offlineStartUsesTheSavedProfile() = assertEquals(expert, profileToShow("e1", fetched = null, current = null, saved = expert))
    @Test fun freshProfileWins() = assertEquals("admin", profileToShow("e1", expert.copy(role = "admin"), expert, expert)?.role)
    @Test fun anotherAccountsProfileIsNeverUsed() = assertNull(profileToShow("e1", fetched = null, current = other, saved = other))
    @Test fun expiredTokenHidesTheIdButKeepsTheProfile() = assertEquals(expert, profileToShow(null, null, null, expert))

    // The review screen said "No published record" when no species was chosen, and when the request had failed.
    private val bareSighting = SightingRow(
        id = 1, userId = "u", plantId = null, latitude = 6.0, longitude = 116.5, imagePath = "u/p.jpg",
        apiSpecies = "Centella asiatica", status = "pending", createdAt = "2026-12-04T00:00:00Z",
        photoSource = "camera", locationSource = "gps_at_capture", contextImagePath = "u/c.jpg",
    )
    @Test fun unknownRecordsAreNotNoRecords() = assertEquals(emptyList<ReviewFlag>(), reviewFlags(bareSighting, null, null))
    @Test fun noSpeciesAsksForOne() = assertEquals(
        "Choose a species to compare with published records", nearestRecordText(false, true, null, failed = false),
    )
    @Test fun failedRecordsSaySo() = assertEquals("Could not load the published records", nearestRecordText(true, true, null, failed = true))
    @Test fun emptyRecordsSaySo() = assertEquals("No published record for this species", nearestRecordText(true, true, ReviewContext(), failed = false))

    // Offline, saving a review showed the server's web address and a technical error.
    @Test fun technicalErrorIsReplaced() = assertEquals("Try again.", dbMessage(Exception("HTTP request to https://x.co/rpc failed"), "Try again."))
    @Test fun refusalIsShown() = assertEquals("Sighting is not pending", dbMessage(Exception("Sighting is not pending\nURL: https://x.co"), "Try again."))

    @Test fun oneClaimIsSingular() = assertEquals("1 claim", countOf(1, "claim"))
    @Test fun unknownCountIsADash() = assertEquals("– claims", countOf(null, "claim"))

    // A future year for a new source showed its message at the end of the form, so the tap seemed to do nothing.
    @Test fun futureSourceYearSaysTheRange() = assertEquals(
        "Enter the year it was published, from 1800 to 2026.", newSourceError("A", "T", "2027", currentYear = 2026),
    )
    @Test fun goodSourcePasses() = assertNull(newSourceError("A", "T", "2020", currentYear = 2026))
}
