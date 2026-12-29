package com.kevlina.budgetplus.core.inapp.review

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.now
import com.kevlina.budgetplus.core.data.local.Preference
import com.kevlina.budgetplus.core.inapp.review.InAppReviewManagerImpl.Companion.INSTALL_DAYS_MIN
import com.kevlina.budgetplus.core.inapp.review.InAppReviewManagerImpl.Companion.REQUEST_INTERVAL_DAYS
import com.kevlina.budgetplus.inapp.review.InAppReviewManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 *  Controls when to ask the user for a review. We only ask after the user has used the app for more
 *  than [INSTALL_DAYS_MIN] days. If they reject, we won't ask again for [REQUEST_INTERVAL_DAYS] days.
 *  If they accept, we never ask again. The stores don't tell us whether the user left a review, so
 *  accepting is the closest signal we have.
 */
@ContributesBinding(AppScope::class)
internal class InAppReviewManagerImpl(
    private val inAppReviewLauncher: InAppReviewLauncher,
    private val snackbarSender: SnackbarSender,
    private val tracker: Tracker,
    private val preference: Preference,
    @AppCoroutineScope private val appScope: CoroutineScope,
) : InAppReviewManager {

    private val now get() = LocalDateTime.now().toInstant(TimeZone.UTC)

    internal val hasAcceptedKey = booleanPreferencesKey("hasRequestedBefore")
    private val hasAccepted = preference.of(hasAcceptedKey)

    internal val lastRequestedDatetimeKey = longPreferencesKey("lastReviewRequestedDatetime")
    private val lastRequestedDatetime = preference.of(lastRequestedDatetimeKey)

    internal val firstInitDatetimeKey = longPreferencesKey("firstInitDatetime")
    private val firstInitDatetime = preference.of(firstInitDatetimeKey)

    init {
        appScope.launch {
            if (firstInitDatetime.first() == null) {
                preference.update(firstInitDatetimeKey, now.epochSeconds)
            }
        }
    }

    override suspend fun isEligibleForReview(): Boolean {
        if (hasAccepted.first() == true) return false

        val initDatetime = Instant.fromEpochSeconds(firstInitDatetime.first() ?: 0)
        if (now - initDatetime <= INSTALL_DAYS_MIN.days) return false

        val lastRequested = lastRequestedDatetime.first()
        if (lastRequested != null &&
            now - Instant.fromEpochSeconds(lastRequested) < REQUEST_INTERVAL_DAYS.days
        ) {
            return false
        }

        tracker.logEvent("inapp_review_requested")
        return true
    }

    override suspend fun launchReviewFlow() {
        try {
            if (inAppReviewLauncher.launchReviewFlow()) {
                tracker.logEvent("inapp_review_accepted")
                preference.update(hasAcceptedKey, true)
            }
        } catch (e: Exception) {
            snackbarSender.sendError(e)
            Logger.e(e, "Failed to launch the review flow")
        }
    }

    override fun rejectReviewing() {
        tracker.logEvent("inapp_review_rejected")
        appScope.launch { preference.update(lastRequestedDatetimeKey, now.epochSeconds) }
    }

    companion object {
        private const val INSTALL_DAYS_MIN = 3

        /**
         *  The App Store shows the prompt at most 3 times within 365 days, so this is the shortest
         *  interval that never exceeds it. Google Play doesn't publish its quota, but suggests that
         *  asking more than once a month might not show the prompt.
         */
        private const val REQUEST_INTERVAL_DAYS = 122
    }
}
