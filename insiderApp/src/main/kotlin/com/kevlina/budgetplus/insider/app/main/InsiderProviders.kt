package com.kevlina.budgetplus.insider.app.main

import android.content.Context
import com.kevlina.budgetplus.core.common.nav.InsiderDest
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.insiderApp.BuildConfig
import com.kevlina.budgetplus.insiderApp.R
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn

@ContributesTo(AppScope::class)
@BindingContainer
object InsiderProviders {

    @SingleIn(AppScope::class)
    @Provides
    fun provideNavController(): NavController<InsiderDest> {
        return NavController(startRoot = InsiderDest.Insider)
    }

    // The insider app only reads data, it must not write the signed-in user, e.g. bump
    // lastActiveOn on every app open, or override the FCM token of the regular B+ app.
    @Provides
    @Named("allow_update_user")
    fun provideAllowUpdateUser(): Boolean = false

    @Provides
    @Named("google_api_key")
    fun provideGoogleApiKey(): String = BuildConfig.GOOGLE_API_KEY

    @Provides
    @Named("is_debug")
    fun provideIsDebug(): Boolean = BuildConfig.DEBUG

    @Provides
    @Named("google_client_id")
    fun provideGoogleClientId(context: Context): String {
        return context.getString(R.string.google_cloud_client_id)
    }
}