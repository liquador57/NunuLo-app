package my.ums.nunulo

import my.ums.nunulo.ui.SightingSummary
import my.ums.nunulo.ui.summariseSightings
import my.ums.nunulo.ui.tabLabelsFor
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which bottom-bar tabs each role gets, and the "My sightings" numbers on the citizen's Home. */
class NavRulesTest {
    @Test fun guestTabs() = assertEquals(listOf("Home", "Library", "Scan", "Map", "Me"), tabLabelsFor(null))
    @Test fun citizenTabs() = assertEquals(listOf("Home", "Library", "Scan", "Map", "Me"), tabLabelsFor("citizen"))
    @Test fun expertTabs() = assertEquals(listOf("Home", "Library", "Review", "Map", "Me"), tabLabelsFor("expert"))
    @Test fun adminTabs() = assertEquals(listOf("Home", "Library", "Manage", "Map", "Me"), tabLabelsFor("admin"))

    @Test fun summaryCountsEachStatus() = assertEquals(
        SightingSummary(waiting = 2, retake = 1, confirmed = 3),
        summariseSightings(listOf("pending", "confirmed", "retake_requested", "confirmed", "pending", "confirmed", "rejected")),
    )

    @Test fun emptyListGivesZeros() = assertEquals(SightingSummary(0, 0, 0), summariseSightings(emptyList()))
}
