package com.kevlina.budgetplus.core.settings.api

import androidx.datastore.preferences.core.booleanPreferencesKey
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.data.LocalLlm
import com.kevlina.budgetplus.core.data.local.Preference
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/**
 * Whether speak to record parses what the user said with the on-device LLM ([LocalLlm]), or with
 * the rule-based parser.
 *
 * The on-device LLM is used by default on the devices which support it, until the user turns it
 * off.
 */
@SingleIn(AppScope::class)
@Inject
class SpeakToRecordSettings(
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val preference: Preference,
    private val localLlm: LocalLlm,
    private val tracker: Tracker,
) {
    private val useLocalLlmKey = booleanPreferencesKey("speakToRecordUseLocalLlm")

    private val isLocalLlmSupported = MutableStateFlow(false)

    /**
     * The effective value: the user's choice, or on by default, and only when the device
     * supports the on-device LLM. The support is checked on the first collection.
     */
    val useLocalLlm: StateFlow<Boolean> = combine(
        preference.of(useLocalLlmKey),
        isLocalLlmSupported,
    ) { stored, isSupported ->
        isSupported && stored != false
    }
        .onStart { refreshSupport() }
        .stateIn(appScope, SharingStarted.Lazily, false)

    /**
     * Checks again whether the device supports the on-device LLM, e.g. Apple Intelligence can be
     * turned on and off in the system settings.
     */
    suspend fun refreshSupport(): Boolean {
        val isSupported = localLlm.isSupported()
        isLocalLlmSupported.value = isSupported
        return isSupported
    }

    /**
     * Reads the effective value, checking the device support right away.
     */
    suspend fun shouldUseLocalLlm(): Boolean {
        return preference.of(useLocalLlmKey).first() != false && refreshSupport()
    }

    /**
     * @return `false` when the user turns it on but the device doesn't support it, the setting
     *  isn't changed in that case.
     */
    suspend fun setUseLocalLlm(enabled: Boolean): Boolean {
        if (enabled && !refreshSupport()) {
            tracker.logEvent("speak_to_record_local_llm_not_supported")
            return false
        }

        preference.update(useLocalLlmKey, enabled)
        if (enabled) {
            localLlm.prepare()
        }
        tracker.logEvent(
            event = "speak_to_record_local_llm_changed",
            params = mapOf("enabled" to enabled)
        )
        return true
    }
}
