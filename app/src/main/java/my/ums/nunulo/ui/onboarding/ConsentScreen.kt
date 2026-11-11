package my.ums.nunulo.ui.onboarding

import my.ums.nunulo.ui.theme.NunuType
import my.ums.nunulo.ui.theme.MIN_TOUCH
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// First screen on a new install. The user must tick both boxes before continuing; NunuLoNavHost then records the
// acceptance in ConsentStore so this screen is never shown again on this device.

/** First-launch safety notice and knowledge-holder consent (shown once per device). */
@Composable
fun ConsentScreen(onAccept: () -> Unit) {
    // rememberSaveable keeps the ticks when the screen is rotated.
    var notAdvice by rememberSaveable { mutableStateOf(false) }
    var credit by rememberSaveable { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Before you start")
        Text(
            "NunuLo helps you identify plants and learn what published research says about them.",
            color = NunuColors.TextSecondary, style = NunuType.body,
        )
        Callout(
            Icons.Filled.Warning, "Not medical advice",
            "Never eat or use a plant based on this app alone. Speak to a qualified health practitioner first.",
            NunuColors.DangerSoft, NunuColors.Danger,
        )
        Callout(
            Icons.Filled.Groups, "Respect knowledge holders",
            "If an elder or healer shares a plant name or use with you, ask their permission and credit them when you submit it.",
            NunuColors.PrimarySoft, NunuColors.Primary,
        )
        SectionCard {
            ConsentRow("I understand NunuLo is not medical advice", notAdvice) { notAdvice = it }
            ConsentRow("I will ask permission and credit knowledge holders", credit) { credit = it }
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton("I agree, continue", onClick = onAccept, enabled = notAdvice && credit)
    }
}

/** One checkbox with its sentence. */
@Composable
private fun ConsentRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        // The whole row is the tap target, not just the small box, and it is at least 48 dp tall.
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 10.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(text, style = NunuType.body)
    }
}
