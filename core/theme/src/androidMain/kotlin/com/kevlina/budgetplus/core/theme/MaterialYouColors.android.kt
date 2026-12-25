package com.kevlina.budgetplus.core.theme

import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

internal actual val isMaterialYouSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@ContributesBinding(AppScope::class)
internal class AndroidMaterialYouColorsProvider(
    private val application: Application,
) : MaterialYouColorsProvider {

    override fun resolve(): ThemeColors? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return application.materialYouColors()
    }

    // A wallpaper color change applies new system color resources, which is delivered as a
    // configuration change.
    override val updates: Flow<Unit> = if (isMaterialYouSupported) {
        callbackFlow {
            val callbacks = object : ComponentCallbacks {
                override fun onConfigurationChanged(newConfig: Configuration) {
                    trySend(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = Unit
            }
            application.registerComponentCallbacks(callbacks)
            awaitClose { application.unregisterComponentCallbacks(callbacks) }
        }
    } else {
        emptyFlow()
    }
}

/**
 * Based on the record widget's Material You colors (`dynamicLightColors` in
 * `RecordWidgetPreview.android.kt`), mapped to the theme roles the same way as
 * `WidgetColors.fromTheme`, and tuned for the app. The app has no dark mode, so it uses the
 * light colors only.
 *
 * The primary color uses the more colorful accent1 at a lighter shade, so its brightness and
 * saturation are in line with the preset tones in [ThemeColors].
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun Context.materialYouColors() = ThemeColors(
    light = color(android.R.color.system_accent2_10),
    lightBg = color(android.R.color.system_neutral2_100),
    primary = color(android.R.color.system_accent1_300),
    dark = color(android.R.color.system_neutral2_500),
)

private fun Context.color(@ColorRes id: Int) = Color(getColor(id))
