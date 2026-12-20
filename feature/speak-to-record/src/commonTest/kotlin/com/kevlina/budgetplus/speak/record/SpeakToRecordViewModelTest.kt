package com.kevlina.budgetplus.speak.record

import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.record_speech_recognition_failed
import budgetplus.core.common.generated.resources.speech_recognition_permission_hint
import com.kevlina.budgetplus.core.common.consumeEach
import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.data.fixtures.FakeAppLanguageProvider
import com.kevlina.budgetplus.core.data.fixtures.FakeBookRepo
import com.kevlina.budgetplus.core.data.fixtures.FakeLocalLlm
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import com.kevlina.budgetplus.core.settings.api.SpeakToRecordSettings
import com.kevlina.budgetplus.core.ui.bubble.FakeBubbleRepo
import com.kevlina.budgetplus.core.unit.test.BaseTest
import com.kevlina.budgetplus.feature.speak.record.RecordActor
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecord
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordError
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordViewModel
import com.kevlina.budgetplus.feature.speak.record.impl.SpeakResultParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class SpeakToRecordViewModelTest : BaseTest(useUnconfinedDispatcher = true) {

    private val snackbarSender = FakeSnackbarSender()
    private val statusFlow = MutableSharedFlow<SpeakToRecordStatus>(replay = 1, extraBufferCapacity = 10)
    private var cancelCount = 0

    @Test
    fun `no result after the user stops cancels the recording and shows an error`() = runTest {
        val vm = createVm()
        vm.onButtonTap()
        vm.onButtonReleased()

        advanceTimeBy(4.seconds)
        assertEquals(0, cancelCount)
        assertNull(snackbarSender.lastSentMessageRes)

        advanceTimeBy(2.seconds)
        assertEquals(1, cancelCount)
        assertEquals(Res.string.record_speech_recognition_failed, snackbarSender.lastSentMessageRes)
    }

    @Test
    fun `a result after the timeout is ignored`() = runTest {
        val vm = createVm()
        var result: SpeakToRecordStatus.Success? = null
        vm.speakResultFlow.consumeEach { result = it }.launchIn(backgroundScope)
        vm.onButtonTap()
        vm.onButtonReleased()

        advanceTimeBy(6.seconds)
        statusFlow.tryEmit(SpeakToRecordStatus.Transcribed("Bento 100"))

        assertNull(result)
    }

    @Test
    fun `a result in time is delivered without the timeout error`() = runTest {
        val vm = createVm()
        var result: SpeakToRecordStatus.Success? = null
        vm.speakResultFlow.consumeEach { result = it }.launchIn(backgroundScope)
        vm.onButtonTap()
        vm.onButtonReleased()

        advanceTimeBy(1.seconds)
        statusFlow.tryEmit(SpeakToRecordStatus.Transcribed("Bento 100"))
        advanceTimeBy(10.seconds)

        assertEquals(SpeakToRecordStatus.Success(name = "Bento", price = 100.0), result)
        assertEquals(0, cancelCount)
        assertNull(snackbarSender.lastSentMessageRes)
    }

    @Test
    fun `a result before the user stops is delivered without the timeout error`() = runTest {
        val vm = createVm()
        var result: SpeakToRecordStatus.Success? = null
        vm.speakResultFlow.consumeEach { result = it }.launchIn(backgroundScope)
        vm.onButtonTap()

        statusFlow.tryEmit(SpeakToRecordStatus.Transcribed("Bento 100"))
        vm.onButtonReleased()
        advanceTimeBy(10.seconds)

        assertEquals(SpeakToRecordStatus.Success(name = "Bento", price = 100.0), result)
        assertNull(snackbarSender.lastSentMessageRes)
    }

    @Test
    fun `speech recognition permission error shows its hint`() = runTest {
        val vm = createVm(
            actorFlow = flowOf(SpeakToRecordStatus.Error(SpeakToRecordError.SpeechRecognitionPermissionDenied))
        )
        vm.onButtonTap()

        assertEquals(Res.string.speech_recognition_permission_hint, snackbarSender.lastSentMessageRes)
    }

    private fun TestScope.createVm(
        actorFlow: Flow<SpeakToRecordStatus> = statusFlow,
    ): SpeakToRecordViewModel {
        val localLlm = FakeLocalLlm()
        val tracker = FakeTracker()
        return SpeakToRecordViewModel(
            speakToRecord = object : SpeakToRecord {
                override fun startRecording(): RecordActor {
                    statusFlow.tryEmit(SpeakToRecordStatus.ReadyToSpeak)
                    return RecordActor(
                        statusFlow = actorFlow,
                        stopRecording = { statusFlow.tryEmit(SpeakToRecordStatus.Recognizing) },
                        cancelRecording = { cancelCount++ },
                    )
                }
            },
            speakResultParser = SpeakResultParser(
                settings = SpeakToRecordSettings(
                    appScope = backgroundScope,
                    preference = FakePreference(),
                    localLlm = localLlm,
                    tracker = tracker,
                ),
                localLlm = localLlm,
                bookRepo = FakeBookRepo(),
                appLanguageProvider = FakeAppLanguageProvider(),
                tracker = tracker,
            ),
            snackbarSender = snackbarSender,
            bubbleRepo = FakeBubbleRepo(),
            openAppSettingsAction = {},
        )
    }
}
