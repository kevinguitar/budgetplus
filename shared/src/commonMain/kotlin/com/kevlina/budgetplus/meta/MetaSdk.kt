package com.kevlina.budgetplus.meta

/**
 * Thin wrapper over the platform Meta SDKs, all the rules live in [MetaAppEventsImpl].
 */
internal interface MetaSdk {

    /**
     * Whether the GDPR applies to the user, read from the IAB TCF data that UMP stores
     * (`IABTCF_gdprApplies`) once the consent info is updated.
     */
    val isGdprApplicable: Boolean

    /**
     * Turns on the advertiser ID collection, and logs the app launches from now on. The launches
     * are what Meta uses to attribute the install.
     */
    fun enable()

    /**
     * Turns off the advertiser ID collection.
     */
    fun disable()

    fun logEvent(name: String, params: Map<String, String>)

    fun logPurchase(amount: Double, currency: String, params: Map<String, String>)
}
