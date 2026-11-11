package my.ums.nunulo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The app's look: one fixed light colour palette, rounded corner sizes, one spacing scale and one set of text
// sizes. Screens use NunuColors, NunuSpace and NunuType directly; Material components pick the colours up
// through NunuLoTheme. Keeping these in one place is what makes every screen look the same (Nielsen heuristic 4).

/** Same palette as the Figma prototype's colour variables. */
object NunuColors {
    val Primary = Color(0xFF1F5A3A)
    val PrimarySoft = Color(0xFFE3EFE6)
    val Page = Color(0xFFF6F7F4)
    val Surface = Color(0xFFFFFFFF)
    val Text = Color(0xFF17201B)
    val TextSecondary = Color(0xFF5B675F)
    val Border = Color(0xFFE1E5DF)
    val Warning = Color(0xFF9A5B0B)
    val WarningSoft = Color(0xFFFDF1DE)
    val Danger = Color(0xFFB42318)
    val DangerSoft = Color(0xFFFDE8E6)
    val Success = Color(0xFF1F7A45)
    val SuccessSoft = Color(0xFFE3F3E8)
    val Info = Color(0xFF1D4E89)
    val InfoSoft = Color(0xFFE3EDF9)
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
 * outdoors and for older users.
 */
object NunuType {
    val title = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)
    val heading = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp)
    val bodyStrong = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 13.sp)
}

/** Height of the main buttons: tall enough to hit one-handed outdoors. */
val MAIN_BUTTON_HEIGHT = 56.dp
/** The smallest size any tappable thing may have. */
val MIN_TOUCH = 48.dp

/** Maps the NunuLo palette onto Material 3's colour roles, so built-in components (buttons, fields) match. */
private val colors = lightColorScheme(
    primary = NunuColors.Primary,
    onPrimary = Color.White,
    primaryContainer = NunuColors.PrimarySoft,
    onPrimaryContainer = NunuColors.Primary,
    secondaryContainer = NunuColors.PrimarySoft,
    onSecondaryContainer = NunuColors.Primary,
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

/** Wraps the whole app (see MainActivity) so every screen uses the NunuLo colours and shapes. */
@Composable
fun NunuLoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}
