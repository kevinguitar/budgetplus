package com.kevlina.budgetplus.core.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import com.mohamedrejeb.calf.ui.gesture.adaptiveClickable

actual fun Modifier.rippleClick(
    color: Color,
    borderless: Boolean,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit,
) = this.composed {
    // Native iOS scaling tap effect.
    adaptiveClickable(onLongClick = onLongClick, onClick = onClick)
}
