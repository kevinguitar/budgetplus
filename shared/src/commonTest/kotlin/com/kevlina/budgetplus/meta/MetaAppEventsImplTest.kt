package com.kevlina.budgetplus.meta

import com.kevlina.budgetplus.core.ads.AdsAvailability
import com.kevlina.budgetplus.core.ads.fixtures.FakeAdmobInitializer
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MetaAppEventsImplTest {

    private val metaSdk = FakeMetaSdk()
    private val admobInitializer = FakeAdmobInitializer(AdsAvailability.Pending)

    @Test
    fun `events logged before the consent are sent once the ads are available`() = runTest(UnconfinedTestDispatcher()) {
        val metaAppEvents = createMetaAppEvents()

        metaAppEvents.logCompleteRegistration("google")
        assertEquals(emptyList(), metaSdk.calls)

        admobInitializer.adsAvailability.value = AdsAvailability.Available
        metaAppEvents.logPurchase(productId = "premium", amount = 90.0, currency = "TWD")

        assertEquals(
            listOf(
                "enable",
                "event:fb_mobile_complete_registration:{fb_registration_method=google}",
                "purchase:90.0:TWD:{fb_content_id=premium}",
            ),
            metaSdk.calls
        )
    }

    @Test
    fun `nothing is sent when the GDPR applies`() = runTest(UnconfinedTestDispatcher()) {
        metaSdk.isGdprApplicable = true
        val metaAppEvents = createMetaAppEvents()

        metaAppEvents.logCompleteRegistration("apple")
        admobInitializer.adsAvailability.value = AdsAvailability.Available
        metaAppEvents.logStartTrial("premium_annual")

        assertEquals(listOf("disable"), metaSdk.calls)
    }

    @Test
    fun `pending events are dropped when the ads consent isn't given`() = runTest(UnconfinedTestDispatcher()) {
        val metaAppEvents = createMetaAppEvents()

        metaAppEvents.logCompleteRegistration("google")
        admobInitializer.adsAvailability.value = AdsAvailability.Unavailable
        metaAppEvents.logStartTrial("premium_annual")

        assertEquals(listOf("disable"), metaSdk.calls)
    }

    @Test
    fun `debug builds never send`() = runTest(UnconfinedTestDispatcher()) {
        admobInitializer.adsAvailability.value = AdsAvailability.Available
        val metaAppEvents = createMetaAppEvents(isDebug = true)

        metaAppEvents.logCompleteRegistration("google")

        assertEquals(emptyList(), metaSdk.calls)
    }

    private fun TestScope.createMetaAppEvents(isDebug: Boolean = false) = MetaAppEventsImpl(
        metaSdk = metaSdk,
        admobInitializer = admobInitializer,
        isDebug = isDebug,
        appScope = backgroundScope,
    ).apply { onAppStart() }
}

private class FakeMetaSdk : MetaSdk {

    val calls = mutableListOf<String>()

    override var isGdprApplicable = false

    override fun enable() {
        calls += "enable"
    }

    override fun disable() {
        calls += "disable"
    }

    override fun logEvent(name: String, params: Map<String, String>) {
        calls += "event:$name:$params"
    }

    override fun logPurchase(amount: Double, currency: String, params: Map<String, String>) {
        calls += "purchase:$amount:$currency:$params"
    }
}
