package com.kevlina.budgetplus.core.inapp.review

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class InAppReviewManagerImplTest {

    @Test
    fun `WHEN the app is fresh install THEN is not eligible for review`() = runTest {
        assertFalse(createReviewManager(installedDaysAgo = 0).isEligibleForReview())
    }

    @Test
    fun `WHEN we never requested and the app is installed more than 3 days THEN request review`() = runTest {
        assertTrue(createReviewManager().isEligibleForReview())
        assertEquals("inapp_review_requested", tracker.lastEventName)
    }

    @Test
    fun `WHEN the user rejected less than 4 months ago THEN is not eligible for review`() = runTest {
        assertFalse(createReviewManager(lastRequestedDaysAgo = 120).isEligibleForReview())
    }

    @Test
    fun `WHEN the user rejected more than 4 months ago THEN is eligible again`() = runTest {
        assertTrue(createReviewManager(lastRequestedDaysAgo = 124).isEligibleForReview())
    }

    @Test
    fun `WHEN the user rejected before we remembered the time THEN is eligible again`() = runTest {
        assertTrue(createReviewManager(hasLegacyRejection = true).isEligibleForReview())
    }

    @Test
    fun `WHEN the user accepted more than 4 months ago THEN is not eligible for review`() = runTest {
        assertFalse(createReviewManager(lastRequestedDaysAgo = 124, hasAccepted = true).isEligibleForReview())
    }

    @Test
    fun `WHEN the user accepts THEN is not eligible for review`() = runTest {
        val reviewManager = createReviewManager()
        reviewManager.launchReviewFlow()
        assertEquals("inapp_review_accepted", tracker.lastEventName)
        assertEquals(true, preference.of(reviewManager.hasAcceptedKey).first())
        assertFalse(reviewManager.isEligibleForReview())
    }

    @Test
    fun `WHEN the user rejects THEN is not eligible for review`() = runTest {
        val reviewManager = createReviewManager()
        reviewManager.rejectReviewing()
        runCurrent()
        assertEquals("inapp_review_rejected", tracker.lastEventName)
        assertFalse(reviewManager.isEligibleForReview())
    }

    @Test
    fun `WHEN there is no active screen to launch the review THEN is still eligible`() = runTest {
        val reviewManager = createReviewManager(launcher = { false })
        reviewManager.launchReviewFlow()
        assertNull(tracker.lastEventName)
        assertTrue(reviewManager.isEligibleForReview())
    }

    @Test
    fun `WHEN the store fails to launch the review THEN is still eligible`() = runTest {
        val reviewManager = createReviewManager(launcher = { error("Play Store not found") })
        reviewManager.launchReviewFlow()
        assertNull(tracker.lastEventName)
        assertTrue(reviewManager.isEligibleForReview())
    }

    private val tracker = FakeTracker()
    private lateinit var preference: FakePreference

    private fun daysAgo(days: Int): Long = (Clock.System.now() - days.days).epochSeconds

    private fun TestScope.createReviewManager(
        installedDaysAgo: Int = 200,
        lastRequestedDaysAgo: Int? = null,
        hasLegacyRejection: Boolean = false,
        hasAccepted: Boolean = false,
        launcher: InAppReviewLauncher = InAppReviewLauncher { true },
    ): InAppReviewManagerImpl {
        preference = FakePreference {
            set(longPreferencesKey("firstInitDatetime"), daysAgo(installedDaysAgo))
            if (lastRequestedDaysAgo != null) {
                set(longPreferencesKey("lastReviewRequestedDatetime"), daysAgo(lastRequestedDaysAgo))
            }
            if (hasLegacyRejection) {
                set(booleanPreferencesKey("hasRejectedBefore"), true)
            }
            if (hasAccepted) {
                set(booleanPreferencesKey("hasRequestedBefore"), true)
            }
        }
        return InAppReviewManagerImpl(
            inAppReviewLauncher = launcher,
            snackbarSender = FakeSnackbarSender(),
            tracker = tracker,
            preference = preference,
            appScope = backgroundScope,
        )
    }
}
