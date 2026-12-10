package my.ums.nunulo

import my.ums.nunulo.data.repository.CommonNames
import my.ums.nunulo.data.repository.NameMode
import my.ums.nunulo.data.repository.ShownName
import my.ums.nunulo.data.repository.parseCommonNames
import my.ums.nunulo.data.repository.shownName
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which name a plant shows under each plant-name setting (examples are real library entries). */
class PlantNamesTest {
    @Test
    fun englishAndMalayAreRead() {
        val n = parseCommonNames("Misai kucing (Malay); cat's whiskers, Java tea (English)")
        assertEquals("Cat's whiskers", n.english)
        assertEquals("Misai kucing", n.malay)
    }

    @Test
    fun malaysiaCountsAsMalayAndOtherLabelsAreIgnored() {
        assertEquals(CommonNames(english = null, malay = "Jitang"), parseCommonNames("Tuai (Sabah), jitang (Malaysia)"))
        assertEquals(CommonNames(english = null, malay = "Rabok"), parseCommonNames("Rabok, tukas (Malaysia)"))
    }

    @Test
    fun oddTextNeverCrashes() {
        assertEquals(CommonNames(null, null), parseCommonNames(null))
        assertEquals(CommonNames(null, null), parseCommonNames("just a name"))
        assertEquals("Flax lily", parseCommonNames("  Benjuang (Malaysia) ;  flax lily  (English) ").english)
    }

    @Test
    fun missingEnglishFallsBackToTraditionalWithMarker() {
        assertEquals(
            ShownName("Lintotobou taragang", isFallback = true, italic = false),
            shownName("Lintotobou taragang", "Ficus septica", null, NameMode.ENGLISH),
        )
    }

    @Test
    fun scientificIsItalicAndTraditionalIsLocalName() {
        val noni = "Mengkudu (Malay); noni, Indian mulberry (English)"
        assertEquals(ShownName("Morinda citrifolia", false, true), shownName("Bingkudu", "Morinda citrifolia", noni, NameMode.SCIENTIFIC))
        assertEquals(ShownName("Bingkudu", false, false), shownName("Bingkudu", "Morinda citrifolia", null, NameMode.TRADITIONAL))
        assertEquals(ShownName("Noni", false, false), shownName("Bingkudu", "Morinda citrifolia", noni, NameMode.ENGLISH))
        assertEquals(ShownName("Mengkudu", false, false), shownName("Bingkudu", "Morinda citrifolia", noni, NameMode.MALAY))
    }

    @Test
    fun unknownStoredKeyMeansEnglish() {
        assertEquals(NameMode.ENGLISH, NameMode.fromKey(null))
        assertEquals(NameMode.ENGLISH, NameMode.fromKey("klingon"))
        assertEquals(NameMode.MALAY, NameMode.fromKey("malay"))
    }
}
