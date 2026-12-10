package my.ums.nunulo.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.PaddingValues
import my.ums.nunulo.ui.theme.Motion
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import my.ums.nunulo.ui.theme.pressScale
import androidx.compose.runtime.remember
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import my.ums.nunulo.data.repository.ShownName
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Yard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import my.ums.nunulo.ui.theme.MAIN_BUTTON_HEIGHT
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuShapes
import my.ums.nunulo.ui.theme.NunuType

// Small reusable UI building blocks (buttons, header, cards, chips) shared by every screen, so all screens
// look the same. Colours come from NunuColors in the theme package.

private val ButtonHeight = MAIN_BUTTON_HEIGHT
private val ButtonShape = NunuShapes.button
/** Less side padding than Material's 24 dp, so labels fit in half-width buttons. */
private val ButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)

/**
 * A button's words: up to two centred lines with a tight line height. Buttons are at least 56 dp tall and grow
 * for a second line, so a long label in a narrow button (or at a large system font size) is never cut off.
 */
@Composable
private fun ButtonLabel(text: String) {
    Text(
        text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 19.sp,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
}

/** Full-width filled button for the main action on a screen. */

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val press = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = press,
        modifier = modifier.fillMaxWidth().heightIn(min = ButtonHeight).pressScale(press),
        shape = ButtonShape,
        contentPadding = ButtonPadding,
    ) { ButtonLabel(text) }
}

/** Full-width outlined button for a less important action; same size as [PrimaryButton]. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val press = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = press,
        modifier = modifier.fillMaxWidth().heightIn(min = ButtonHeight).pressScale(press),
        shape = ButtonShape,
        border = BorderStroke(1.dp, NunuColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = NunuColors.Surface, contentColor = NunuColors.Text),
        contentPadding = ButtonPadding,
    ) { ButtonLabel(text) }
}

/** Screen title row, with an optional back arrow on the left and optional [actions] (icons) on the right. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }
        Text(title, style = NunuType.title, color = NunuColors.Deep, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Coloured message box used for safety, success and info notices. */
@Composable
fun Callout(
    icon: ImageVector,
    title: String?,
    body: String?,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(background, NunuShapes.leaf(22.dp, 6.dp))
            .padding(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (title != null) Text(title, color = foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (body != null) Text(body, color = foreground, fontSize = 13.sp)
        }
    }
}

