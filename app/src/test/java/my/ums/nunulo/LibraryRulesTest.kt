package my.ums.nunulo

import my.ums.nunulo.data.repository.normalizeSpeciesName
import my.ums.nunulo.data.repository.parseList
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
}
