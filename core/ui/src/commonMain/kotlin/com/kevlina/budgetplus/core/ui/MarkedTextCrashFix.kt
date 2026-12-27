package com.kevlina.budgetplus.core.ui

import androidx.compose.runtime.Composable

/**
 * Wrap a `BasicTextField` with this to avoid an iOS crash when the field loses focus while the
 * keyboard is still composing text, e.g. with Zhuyin or Pinyin.
 *
 * TODO: Remove it once Compose Multiplatform is updated to 1.13.1, which has the fix.
 *  https://youtrack.jetbrains.com/issue/CMP-11242
 */
@Composable
internal expect fun MarkedTextCrashFix(content: @Composable () -> Unit)
