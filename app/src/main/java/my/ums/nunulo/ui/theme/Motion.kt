package my.ums.nunulo.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// The app's motion, in one place (spec §5, docs/superpowers/specs/2026-12-01-ui-revamp-design.md).
// Movement happens only when the user does something; nothing loops or sways on its own (the one exception is the
// pulsing leaf while a photo is being identified). Everything is short, uses the same Material 3 curves, never
// overshoots, and leaving is always quicker than arriving. Compose follows the phone's "remove animations"
// setting by itself (it scales every duration by the system animator scale), so that needs no code here.

/** Durations in milliseconds, curves and distances for every animation in the app. */
object Motion {
    /** A button, card or tile shrinking slightly under the finger. */
    const val PRESS = 80
    const val PRESS_SCALE = 0.98f
    /** A screen opening (fade + short slide up). */
    const val SCREEN_IN = 200
    /** Going back: the reverse, quicker. */
    const val SCREEN_OUT = 160
    /** Switching bottom tabs: crossfade only. */
    const val TAB = 120
    /** A photo opening full screen from where it was tapped. */
    const val PHOTO = 250
    /** One list row fading in. */
    const val ROW = 180
    /** Gap between the first rows of a list fading in. */
    const val ROW_STAGGER = 25
    /** How many rows at the top of a list fade in; later rows appear at once. */
    const val ROW_STAGGER_MAX = 5
    /** The identify confidence bar filling up. */
    const val BAR = 350
    /** Chips, filters and the name setting changing colour or text. */
    const val CHIP = 120
    /** A sighting's status chip changing. */
    const val STATUS = 200
    /** The map's info card sliding up. */
    const val SHEET = 200
    /** How far a screen or row slides while it fades in, in dp. */
    const val SLIDE_DP = 12

    /** Material 3 "emphasized decelerate": for things arriving. */
    val EnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Material 3 "emphasized accelerate": for things leaving. */
    val ExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    /** Material 3 "standard": for small changes in place. */
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

/** How long list row [index] waits before fading in: 25 ms apart for the first five rows, none for the rest. */
fun rowEnterDelay(index: Int): Int? =
    if (index in 0 until Motion.ROW_STAGGER_MAX) index * Motion.ROW_STAGGER else null

/**
 * Shrinks the element to 98 % while [interaction] reports a press, and lets it go back when released.
 * Pass the same interaction source to the element's click handling.
 */
fun Modifier.pressScale(interaction: InteractionSource): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) Motion.PRESS_SCALE else 1f,
        animationSpec = tween(Motion.PRESS, easing = Motion.StandardEasing),
        label = "press",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Fades list row [index] in with a short rise when the list first appears. Only while [intro] is true (the list's
 * first moments), so rows scrolled back into view later do not animate again.
 */
@Composable
fun Modifier.rowEnter(index: Int, intro: Boolean): Modifier {
    val wait = rowEnterDelay(index)
    if (!intro || wait == null) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(wait.toLong())
        progress.animateTo(1f, tween(Motion.ROW, easing = Motion.EnterEasing))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * Motion.SLIDE_DP.dp.toPx()
    }
}

/** True for the first moments after a list appears: [Modifier.rowEnter] animates only then. */
@Composable
fun rememberListIntro(): Boolean {
    var intro by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay((Motion.ROW_STAGGER_MAX * Motion.ROW_STAGGER + Motion.ROW).toLong())
        intro = false
    }
    return intro
}
