package my.ums.nunulo

import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.ui.expert.ReviewFlag
import my.ums.nunulo.ui.expert.canConfirmWild
import my.ums.nunulo.ui.expert.formatDistance
import my.ums.nunulo.ui.expert.reviewFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The warnings an expert sees beside a sighting, and when "Confirm · wild" is allowed. */
class ReviewRulesTest {
    /** A sighting with full evidence: camera photo, captured location, good GPS, surroundings photo, AI guess. */
    private fun row(
        photoSource: String? = "camera",
        locationSource: String? = "gps_at_capture",
        contextImagePath: String? = "u/c.jpg",
        gpsAccuracyM: Double? = 8.0,
        apiSpecies: String? = "Melastoma malabathricum",
        habitat: String? = "forest",
        isMock: Boolean? = false,
    ) = SightingRow(
        id = 1, userId = "u", plantId = 3,
        latitude = if (locationSource == "gps_at_capture") 5.9 else null,
        longitude = if (locationSource == "gps_at_capture") 116.1 else null,
        imagePath = "u/p.jpg", apiSpecies = apiSpecies, status = "pending", createdAt = "2026-11-10T00:00:00Z",
        photoSource = photoSource, locationSource = locationSource, gpsAccuracyM = gpsAccuracyM,
        isMockLocation = isMock, habitat = habitat, contextImagePath = contextImagePath,
    )

    @Test fun cleanSightingHasNoFlags() = assertEquals(emptyList<ReviewFlag>(), reviewFlags(row(), 3_200.0, 12))
    @Test fun farSightingIsFlagged() = assertTrue(ReviewFlag.FAR_FROM_RECORDS in reviewFlags(row(), 25_001.0, 12))
    @Test fun exactly25KmIsNotFar() = assertFalse(ReviewFlag.FAR_FROM_RECORDS in reviewFlags(row(), 25_000.0, 12))
    @Test fun speciesWithoutRecordsIsFlagged() = assertTrue(ReviewFlag.NO_RECORDS in reviewFlags(row(), null, 0))
    @Test fun poorGpsIsFlagged() = assertTrue(ReviewFlag.POOR_GPS in reviewFlags(row(gpsAccuracyM = 101.0), 100.0, 5))
    @Test fun gpsOfExactly100mIsNotPoor() = assertFalse(ReviewFlag.POOR_GPS in reviewFlags(row(gpsAccuracyM = 100.0), 100.0, 5))
    @Test fun mockLocationIsFlagged() = assertTrue(ReviewFlag.MOCK_LOCATION in reviewFlags(row(isMock = true), 100.0, 5))
    @Test fun gardenAnswerIsFlagged() = assertTrue(ReviewFlag.GARDEN_DECLARED in reviewFlags(row(habitat = "garden_pot"), 100.0, 5))

    @Test fun everyEvidenceGapIsFlagged() = assertEquals(
        setOf(ReviewFlag.GALLERY_PHOTO, ReviewFlag.NO_LOCATION, ReviewFlag.NO_SURROUNDINGS_PHOTO, ReviewFlag.NO_AI_CHECK, ReviewFlag.NO_RECORDS),
        reviewFlags(row(photoSource = "gallery", locationSource = "none", contextImagePath = null, apiSpecies = null), null, 0).toSet(),
    )

    // A place the photographer reported is labelled as such, and can never be confirmed as wild (so never mapped).
    @Test fun reportedLocationIsFlaggedAsReported() = assertEquals(
        listOf(ReviewFlag.REPORTED_LOCATION),
        reviewFlags(row(locationSource = "reported"), null, 5).filter { it == ReviewFlag.REPORTED_LOCATION || it == ReviewFlag.NO_LOCATION },
    )
    @Test fun reportedLocationCannotBeWild() =
        assertFalse(canConfirmWild(row(locationSource = "reported").copy(latitude = 5.9, longitude = 116.1)))

    // A sighting sent by the 1.2.0 app has no capture details at all.
    @Test fun legacySightingCannotBeWild() =
        assertFalse(canConfirmWild(row(photoSource = null, locationSource = null, contextImagePath = null)))
    @Test fun sightingWithoutSurroundingsCannotBeWild() = assertFalse(canConfirmWild(row(contextImagePath = null)))
    @Test fun fullEvidenceCanBeWild() = assertTrue(canConfirmWild(row()))

    @Test fun shortDistanceInMetres() = assertEquals("850 m", formatDistance(850.0))
    @Test fun longDistanceInKilometres() = assertEquals("3.2 km", formatDistance(3_200.0))
    @Test fun veryLongDistanceHasNoDecimal() = assertEquals("120 km", formatDistance(120_400.0))
}
