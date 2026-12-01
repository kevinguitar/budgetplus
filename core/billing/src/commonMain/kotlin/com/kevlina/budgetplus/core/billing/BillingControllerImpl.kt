package com.kevlina.budgetplus.core.billing

import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.premium_acknowledge_fail
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.MetaAppEvents
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.data.AuthManager
import com.revenuecat.purchases.kmp.models.CustomerInfo
import com.revenuecat.purchases.kmp.models.DiscountPaymentMode
import com.revenuecat.purchases.kmp.models.Package
import com.revenuecat.purchases.kmp.models.PackageType
import com.revenuecat.purchases.kmp.models.PurchasesError
import com.revenuecat.purchases.kmp.models.StoreTransaction
import com.revenuecat.purchases.kmp.models.VerificationResult
import com.revenuecat.purchases.kmp.models.freePhase
import com.revenuecat.purchases.kmp.ui.revenuecatui.PaywallListener
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class BillingControllerImpl(
    private val snackbarSender: SnackbarSender,
    private val tracker: Tracker,
    private val metaAppEvents: MetaAppEvents,
    private val authManager: AuthManager,
    @AppCoroutineScope private val appScope: CoroutineScope,
) : BillingController {

    // The package being purchased, the completion callback only has the store transaction.
    private var purchasingPackage: Package? = null

    override val paywallListener = object : PaywallListener {
        override fun onPurchaseStarted(rcPackage: Package) {
            purchasingPackage = rcPackage
            val event = when (rcPackage.packageType) {
                PackageType.LIFETIME -> "buy_premium_lifetime_attempt"
                PackageType.ANNUAL -> "buy_premium_annual_attempt"
                PackageType.MONTHLY -> "buy_premium_monthly_attempt"
                else -> "buy_premium_unknown_attempt"
            }
            tracker.logEvent(event)
        }

        override fun onPurchaseCompleted(customerInfo: CustomerInfo, storeTransaction: StoreTransaction) {
            purchasingPackage?.let(::logMetaPurchase)
            purchasingPackage = null
            customerInfo.verifyEntitlements()
        }

        override fun onPurchaseCancelled() {
            purchasingPackage = null
        }

        override fun onPurchaseError(error: PurchasesError) {
            purchasingPackage = null
            tracker.logEvent(
                event = "buy_premium_fail",
                params = mapOf("reason" to error.code.description)
            )
        }

        override fun onRestoreStarted() {
            tracker.logEvent("restore_purchases_attempt")
        }

        override fun onRestoreError(error: PurchasesError) {
            tracker.logEvent("restore_purchases_error")
            appScope.launch { snackbarSender.send(error.message) }
        }
    }

    override fun onNewCustomerInfo(customerInfo: CustomerInfo) {
        customerInfo.verifyEntitlements()
    }

    private fun logMetaPurchase(rcPackage: Package) {
        val product = rcPackage.storeProduct
        // The trial is the default option on Android, and the introductory offer on iOS. On iOS
        // the offer only applies to the eligible users, the others are charged right away, but
        // they're rare enough to be logged as trials too.
        val hasFreeTrial = product.defaultOption?.freePhase != null ||
            product.introductoryDiscount?.paymentMode == DiscountPaymentMode.FREE_TRIAL
        if (hasFreeTrial) {
            metaAppEvents.logStartTrial(productId = product.id)
        } else {
            metaAppEvents.logPurchase(
                productId = product.id,
                amount = product.price.amountMicros / 1_000_000.0,
                currency = product.price.currencyCode
            )
        }
    }

    private fun CustomerInfo.verifyEntitlements() {
        if (entitlements.all.isEmpty()) return
        if (entitlements.verification == VerificationResult.FAILED) {
            Logger.e("Entitlement verification failed for user ${authManager.userId}")
            appScope.launch { snackbarSender.send(Res.string.premium_acknowledge_fail) }
            return
        }

        val entitlement = entitlements[PREMIUM_ENTITLEMENT] ?: return
        appScope.launch {
            if (entitlement.isActive) {
                authManager.markPremium(true)
            } else {
                authManager.markPremium(false)
            }
        }
    }
}