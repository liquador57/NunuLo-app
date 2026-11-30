package my.ums.nunulo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.R

// The app's look: one fixed light colour palette, the leaf-tip shapes, one spacing scale and one set of text
// sizes. Screens use NunuColors, NunuShapes, NunuSpace and NunuType directly; Material components pick the colours
// and fonts up through NunuLoTheme. Keeping these in one place is what makes every screen look the same
// (Nielsen heuristic 4). Version 2.1.0 "rainforest" look: docs/superpowers/specs/2026-12-01-ui-revamp-design.md.

/** The NunuLo palette: forest greens on a warm paper page, one warm "sun" accent. */
object NunuColors {
    val Primary = Color(0xFF1F5A3A)
    /** Darker green for headings on light backgrounds. */
    val Deep = Color(0xFF123D27)
    val PrimarySoft = Color(0xFFE3EFE6)
    /** Pale leaf green for tiles, chips and decoration. */
    val LeafSoft = Color(0xFFE6F0DF)
    /** Pale sand for the second tile colour (Map, Plant names). */
    val Sand = Color(0xFFF3E6CC)
    /** The one warm accent (the Identify icon tile). */
    val Sun = Color(0xFFE8B04A)
    /** Warm paper page background. */
    val Page = Color(0xFFF7F4EC)
    val Surface = Color(0xFFFFFFFF)
    val Text = Color(0xFF17201B)
    val TextSecondary = Color(0xFF4F5B53)
    val Border = Color(0xFFE4E0D3)
    val Warning = Color(0xFF9A5B0B)
    val WarningSoft = Color(0xFFFDF1DE)
    val Danger = Color(0xFFB42318)
    val DangerSoft = Color(0xFFFDE8E6)
    val Success = Color(0xFF1F7A45)
    val SuccessSoft = Color(0xFFE3F3E8)
    val Info = Color(0xFF1D4E89)
    val InfoSoft = Color(0xFFE3EDF9)
}

/**
 * The two bundled fonts (SIL Open Font Licence, see assets/licenses). Bundled rather than downloaded so the app
 * looks the same offline in the field. Both are variable fonts; each weight is one setting of the weight axis.
 */
@OptIn(ExperimentalTextApi::class)
object NunuFonts {
    /** Fraunces, a soft serif for titles and plant names. */
    val Display = FontFamily(
        Font(R.font.fraunces, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.fraunces, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.fraunces, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    )

    /** Inter, a clear sans-serif for everything else. */
    val Body = FontFamily(
        Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    )
}

/**
 * The "leaf-tip" shapes. Leaf corners go on text cards, tiles and main buttons only; anything that frames a plant
 * photo or a map uses [photo], so no part of the plant is cut off; chips and fields are plain [pill]s.
 */
object NunuShapes {
    /**
     * A leaf: two opposite corners round ([big]) and two tight ([small]). Normally top-start and bottom-end are
     * round; [mirrored] swaps that, so two tiles side by side can face each other.
     */
    fun leaf(big: Dp = 28.dp, small: Dp = 6.dp, mirrored: Boolean = false): RoundedCornerShape =
        if (mirrored) RoundedCornerShape(topStart = small, topEnd = big, bottomEnd = small, bottomStart = big)
        else RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small)

    /** Main action buttons: a pill with one tight bottom-start corner, like a leaf tip. */
    val button = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 28.dp, bottomStart = 6.dp)

    /** Frames for plant photos and maps: plain, gently rounded, never a leaf mask. */
    val photo = RoundedCornerShape(16.dp)

    /** Chips, tags, search fields and dropdowns. */
    val pill = RoundedCornerShape(50)
}

/** The only gaps and paddings screens use, so spacing is the same everywhere. */
object NunuSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

/**
 * The only text sizes screens use. Body text is 16 sp and the smallest text is 13 sp, so the app stays readable
 * outdoors and for older users. Titles use the Fraunces serif; everything else uses Inter.
 */
