package com.kevlina.budgetplus.feature.speak.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.cta_open_settings
import budgetplus.core.common.generated.resources.microphone_permission_hint
import budgetplus.core.common.generated.resources.record_speech_recognition_busy
import budgetplus.core.common.generated.resources.record_speech_recognition_failed
import budgetplus.core.common.generated.resources.record_speech_recognition_language_not_supported
import budgetplus.core.common.generated.resources.record_speech_recognition_mic_unavailable
import budgetplus.core.common.generated.resources.record_speech_recognition_network_error
import budgetplus.core.common.generated.resources.record_speech_recognition_no_result
import budgetplus.core.common.generated.resources.record_speech_recognition_not_supported
import budgetplus.core.common.generated.resources.speech_recognition_permission_hint
import com.kevlina.budgetplus.core.common.EventFlow
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.MutableEventFlow
import com.kevlina.budgetplus.core.common.OpenAppSettingsAction
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.sendEvent
import com.kevlina.budgetplus.core.ui.bubble.BubbleDest
import com.kevlina.budgetplus.core.ui.bubble.BubbleRepo
import com.kevlina.budgetplus.feature.speak.record.impl.SpeakResultParser
import com.kevlina.budgetplus.feature.speak.record.impl.SpeakToRecordException
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration.Companion.seconds

@Inject
class SpeakToRecordViewModel(
    private val speakToRecord: SpeakToRecord,
    private val speakResultParser: SpeakResultParser,
    private val snackbarSender: SnackbarSender,
    private val bubbleRepo: BubbleRepo,
    private val openAppSettingsAction: OpenAppSettingsAction,
) : ViewModel() {

    val speakResultFlow: EventFlow<SpeakToRecordStatus.Success>
        field = MutableEventFlow<SpeakToRecordStatus.Success>()

    private val recordActorFlow = MutableStateFlow<RecordActor?>(null)

    private val recordType = MutableStateFlow(RecordType.Expense)

    // Shared, so the transcript is parsed once for all the collectors.
    private val recordStatusFlow: SharedFlow<SpeakToRecordStatus> = recordActorFlow
        .flatMapLatest { it?.statusesUntilDone() ?: emptyFlow() }
        .transform { status ->
            emit(status)
            if (status is SpeakToRecordStatus.Transcribed) {
                emit(speakResultParser.parse(status.text, recordType.value))
            }
        }
        .shareIn(viewModelScope, SharingStarted.Eagerly)

    val showLoader: StateFlow<Boolean> = recordStatusFlow
        .flatMapLatest {
            when (it) {
                SpeakToRecordStatus.ReadyToSpeak -> flowOf(true)
                // The recognition has its own timeout.
                SpeakToRecordStatus.Recognizing -> flowOf(true)

                // The parsing has its own timeout.
                is SpeakToRecordStatus.Transcribed -> flowOf(true)

                SpeakToRecordStatus.DeviceNotSupported,
                is SpeakToRecordStatus.Error,
                SpeakToRecordStatus.NoResult,
                is SpeakToRecordStatus.Success,
                    -> flowOf(false)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    val showRecordingDialog: StateFlow<Boolean> = recordStatusFlow
        .map { it is SpeakToRecordStatus.ReadyToSpeak }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    init {
        recordStatusFlow
            .onEach(::handleStatus)
            .launchIn(viewModelScope)
    }

    /**
     * The type of the record being added, the parser picks from its categories.
     */
    fun setRecordType(type: RecordType) {
        recordType.value = type
    }

    fun onButtonTap() {
        recordActorFlow.value = speakToRecord.startRecording()
    }

    fun onButtonReleased() {
        recordActorFlow.value?.stopRecording?.invoke()
    }

    fun highlightRecordButton(dest: BubbleDest) {
        viewModelScope.launch { bubbleRepo.addBubbleToQueue(dest) }
    }

    fun showRecordPermissionHint() {
        viewModelScope.launch { sendPermissionHint(Res.string.microphone_permission_hint) }
    }

    private suspend fun sendPermissionHint(message: StringResource) {
        snackbarSender.send(
            message = message,
            actionLabel = Res.string.cta_open_settings,
            action = openAppSettingsAction
        )
    }

    /**
     * The statuses of one recording, until its result. The recognizer may never answer, e.g. the
     * iOS speech service gets stuck sometimes, so the recording is cancelled with an error when
     * there's no result for a while after the user stops speaking.
     */
    private fun RecordActor.statusesUntilDone(): Flow<SpeakToRecordStatus> = statusFlow
        .transformLatest { status ->
            emit(status)
            if (status == SpeakToRecordStatus.Recognizing) {
                delay(recognitionTimeout)
                Logger.e(
                    SpeakToRecordException("Recognition timeout"),
                    "SpeechRecognizer: No result in $recognitionTimeout"
                )
                cancelRecording()
                emit(SpeakToRecordStatus.Error(SpeakToRecordError.Unknown))
            }
        }
        // Anything after the result, e.g. a late callback of a cancelled recognizer, is ignored.
        .transformWhile { status ->
            emit(status)
            status == SpeakToRecordStatus.ReadyToSpeak || status == SpeakToRecordStatus.Recognizing
        }

    private suspend fun handleStatus(status: SpeakToRecordStatus) {
        when (status) {
            SpeakToRecordStatus.DeviceNotSupported -> {
                snackbarSender.send(Res.string.record_speech_recognition_not_supported)
            }

            SpeakToRecordStatus.ReadyToSpeak,
            SpeakToRecordStatus.Recognizing,
            is SpeakToRecordStatus.Transcribed,
                -> Unit

            is SpeakToRecordStatus.Error -> when (status.reason) {
                SpeakToRecordError.MicrophonePermissionDenied -> {
                    sendPermissionHint(Res.string.microphone_permission_hint)
                }

                SpeakToRecordError.SpeechRecognitionPermissionDenied -> {
                    sendPermissionHint(Res.string.speech_recognition_permission_hint)
                }

                SpeakToRecordError.Network -> snackbarSender.send(Res.string.record_speech_recognition_network_error)
                SpeakToRecordError.Busy -> snackbarSender.send(Res.string.record_speech_recognition_busy)
                SpeakToRecordError.LanguageNotSupported -> {
                    snackbarSender.send(Res.string.record_speech_recognition_language_not_supported)
                }

                SpeakToRecordError.MicrophoneUnavailable -> {
                    snackbarSender.send(Res.string.record_speech_recognition_mic_unavailable)
                }

                SpeakToRecordError.Unknown -> snackbarSender.send(Res.string.record_speech_recognition_failed)
            }

            SpeakToRecordStatus.NoResult -> {
                snackbarSender.send(Res.string.record_speech_recognition_no_result)
            }

            is SpeakToRecordStatus.Success -> {
                speakResultFlow.sendEvent(status)
            }
        }
    }
}

// The result usually comes within a second after the user stops speaking.
private val recognitionTimeout = 5.seconds
