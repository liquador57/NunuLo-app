package my.ums.nunulo.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

// Botanical decoration for the 2.1.0 "rainforest" look: a big pale leaf for page corners and a fringe of hanging
// leaves under the green Home header. Both are plain drawings with no meaning for screen readers, and screens only
// place them in corners or behind headers, never behind body text.

/**
 * One large leaf with its midrib, filling [modifier]'s size (give it e.g. `Modifier.size(140.dp)`).
 * The tip points up and the leaf leans right; [mirrored] makes it lean left.
 */
@Composable
fun LeafCorner(modifier: Modifier, color: Color = NunuColors.LeafSoft, mirrored: Boolean = false) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // x as a fraction of the width, flipped when mirrored.
        fun x(f: Float) = (if (mirrored) 1f - f else f) * w
        val leaf = Path().apply {
            moveTo(x(0.55f), 0f)
            cubicTo(x(1.05f), h * 0.25f, x(0.95f), h * 0.80f, x(0.45f), h)
            cubicTo(x(0.05f), h * 0.70f, x(0.10f), h * 0.25f, x(0.55f), 0f)
            close()
        }
        drawPath(leaf, color)
        val rib = Path().apply {
            moveTo(x(0.55f), h * 0.03f)
            cubicTo(x(0.58f), h * 0.35f, x(0.54f), h * 0.70f, x(0.45f), h * 0.98f)
        }
        drawPath(rib, color.copy(alpha = 1f).darken(0.06f), style = Stroke(width = 2.dp.toPx()))
    }
}

/**
 * A row of leaves hanging from the top edge, in [color] (the header's colour), so a header seems to end in foliage.
 * It fills its width; its height is the longest leaf (about 52 dp). Leaf lengths follow a fixed pattern, so the
 * fringe looks the same on every visit.
 */
@Composable
fun LeafFringe(modifier: Modifier, color: Color) {
    Canvas(modifier.fillMaxWidth().height(54.dp)) {
        val unit = 1.dp.toPx()
        // A thin band joins the leaves to the header above.
        drawRect(color, size = size.copy(height = 4 * unit))
        // Pairs of (width, length) in dp, repeated across the screen.
        val pattern = listOf(16f to 42f, 16f to 52f, 12f to 32f, 16f to 46f, 10f to 28f, 18f to 50f, 12f to 30f)
        val vein = color.lighten(0.12f)
        var left = -4 * unit
        var i = 0
        while (left < size.width) {
            val (wDp, lenDp) = pattern[i % pattern.size]
            val lw = wDp * unit
            val len = lenDp * unit
            val cx = left + lw / 2
            val leaf = Path().apply {
                moveTo(cx - lw * 0.35f, 0f)
                cubicTo(cx - lw * 0.75f, len * 0.40f, cx - lw * 0.30f, len * 0.85f, cx + lw * 0.10f, len)
                cubicTo(cx + lw * 0.55f, len * 0.60f, cx + lw * 0.55f, len * 0.20f, cx + lw * 0.35f, 0f)
                close()
            }
            drawPath(leaf, color)
            // Every third leaf shows a faint midrib, enough to read as foliage without clutter.
            if (i % 3 == 1) {
                val rib = Path().apply {
                    moveTo(cx, 2 * unit)
                    cubicTo(cx + lw * 0.02f, len * 0.4f, cx + lw * 0.05f, len * 0.75f, cx + lw * 0.10f, len * 0.97f)
                }
                drawPath(rib, vein, style = Stroke(width = 1.2f * unit))
            }
            left += lw + 10 * unit
            i++
        }
    }
}

/** [this] colour moved [amount] (0–1) towards black. */
private fun Color.darken(amount: Float) =
    Color(red * (1 - amount), green * (1 - amount), blue * (1 - amount), alpha)

/** [this] colour moved [amount] (0–1) towards white. */
private fun Color.lighten(amount: Float) =
    Color(red + (1 - red) * amount, green + (1 - green) * amount, blue + (1 - blue) * amount, alpha)

@Preview(widthDp = 160, heightDp = 160)
@Composable
private fun LeafCornerPreview() {
    Box { LeafCorner(Modifier.size(140.dp)) }
}

@Preview(widthDp = 390, heightDp = 60)
@Composable
private fun LeafFringePreview() {
    LeafFringe(Modifier, NunuColors.Primary)
}
