package my.ums.nunulo

import my.ums.nunulo.data.repository.normalizeSpeciesName
import my.ums.nunulo.data.repository.parseList
import my.ums.nunulo.data.repository.reviewPillText
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryRulesTest {
    @Test fun hybridSignIsRemoved() =
        assertEquals("Hibiscus rosa-sinensis", normalizeSpeciesName("Hibiscus × rosa-sinensis"))

    @Test fun extraSpacesAreSqueezed() =
        assertEquals("Costus speciosus", normalizeSpeciesName("  Costus   speciosus "))

    @Test fun listIsTrimmedDedupedAndKeepsOrder() =
        assertEquals(listOf("Root", "leaves"), parseList("Root, leaves,, Root "))

    @Test fun nullListIsEmpty() = assertEquals(emptyList<String>(), parseList(null))

    // Expert sign-off: a demo placeholder's review is never called "Expert-reviewed".
    @Test fun unreviewedPill() = assertEquals("Cited · awaiting expert review", reviewPillText(null, false))
    @Test fun reviewedPill() = assertEquals("Expert-reviewed", reviewPillText("Dr Jane Doe, UMS", false))
    @Test fun demoReviewIsNeverCalledExpertReviewed() =
        assertEquals("Demo review (placeholder)", reviewPillText("Demo expert (placeholder account)", true))
}
