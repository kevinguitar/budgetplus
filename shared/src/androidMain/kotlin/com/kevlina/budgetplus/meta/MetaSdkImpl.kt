package com.kevlina.budgetplus.meta

import android.app.Application
import android.content.Context
import android.os.Bundle
import com.facebook.FacebookSdk
import com.facebook.appevents.AppEventsLogger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import java.math.BigDecimal
import java.util.Currency

/**
 * The SDK's settings come from the AndroidManifest.xml: auto init, automatic logging and the
 * advertiser ID collection all start disabled.
 */
@ContributesBinding(AppScope::class)
internal class MetaSdkImpl(
    private val application: Application,
) : MetaSdk {

    private val logger by lazy { AppEventsLogger.newLogger(application) }

    override val isGdprApplicable: Boolean
        get() = application
            // UMP writes the IAB TCF data into the default shared preferences.
            .getSharedPreferences("${application.packageName}_preferences", Context.MODE_PRIVATE)
            .getInt("IABTCF_gdprApplies", 0) == 1

    override fun enable() {
        FacebookSdk.setAdvertiserIDCollectionEnabled(true)
        // Not setAutoInitEnabled(true), which is persisted and would start the SDK on the next
        // launches before the consent is checked again.
        FacebookSdk.fullyInitialize()
        // Logs this launch, and the following ones through the activity lifecycle callbacks.
        AppEventsLogger.activateApp(application)
    }

    override fun disable() {
        FacebookSdk.setAdvertiserIDCollectionEnabled(false)
    }

    override fun logEvent(name: String, params: Map<String, String>) {
        logger.logEvent(name, params.toBundle())
    }

    override fun logPurchase(amount: Double, currency: String, params: Map<String, String>) {
        logger.logPurchase(BigDecimal.valueOf(amount), Currency.getInstance(currency), params.toBundle())
    }

    private fun Map<String, String>.toBundle() = Bundle().apply {
        forEach { (key, value) -> putString(key, value) }
    }
}
