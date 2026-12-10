package my.ums.nunulo

import my.ums.nunulo.ui.library.shortCredit
import org.junit.Assert.assertEquals
import org.junit.Test

/** The photo credit under a plant photo keeps author, licence and source, without the long web address. */
class ShortCreditTest {
    @Test
    fun webAddressInBracketsIsDropped() = assertEquals(
        "Shahidul Hasan Roman, CC BY-SA 4.0, via Wikimedia Commons",
        shortCredit("Shahidul Hasan Roman, CC BY-SA 4.0, via Wikimedia Commons (https://commons.wikimedia.org/wiki/File:Centella_(3).jpg)"),
    )

    @Test
    fun creditWithoutAddressIsUnchanged() =
        assertEquals("Jeevan Jose, CC BY-SA 4.0", shortCredit("Jeevan Jose, CC BY-SA 4.0"))
}
