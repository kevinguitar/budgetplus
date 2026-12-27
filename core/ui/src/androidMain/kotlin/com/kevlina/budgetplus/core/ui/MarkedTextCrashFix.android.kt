package com.kevlina.budgetplus.core.ui

import androidx.compose.runtime.Composable

@Composable
internal actual fun MarkedTextCrashFix(content: @Composable () -> Unit) = content()
