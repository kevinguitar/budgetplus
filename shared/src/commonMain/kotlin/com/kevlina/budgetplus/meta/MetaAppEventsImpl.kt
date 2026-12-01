package com.kevlina.budgetplus.meta

import com.kevlina.budgetplus.core.ads.AdmobInitializer
import com.kevlina.budgetplus.core.ads.AdsAvailability
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.AppStartAction
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.MetaAppEvents
import com.kevlina.budgetplus.core.common.UiTestFlags
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Sends the events to Meta only when the user can be tracked:
 * - The ads consent is resolved and allows ads, i.e. [AdmobInitializer.adsAvailability] is
 *   [AdsAvailability.Available]. On iOS, the ATT prompt is answered at that point too, and the
 *   result is passed to Meta.
 * - The GDPR doesn't apply. The UMP consent covers Google's ad partners, it doesn't cover Meta,
 *   so the users in the EEA, the UK and Switzerland are never sent.
 *
 * The SDK starts with its automatic logging and advertiser ID collection turned off, see the
 * AndroidManifest.xml and Info.plist. Every event, including the app launches used for the
 * install attribution, is logged from here.
 *
 * Outside of the GDPR regions, the consent is resolved at the app start, along with the ATT
 * prompt on iOS. The events logged before that are held in memory, then sent or dropped once the
 * consent is resolved.
 */
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<AppStartAction>())
@ContributesBinding(AppScope::class, binding = binding<MetaAppEvents>())
internal class MetaAppEventsImpl(
    private val metaSdk: MetaSdk,
    private val admobInitializer: AdmobInitializer,
    @Named("is_debug") isDebug: Boolean,
    @AppCoroutineScope private val appScope: CoroutineScope,
) : MetaAppEvents, AppStartAction {

    private enum class State { Pending, Enabled, Disabled }

    // Debug and UI test builds never report to Meta, to keep the campaign data clean.
    private val shouldReport = !isDebug && !UiTestFlags.enabled

    // Only accessed on the main thread through appScope.
    private var state = if (shouldReport) State.Pending else State.Disabled
    private val pendingEvents = mutableListOf<MetaEvent>()

    override fun onAppStart() {
        if (!shouldReport) return

        appScope.launch {
            admobInitializer.adsAvailability.collect { availability ->
                when (availability) {
                    AdsAvailability.Pending -> Unit
                    AdsAvailability.Available -> enableIfAllowed()
                    AdsAvailability.Unavailable -> disable("ads consent not given")
                }
            }
        }
    }

    override fun logCompleteRegistration(method: String) {
        log(MetaEvent.CompleteRegistration(method))
    }

    override fun logStartTrial(productId: String) {
        log(MetaEvent.StartTrial(productId))
    }

    override fun logPurchase(productId: String, amount: Double, currency: String) {
        log(MetaEvent.Purchase(productId, amount, currency))
    }

    private fun log(event: MetaEvent) {
        appScope.launch {
            when (state) {
                State.Enabled -> send(event)
                State.Pending -> {
                    if (pendingEvents.size < MAX_PENDING_EVENTS) pendingEvents += event
                }

                State.Disabled -> Logger.d("Meta:: Skipped $event")
            }
        }
    }

    private fun enableIfAllowed() {
        if (state == State.Enabled) return
        if (metaSdk.isGdprApplicable) {
            disable("GDPR applies")
            return
        }

        state = State.Enabled
        metaSdk.enable()
        Logger.d("Meta:: Enabled, sending ${pendingEvents.size} pending events")
        pendingEvents.forEach(::send)
        pendingEvents.clear()
    }

    private fun disable(reason: String) {
        if (state == State.Disabled) return
        state = State.Disabled
        pendingEvents.clear()
        // The SDK persists some of its settings, reset them in case they were enabled before.
        metaSdk.disable()
        Logger.d("Meta:: Disabled, $reason")
    }

    private fun send(event: MetaEvent) {
        Logger.d("Meta:: $event")
        when (event) {
            is MetaEvent.CompleteRegistration -> metaSdk.logEvent(
                name = EVENT_COMPLETED_REGISTRATION,
                params = mapOf(PARAM_REGISTRATION_METHOD to event.method)
            )

            is MetaEvent.StartTrial -> metaSdk.logEvent(
                name = EVENT_START_TRIAL,
                params = mapOf(PARAM_CONTENT_ID to event.productId)
            )

            is MetaEvent.Purchase -> metaSdk.logPurchase(
                amount = event.amount,
                currency = event.currency,
                params = mapOf(PARAM_CONTENT_ID to event.productId)
            )
        }
    }

    private companion object {
        const val MAX_PENDING_EVENTS = 20

        // Meta's standard event and parameter names, they're the same on Android and iOS.
        // https://developers.facebook.com/docs/app-events/reference
        const val EVENT_COMPLETED_REGISTRATION = "fb_mobile_complete_registration"
        const val EVENT_START_TRIAL = "StartTrial"
        const val PARAM_REGISTRATION_METHOD = "fb_registration_method"
        const val PARAM_CONTENT_ID = "fb_content_id"
    }
}

internal sealed interface MetaEvent {
    data class CompleteRegistration(val method: String) : MetaEvent
    data class StartTrial(val productId: String) : MetaEvent
    data class Purchase(val productId: String, val amount: Double, val currency: String) : MetaEvent
}
