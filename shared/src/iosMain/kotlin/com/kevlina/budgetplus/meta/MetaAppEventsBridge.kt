package com.kevlina.budgetplus.meta

/**
 * Bridge to the Meta SDK (FBSDKCoreKit), which isn't exposed to the KMP cinterop. The Swift
 * layer registers its [MetaAppEventsDelegate] in iOSApp.swift at app launch.
 */
@Suppress("unused") // Called from iOSApp.swift
object MetaAppEventsBridge {

    internal var delegate: MetaAppEventsDelegate? = null
        private set

    fun setDelegate(delegate: MetaAppEventsDelegate) {
        this.delegate = delegate
    }
}

/**
 * Implemented in Swift with FBSDKCoreKit.
 */
interface MetaAppEventsDelegate {

    /**
     * Initializes the SDK, turns on the advertiser ID collection, and logs the app launches.
     *
     * @param isAdvertiserTrackingEnabled whether the user authorized the tracking in the ATT prompt.
     */
    fun enable(isAdvertiserTrackingEnabled: Boolean)

    fun disable()

    fun logEvent(name: String, parameters: Map<String, String>)

    fun logPurchase(amount: Double, currency: String, parameters: Map<String, String>)
}
