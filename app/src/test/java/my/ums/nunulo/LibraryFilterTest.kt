package my.ums.nunulo

import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.LibraryFilter
import my.ums.nunulo.data.repository.applyFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFilterTest {
    private fun plant(id: Long, category: String, part: String?, tags: String?) = PlantEntity(
        id = id, scientificName = "S$id", localName = "L$id", commonName = null, family = null, category = category,
        partUsed = part, preparation = null, illnessTreated = null, warnings = null, imageUrl = null, imageCredit = null,
        synonyms = null, isSensitive = false, isSample = false, ailmentTags = tags,
    )

    private val shrub = plant(1, "Shrub", "Young leaves", "Digestive, Pain & fever")
    private val tree = plant(2, "Tree", "Root; bark", "Blood pressure")
    private val herb = plant(3, "Herb", "Rhizome", null)
    private val all = listOf(shrub, tree, herb)

    @Test fun categoryKeepsOnlyThatType() =
        assertEquals(listOf(shrub), applyFilter(all, LibraryFilter(category = "shrub")))

    @Test fun leafMatchesLeavesButNotRoot() =
        assertEquals(listOf(shrub), applyFilter(all, LibraryFilter(part = "Leaf")))

    @Test fun ailmentMatchesOneOfSeveralTags() =
        assertEquals(listOf(shrub), applyFilter(all, LibraryFilter(ailment = "Digestive")))

    @Test fun filtersCombineWithAnd() {
        assertEquals(listOf(tree), applyFilter(all, LibraryFilter(category = "Tree", part = "Bark", ailment = "Blood pressure")))
        assertTrue(applyFilter(all, LibraryFilter(category = "Tree", part = "Leaf")).isEmpty())
    }

    @Test fun filterMatchingNothingIsEmpty() =
        assertTrue(applyFilter(all, LibraryFilter(ailment = "Respiratory")).isEmpty())

    @Test fun emptyFilterKeepsEverything() = assertEquals(all, applyFilter(all, LibraryFilter()))
}
