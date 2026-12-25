package com.kevlina.budgetplus.core.inapp.review

fun interface InAppReviewLauncher {

    /**
     *  @return true if the review was requested from the store, false if there was no active screen
     *  to request it from.
     */
    suspend fun launchReviewFlow(): Boolean
}
