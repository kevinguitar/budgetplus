@file:OptIn(InternalComposeUiApi::class)

package com.kevlina.budgetplus.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.TextInputContainer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.uikit.LocalTextInputContainer

@Composable
internal actual fun MarkedTextCrashFix(content: @Composable () -> Unit) {
    val container = LocalTextInputContainer.current
    val safeContainer = remember(container) { MarkedTextSafeContainer(container) }
    CompositionLocalProvider(LocalTextInputContainer provides safeContainer, content = content)
}

private class MarkedTextSafeContainer(
    private val container: TextInputContainer,
) : TextInputContainer by container {

    override fun createTextInput(delegate: TextInputContainer.Delegate): TextInputContainer.Holder =
        container.createTextInput(MarkedTextSafeDelegate(delegate))
}

/**
 * Compose only uses this delegate while the field isn't being edited. When the field loses focus,
 * UIKit may still clear the marked text with an empty string, and [delegate] throws on that.
 * Ignore marked text here, the same way as the fix in Compose does.
 */
private class MarkedTextSafeDelegate(
    delegate: TextInputContainer.Delegate,
) : TextInputContainer.Delegate by delegate {

    override val markedTextRange: TextRange? get() = null

    override fun setMarkedText(markedText: String?, selectedRange: TextRange) = Unit

    override fun unmarkText() = Unit
}
