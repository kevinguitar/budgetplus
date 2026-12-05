package com.kevlina.budgetplus.core.theme.fixtures

import com.kevlina.budgetplus.core.theme.MaterialYouColorsProvider
import com.kevlina.budgetplus.core.theme.ThemeColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class FakeMaterialYouColorsProvider(
    private val colors: ThemeColors? = null,
) : MaterialYouColorsProvider {

    override fun resolve(): ThemeColors? = colors

    override val updates: Flow<Unit> = emptyFlow()
}
