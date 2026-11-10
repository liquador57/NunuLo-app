package my.ums.nunulo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// One way to show "loading / content / empty / error" on every screen that loads data, so the user always sees
// what the app is doing (Nielsen heuristic 1) and always has a way to recover from an error (heuristic 9).

/** The four states a screen that loads data can be in. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Content<T>(val value: T) : LoadState<T>
    /** Nothing to show. [hint] tells the user what to do next, not just that the list is empty. */
    data class Empty(val title: String, val hint: String) : LoadState<Nothing>
    data class Error(val message: String) : LoadState<Nothing>
}

/**
 * Draws [state]: a spinner, the [content], an empty message, or an error with a Retry button
 * (the button only appears when [onRetry] is given).
 */
@Composable
fun <T> StateView(state: LoadState<T>, onRetry: (() -> Unit)? = null, content: @Composable (T) -> Unit) {
    when (state) {
        LoadState.Loading -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
        ) { CircularProgressIndicator() }
        is LoadState.Content -> content(state.value)
        is LoadState.Empty -> Message(state.title, state.hint, isError = false, onRetry = null)
        is LoadState.Error -> Message("Something went wrong", state.message, isError = true, onRetry = onRetry)
    }
}

@Composable
private fun Message(title: String, body: String, isError: Boolean, onRetry: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
        modifier = Modifier.fillMaxWidth().padding(vertical = NunuSpace.xl),
    ) {
        IconCircle(
            if (isError) Icons.Filled.Warning else Icons.Filled.Inbox,
            if (isError) NunuColors.WarningSoft else NunuColors.PrimarySoft,
            if (isError) NunuColors.Warning else NunuColors.Primary,
        )
        Text(title, style = NunuType.heading, textAlign = TextAlign.Center)
        Text(body, style = NunuType.body, color = NunuColors.TextSecondary, textAlign = TextAlign.Center)
        if (onRetry != null) SecondaryButton("Retry", onClick = onRetry)
    }
}
