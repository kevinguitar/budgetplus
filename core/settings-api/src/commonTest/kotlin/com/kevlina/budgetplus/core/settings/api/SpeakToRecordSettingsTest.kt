package com.kevlina.budgetplus.core.settings.api

import androidx.datastore.preferences.core.booleanPreferencesKey
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.data.fixtures.FakeLocalLlm
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpeakToRecordSettingsTest {

    @Test
    fun `check the device support lazily`() = runTest {
        val localLlm = FakeLocalLlm(isSupported = true)
        val settings = createSettings(localLlm)
        runCurrent()
        assertEquals(0, localLlm.isSupportedCount)

        backgroundScope.launch { settings.useLocalLlm.collect {} }
        runCurrent()

        assertEquals(1, localLlm.isSupportedCount)
        assertTrue(settings.useLocalLlm.value)
    }

    @Test
    fun `turned off by default when the device doesn't support it`() = runTest {
        val settings = createSettings(FakeLocalLlm(isSupported = false))

        backgroundScope.launch { settings.useLocalLlm.collect {} }
        runCurrent()

        assertFalse(settings.useLocalLlm.value)
        assertFalse(settings.shouldUseLocalLlm())
    }

    @Test
    fun `keep the user's choice to turn it off`() = runTest {
        val settings = createSettings(
            localLlm = FakeLocalLlm(isSupported = true),
            preference = FakePreference {
                set(booleanPreferencesKey("speakToRecordUseLocalLlm"), false)
            }
        )

        backgroundScope.launch { settings.useLocalLlm.collect {} }
        runCurrent()

        assertFalse(settings.useLocalLlm.value)
        assertFalse(settings.shouldUseLocalLlm())
    }

    @Test
    fun `refuse to turn it on when the device doesn't support it`() = runTest {
        val localLlm = FakeLocalLlm(isSupported = false)
        val settings = createSettings(localLlm)

        assertFalse(settings.setUseLocalLlm(true))
        assertEquals("speak_to_record_local_llm_not_supported", tracker.lastEventName)
        assertEquals(0, localLlm.prepareCount)
    }

    @Test
    fun `turning it on prepares the model`() = runTest {
        val localLlm = FakeLocalLlm(isSupported = true)
        val settings = createSettings(localLlm)

        assertTrue(settings.setUseLocalLlm(true))
        assertEquals(1, localLlm.prepareCount)
        assertTrue(settings.shouldUseLocalLlm())
    }

    private val tracker = FakeTracker()

    private fun TestScope.createSettings(
        localLlm: FakeLocalLlm,
        preference: FakePreference = FakePreference(),
    ) = SpeakToRecordSettings(
        appScope = backgroundScope,
        preference = preference,
        localLlm = localLlm,
        tracker = tracker,
    )
}
