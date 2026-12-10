package my.ums.nunulo

import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import my.ums.nunulo.ui.components.photoAlignment
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a library photo is cropped: its focus value (0 = top, 1 = bottom) becomes a vertical alignment. */
class PhotoFocusTest {
    @Test
    fun noFocusMeansCentre() {
        assertEquals(Alignment.Center, photoAlignment(null))
    }

    @Test
    fun focusMapsTopToBottom() {
        assertEquals(BiasAlignment(0f, -1f), photoAlignment(0f))
        assertEquals(0.76f, (photoAlignment(0.88f) as BiasAlignment).verticalBias, 0.001f)
        assertEquals(BiasAlignment(0f, 1f), photoAlignment(1f))
    }

    @Test
    fun outOfRangeIsClamped() {
        assertEquals(BiasAlignment(0f, 1f), photoAlignment(1.7f))
        assertEquals(BiasAlignment(0f, -1f), photoAlignment(-0.2f))
    }
}
