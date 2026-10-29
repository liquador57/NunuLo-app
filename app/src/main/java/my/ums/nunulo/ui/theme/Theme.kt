package my.ums.nunulo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The app's look: one fixed light colour palette and rounded corner sizes. Screens use NunuColors directly for
// custom colours; Material components pick them up through NunuLoTheme.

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
