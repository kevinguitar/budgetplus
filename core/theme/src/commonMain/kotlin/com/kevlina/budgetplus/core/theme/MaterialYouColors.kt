package com.kevlina.budgetplus.core.theme

import kotlinx.coroutines.flow.Flow

/**
 * Whether the system dynamic colors (Material You) are available, i.e. Android 12+.
 */
internal expect val isMaterialYouSupported: Boolean

/**
 * Resolves the [ColorTone.MaterialYou] colors from the system dynamic colors.
 */
interface MaterialYouColorsProvider {

    /**
     * @return the current Material You colors, null if they aren't supported on the device.
     */
    fun resolve(): ThemeColors?

    /**
     * Emits when the system colors may have changed, e.g. the user changed the wallpaper.
     */
    val updates: Flow<Unit>
}
