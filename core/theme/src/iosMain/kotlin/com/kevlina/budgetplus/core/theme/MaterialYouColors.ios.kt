package com.kevlina.budgetplus.core.theme

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal actual val isMaterialYouSupported: Boolean = false

@ContributesBinding(AppScope::class)
internal class IosMaterialYouColorsProvider : MaterialYouColorsProvider {

    override fun resolve(): ThemeColors? = null

    override val updates: Flow<Unit> = emptyFlow()
}
