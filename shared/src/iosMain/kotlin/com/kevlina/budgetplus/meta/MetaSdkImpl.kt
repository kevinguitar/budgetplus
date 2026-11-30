package com.kevlina.budgetplus.meta

import com.kevlina.budgetplus.core.common.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import platform.AppTrackingTransparency.ATTrackingManager
import platform.AppTrackingTransparency.ATTrackingManagerAuthorizationStatusAuthorized
import platform.Foundation.NSUserDefaults

@ContributesBinding(AppScope::class)
internal class MetaSdkImpl : MetaSdk {

    private val delegate: MetaAppEventsDelegate?
        get() = MetaAppEventsBridge.delegate.also {
            if (it == null) Logger.w("Meta:: MetaAppEventsDelegate isn't registered")
        }

    override val isGdprApplicable: Boolean
        // UMP writes the IAB TCF data into the standard user defaults.
        get() = NSUserDefaults.standardUserDefaults.integerForKey("IABTCF_gdprApplies") == 1L

    override fun enable() {
        delegate?.enable(
            isAdvertiserTrackingEnabled = ATTrackingManager.trackingAuthorizationStatus ==
                ATTrackingManagerAuthorizationStatusAuthorized
        )
    }

    override fun disable() {
        delegate?.disable()
    }

    override fun logEvent(name: String, params: Map<String, String>) {
        delegate?.logEvent(name, params)
    }

    override fun logPurchase(amount: Double, currency: String, params: Map<String, String>) {
        delegate?.logPurchase(amount, currency, params)
    }
}
