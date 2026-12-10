package my.ums.nunulo

import my.ums.nunulo.ui.Routes
import my.ums.nunulo.ui.isTabSwitch
import my.ums.nunulo.ui.theme.Motion
import my.ums.nunulo.ui.theme.rowEnterDelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The motion rules the student approved: quick, calm, exits faster than entrances. */
class MotionTest {
    @Test
    fun onlyTheFirstFiveRowsAnimateWithA25msStagger() {
        assertEquals(0, rowEnterDelay(0))
        assertEquals(100, rowEnterDelay(4))
        assertNull(rowEnterDelay(5))
        assertNull(rowEnterDelay(40))
    }

    @Test
    fun leavingIsFasterThanArriving() {
        assertTrue(Motion.SCREEN_OUT < Motion.SCREEN_IN)
    }

    @Test
    fun nothingButTheIdentifyBarIsLongerThanAQuarterSecond() {
        val all = listOf(
            Motion.PRESS, Motion.SCREEN_IN, Motion.SCREEN_OUT, Motion.TAB, Motion.PHOTO, Motion.ROW,
            Motion.CHIP, Motion.STATUS, Motion.SHEET,
        )
        assertTrue(all.all { it <= 250 })
        assertEquals(350, Motion.BAR)
    }

    // Moving between bottom tabs only crossfades; opening a screen on top of a tab slides.
    @Test
    fun tabToTabIsASwitchButOpeningAScreenIsNot() {
        assertTrue(isTabSwitch(Routes.HOME, Routes.LIBRARY))
        assertTrue(isTabSwitch(Routes.MAP, Routes.EXPERT))
        assertFalse(isTabSwitch(Routes.LIBRARY, Routes.NOTIFICATIONS))
        assertFalse(isTabSwitch(null, Routes.HOME))
    }
}