object NunuType {
    /** Big serif names: the plant on its profile and on the identify result. */
    val display = TextStyle(fontFamily = NunuFonts.Display, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    /** The user's name on the Home header. */
    val displayMedium = TextStyle(fontFamily = NunuFonts.Display, fontSize = 34.sp, fontWeight = FontWeight.Medium)
    val title = TextStyle(fontFamily = NunuFonts.Display, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    /** Serif card titles ("Identify a plant", plant names in lists). */
    val cardTitle = TextStyle(fontFamily = NunuFonts.Display, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    val heading = TextStyle(fontFamily = NunuFonts.Body, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontFamily = NunuFonts.Body, fontSize = 16.sp)
    val bodyStrong = TextStyle(fontFamily = NunuFonts.Body, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = NunuFonts.Body, fontSize = 13.sp)
    /** Small upper-case section labels ("TRADITIONAL USES", "POSSIBLE MATCHES"). */
    val label = TextStyle(fontFamily = NunuFonts.Body, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
}

/** Height of the main buttons: tall enough to hit one-handed outdoors. */
val MAIN_BUTTON_HEIGHT = 56.dp
/** The smallest size any tappable thing may have. */
val MIN_TOUCH = 48.dp

/** Maps the NunuLo palette onto Material 3's colour roles, so built-in components (buttons, fields) match. */
private val colors = lightColorScheme(
    primary = NunuColors.Primary,
    onPrimary = Color.White,
    primaryContainer = NunuColors.LeafSoft,
    onPrimaryContainer = NunuColors.Deep,
    secondaryContainer = NunuColors.LeafSoft,
    onSecondaryContainer = NunuColors.Deep,
    background = NunuColors.Page,
    onBackground = NunuColors.Text,
    surface = NunuColors.Surface,
    onSurface = NunuColors.Text,
    surfaceVariant = NunuColors.Page,
    onSurfaceVariant = NunuColors.TextSecondary,
    outline = NunuColors.Border,
    outlineVariant = NunuColors.Border,
    error = NunuColors.Danger,
    errorContainer = NunuColors.DangerSoft,
)

/** Material's text styles, all switched to Inter so built-in components (fields, menus, dialogs) match. */
private val typography = Typography().let { base ->
    Typography(
        displayLarge = base.displayLarge.copy(fontFamily = NunuFonts.Display),
        displayMedium = base.displayMedium.copy(fontFamily = NunuFonts.Display),
        displaySmall = base.displaySmall.copy(fontFamily = NunuFonts.Display),
        headlineLarge = base.headlineLarge.copy(fontFamily = NunuFonts.Display),
        headlineMedium = base.headlineMedium.copy(fontFamily = NunuFonts.Display),
        headlineSmall = base.headlineSmall.copy(fontFamily = NunuFonts.Display),
        titleLarge = base.titleLarge.copy(fontFamily = NunuFonts.Display),
        titleMedium = base.titleMedium.copy(fontFamily = NunuFonts.Body),
        titleSmall = base.titleSmall.copy(fontFamily = NunuFonts.Body),
        bodyLarge = base.bodyLarge.copy(fontFamily = NunuFonts.Body),
        bodyMedium = base.bodyMedium.copy(fontFamily = NunuFonts.Body),
        bodySmall = base.bodySmall.copy(fontFamily = NunuFonts.Body),
        labelLarge = base.labelLarge.copy(fontFamily = NunuFonts.Body),
        labelMedium = base.labelMedium.copy(fontFamily = NunuFonts.Body),
        labelSmall = base.labelSmall.copy(fontFamily = NunuFonts.Body),
    )
}

/** Wraps the whole app (see MainActivity) so every screen uses the NunuLo colours, fonts and shapes. */
@Composable
fun NunuLoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = NunuShapes.photo,
        ),
        content = content,
    )
}
