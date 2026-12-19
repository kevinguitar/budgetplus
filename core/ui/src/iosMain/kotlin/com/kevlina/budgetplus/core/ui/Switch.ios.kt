package com.kevlina.budgetplus.core.ui

import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kevlina.budgetplus.core.theme.LocalAppColors
import com.mohamedrejeb.calf.ui.toggle.CupertinoSwitch
import com.mohamedrejeb.calf.ui.toggle.LiquidGlassSwitch
import com.mohamedrejeb.calf.ui.toggle.LiquidGlassSwitchDefaults
import platform.UIKit.UIDevice

@Composable
actual fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val dark = LocalAppColors.current.dark
    val light = LocalAppColors.current.light

    // AdaptiveSwitch ignores the passed colors on iOS 26 (it hardcodes the green
    // Liquid Glass defaults), so we call the platform switch directly and force the
    // app theme colors for the "on" state.
    if (isIOS26OrAbove()) {
        LiquidGlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = LiquidGlassSwitchDefaults.colors(
                checkedTrackColor = dark,
            ),
            modifier = modifier,
        )
    } else {
        CupertinoSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = light,
                checkedTrackColor = dark,
                uncheckedThumbColor = light,
                uncheckedTrackColor = dark.copy(alpha = 0.3f),
            ),
            modifier = modifier,
        )
    }
}

private fun isIOS26OrAbove(): Boolean {
    val major = UIDevice.currentDevice.systemVersion
        .substringBefore('.')
        .toIntOrNull()
        ?: 0
    return major >= 26
}
