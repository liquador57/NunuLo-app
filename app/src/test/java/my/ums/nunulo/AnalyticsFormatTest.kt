package my.ums.nunulo

import my.ums.nunulo.ui.admin.formatHours
import my.ums.nunulo.ui.admin.formatPercent
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsFormatTest {
    @Test fun noTurnaroundYet() = assertEquals("—", formatHours(null))
    @Test fun underAnHourShowsMinutes() = assertEquals("45 min", formatHours(0.75))
    @Test fun underTwoDaysShowsHours() = assertEquals("3.5 h", formatHours(3.5))
    @Test fun longerShowsDays() = assertEquals("2.1 days", formatHours(50.0))
    @Test fun noConfirmedSightings() = assertEquals("—", formatPercent(0, 0))
    @Test fun percentWithCounts() = assertEquals("67% (2 of 3)", formatPercent(2, 3))
}