/** Small rounded label, e.g. a status or a tag. */
@Composable
fun Pill(text: String, background: Color, foreground: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = foreground,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** A [Pill] with a small icon in front of the words, so its meaning never depends on colour alone. */
@Composable
fun IconPill(icon: ImageVector, text: String, background: Color, foreground: Color, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(14.dp))
        Text(text, color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Chip for a sighting's status: an icon and plain words (see [sightingStatusText]). [isWild] is the expert's
 * wild-or-cultivated decision on a confirmed sighting, or null when there is none.
 */
@Composable
fun StatusChip(status: String, isWild: Boolean? = null) {
    // A change of status (e.g. Waiting → Confirmed) crossfades and settles in from 92 %; no bounce.
    AnimatedContent(
        targetState = status to isWild,
        transitionSpec = {
            (fadeIn(tween(Motion.STATUS, easing = Motion.StandardEasing)) +
                scaleIn(tween(Motion.STATUS, easing = Motion.StandardEasing), initialScale = 0.92f)) togetherWith
                fadeOut(tween(Motion.STATUS / 2))
        },
        label = "status",
    ) { (s, wild) -> StatusChipContent(s, wild) }
}

@Composable
private fun StatusChipContent(status: String, isWild: Boolean?) {
    val text = sightingStatusText(status, isWild)
    when {
        status == "pending" -> IconPill(Icons.Filled.Schedule, text, NunuColors.WarningSoft, NunuColors.Warning)
        status == "confirmed" && isWild == false -> IconPill(Icons.Filled.Yard, text, NunuColors.InfoSoft, NunuColors.Info)
        status == "confirmed" && isWild == true -> IconPill(Icons.Filled.Place, text, NunuColors.SuccessSoft, NunuColors.Success)
        status == "confirmed" -> IconPill(Icons.Filled.CheckCircle, text, NunuColors.SuccessSoft, NunuColors.Success)
        status == "retake_requested" -> IconPill(Icons.Filled.CameraAlt, text, NunuColors.DangerSoft, NunuColors.Danger)
        status == "rejected" -> IconPill(Icons.Filled.Close, text, NunuColors.DangerSoft, NunuColors.Danger)
        else -> Pill(text, NunuColors.Page, NunuColors.Text)
    }
}

/**
 * Square plant thumbnail: the photo at [imageUrl] if there is one, otherwise a leaf icon. [size] is in dp.
 * [alignment] picks which part of the photo the square crop keeps (see photoAlignment).
 */
@Composable
fun LeafThumb(size: Int = 48, imageUrl: String? = null, alignment: Alignment = Alignment.Center) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size.dp).clip(NunuShapes.photo).background(NunuColors.LeafSoft),
    ) {
        Icon(
            Icons.Filled.Eco, contentDescription = null, tint = NunuColors.Primary,
            modifier = Modifier.size((size / 2).dp),
        )
        // The leaf stays underneath as a placeholder while the photo loads (or when offline and not cached).
        if (imageUrl != null) {
            AsyncImage(
                imageUrl, contentDescription = null, alignment = alignment,
                contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** Icon inside a coloured circle; the icon is drawn at 45% of the circle's [size] (in dp). */
@Composable
fun IconCircle(icon: ImageVector, background: Color, tint: Color, size: Int = 56) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size.dp).background(background, CircleShape),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.45f).dp))
    }
}

/** List row for a plant: local name, scientific name (italic) and a short meta line. */
@Composable
fun PlantRow(
    title: String,
    scientificName: String,
    meta: String?,
    imageUrl: String? = null,
    imageAlignment: Alignment = Alignment.Center,
    /** When given, the title follows the plant-name setting (italic, "local name" tag) instead of [title]. */
    name: ShownName? = null,
    onClick: (() -> Unit)?,
) {
    val press = remember { MutableInteractionSource() }
    Card(
        shape = NunuShapes.leaf(),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        border = BorderStroke(1.dp, NunuColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.pressScale(press).clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick)
                } else Modifier,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            LeafThumb(size = 64, imageUrl = imageUrl, alignment = imageAlignment)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (name != null) PlantNameText(name, NunuType.cardTitle) else Text(title, style = NunuType.cardTitle)
                Text(
                    scientificName, style = NunuType.small, color = NunuColors.TextSecondary,
                    fontStyle = if (name?.italic == true) FontStyle.Normal else FontStyle.Italic,
                )
                if (meta != null) Text(meta, style = NunuType.small, color = NunuColors.Primary, fontWeight = FontWeight.Medium)
            }
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NunuColors.TextSecondary)
            }
        }
    }
}

/** White bordered card that stacks its [content] vertically with 8 dp gaps. */
@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        shape = NunuShapes.leaf(),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        border = BorderStroke(1.dp, NunuColors.Border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** White bordered card with no inner padding or gaps; used where the rows bring their own (menus). */
@Composable
fun SectionCardPlain(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        shape = NunuShapes.leaf(),
        colors = CardDefaults.cardColors(containerColor = NunuColors.Surface),
        border = BorderStroke(1.dp, NunuColors.Border),
        modifier = modifier.fillMaxWidth(),
    ) { Column { content() } }
}

/** A small label above its value; a missing or blank value shows "Not recorded". */
@Composable
fun LabelValue(label: String, value: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value?.takeIf { it.isNotBlank() } ?: "Not recorded", fontSize = 16.sp)
    }
}
