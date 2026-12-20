package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Lets an invisible native input receive the initial tap in Android WebView.
 *
 * Android WebView only opens the soft keyboard for an editable element that receives a direct
 * touch. Compose renders its canvas input in a Shadow DOM and focuses it programmatically, so the
 * first tap on a text field does not bring up the keyboard. This primer turns that tap into a
 * native input focus; once the WebView has accepted an editable focus, Compose's text field can
 * take over normally.
 */
@Composable
internal expect fun WebViewImeFocusPrimer(
    active: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
)
