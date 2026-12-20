package com.kevlina.budgetplus.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.first

/**
 * Focuses [focusRequester] and shows the keyboard when the window that hosts this composition gets
 * focus. Call it inside a dialog's content, because a dialog is its own window.
 *
 * On Android, a dialog window gets focus before its text field starts an input session. The system
 * then sends a hide request for that window (HIDE_UNSPECIFIED_WINDOW). That hide races with the
 * text field's own show requests and sometimes lands last, so the keyboard stays hidden. Asking
 * for the keyboard again one frame later puts the last request after that hide.
 */
@Composable
fun FocusWhenWindowFocused(focusRequester: FocusRequester) {
    val windowInfo = LocalWindowInfo.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(windowInfo, focusRequester) {
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        focusRequester.requestFocus()
        withFrameNanos {}
        keyboardController?.show()
    }
}
