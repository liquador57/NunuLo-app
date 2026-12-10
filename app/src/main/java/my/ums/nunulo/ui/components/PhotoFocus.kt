package my.ums.nunulo.ui.components

import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment

// Where a library photo is cropped. Each library plant can carry a focus value (verified_plants.image_focus_y):
// how far down the photo the plant sits, 0 = top edge, 1 = bottom edge. A square crop then keeps the plant in view
// instead of cutting through the middle of the picture. User photos have no focus and stay centred.

/** The crop alignment for a photo whose plant sits at [focusY] (0 top – 1 bottom); null means the centre. */
fun photoAlignment(focusY: Float?): Alignment {
    if (focusY == null) return Alignment.Center
    val y = focusY.coerceIn(0f, 1f)
    return BiasAlignment(0f, 2 * y - 1)
}
