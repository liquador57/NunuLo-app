package my.ums.nunulo.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
    // Same as Canvas(modifier), but the paths are built once per size and reused on every redraw.
    Spacer(modifier.drawWithCache {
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
        val rib = Path().apply {
            moveTo(x(0.55f), h * 0.03f)
            cubicTo(x(0.58f), h * 0.35f, x(0.54f), h * 0.70f, x(0.45f), h * 0.98f)
        }
        val ribColor = color.copy(alpha = 1f).darken(0.06f)
        val ribStroke = Stroke(width = 2.dp.toPx())
        onDrawBehind {
            drawPath(leaf, color)
            drawPath(rib, ribColor, style = ribStroke)
        }
    })
}

/**
 * The canopy edge under a header: leaves hanging from the top edge in [color] (the header's colour), each wide
 * where it joins the header and tapering to a point, touching its neighbours so the edge reads as foliage rather
 * than a comb. Tip lengths follow a fixed pattern (18–38 dp), so the edge looks the same on every visit.
 */
@Composable
fun LeafFringe(modifier: Modifier, color: Color) {
    // Same as Canvas(...), but the leaf paths are built once per size and reused on every redraw.
    Spacer(modifier.fillMaxWidth().height(40.dp).drawWithCache {
        val unit = 1.dp.toPx()
        // Pairs of (width, length) in dp, repeated across the screen.
        val pattern = listOf(30f to 30f, 24f to 20f, 34f to 38f, 26f to 24f, 30f to 34f, 22f to 18f, 32f to 28f)
        val vein = color.lighten(0.14f)
        val veinStroke = Stroke(width = 1.2f * unit)
        // Each leaf, with its rib on every second one, in drawing order.
        val leaves = mutableListOf<Pair<Path, Path?>>()
        var left = -6 * unit
        var i = 0
        while (left < size.width) {
            val (wDp, lenDp) = pattern[i % pattern.size]
            val w = wDp * unit
            val len = lenDp * unit
            val cx = left + w / 2
            // Leans a little left or right, alternately, so the row looks natural.
            val lean = if (i % 2 == 0) 0.08f else -0.08f
            val leaf = Path().apply {
                moveTo(cx - w / 2, 0f)
                cubicTo(cx - w / 2, len * 0.45f, cx - w * 0.2f, len * 0.80f, cx + w * lean, len)
                cubicTo(cx + w * 0.2f, len * 0.80f, cx + w / 2, len * 0.45f, cx + w / 2, 0f)
                close()
            }
            val rib = if (i % 2 == 1) {
                Path().apply {
                    moveTo(cx, 0f)
                    quadraticTo(cx + w * lean * 0.5f, len * 0.6f, cx + w * lean, len * 0.95f)
                }
            } else null
            leaves += leaf to rib
            left += w - 4 * unit
            i++
        }
        onDrawBehind {
            leaves.forEach { (leaf, rib) ->
                drawPath(leaf, color)
                if (rib != null) drawPath(rib, vein, style = veinStroke)
            }
        }
    })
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

@Preview(widthDp = 390, heightDp = 44)
@Composable
private fun LeafFringePreview() {
    LeafFringe(Modifier, NunuColors.Primary)
}
