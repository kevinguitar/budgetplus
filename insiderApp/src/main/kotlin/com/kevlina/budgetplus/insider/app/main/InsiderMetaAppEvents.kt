package com.kevlina.budgetplus.insider.app.main

import com.kevlina.budgetplus.core.common.MetaAppEvents
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding

/**
 * The insider app is internal, its sign-ins must not be reported to the Meta ad campaigns.
 */
@ContributesBinding(AppScope::class)
internal object InsiderMetaAppEvents : MetaAppEvents {
    override fun logCompleteRegistration(method: String) = Unit
    override fun logStartTrial(productId: String) = Unit
    override fun logPurchase(productId: String, amount: Double, currency: String) = Unit
}
