package com.kevlina.budgetplus.core.common

/**
 * Reports the conversions to Meta, so the Meta ad campaigns can attribute the installs and
 * optimize for the users who sign up and pay.
 *
 * The events are only sent once the user can be tracked, see the implementation for the rules.
 * The ones logged earlier in the session are held until then, and dropped if it never happens.
 */
interface MetaAppEvents {

    /**
     * A new account is created.
     *
     * @param method how the user signed up, e.g. "google" or "apple".
     */
    fun logCompleteRegistration(method: String)

    /**
     * A subscription with a free trial is started, nothing is charged yet.
     */
    fun logStartTrial(productId: String)

    /**
     * A paid purchase, either a subscription or a one-time purchase.
     *
     * @param amount the price paid, in [currency].
     * @param currency ISO 4217 currency code, e.g. "TWD".
     */
    fun logPurchase(productId: String, amount: Double, currency: String)
}
