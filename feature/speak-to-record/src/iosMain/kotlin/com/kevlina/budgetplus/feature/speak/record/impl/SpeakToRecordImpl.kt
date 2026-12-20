package com.kevlina.budgetplus.feature.speak.record.impl

import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.appLocale
import com.kevlina.budgetplus.feature.speak.record.RecordActor
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecord
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordError
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryRecord
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSError
import platform.Foundation.NSLocale
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.localeIdentifier
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionResult
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_queue_t
import kotlin.concurrent.Volatile

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class SpeakToRecordImpl(
    private val tracker: Tracker,
) : SpeakToRecord {

    /**
     * Runs the audio work in order, off the main thread. The [AVAudioSession] calls can block
     * the thread for a while.
     */
    private val audioQueue = dispatch_queue_create("com.kevlina.budgetplus.speak-to-record", null)

    /**
     * Whether the device has an internet connection, assumed until the first update of the
     * monitor. The recognizer needs the server for the languages it can't recognize on the
     * device, and doesn't tell it in its errors.
     */
    @Volatile
    private var isOnline = true

    init {
        // Runs for the app's lifetime, this is a singleton.
        val pathMonitor = nw_path_monitor_create()
        nw_path_monitor_set_update_handler(pathMonitor) { path ->
            isOnline = nw_path_get_status(path) == nw_path_status_satisfied
        }
        nw_path_monitor_set_queue(pathMonitor, audioQueue)
        nw_path_monitor_start(pathMonitor)
    }

    override fun startRecording(): RecordActor {
        when (SFSpeechRecognizer.authorizationStatus()) {
            SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized -> Unit
            SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusNotDetermined -> {
                // The system prompt ends the press, the user holds the button again after
                // answering it, like the microphone permission.
                SFSpeechRecognizer.requestAuthorization { status ->
                    Logger.d("SpeechRecognizer: Authorization status $status")
                }
                return RecordActor(statusFlow = emptyFlow(), stopRecording = {})
            }

            // Denied, or restricted by e.g. Screen Time.
            else -> return RecordActor(
                statusFlow = flowOf(
                    SpeakToRecordStatus.Error(SpeakToRecordError.SpeechRecognitionPermissionDenied)
                ),
                stopRecording = {}
            )
        }

        val speechRecognizer = SFSpeechRecognizer(locale = NSLocale.appLocale)
        if (!speechRecognizer.isAvailable()) {
            Logger.e(
                SpeakToRecordException("Recognizer isn't available"),
                "Recognizer isn't available, online=$isOnline"
            )
            val status = if (isOnline) {
                SpeakToRecordStatus.DeviceNotSupported
            } else {
                SpeakToRecordStatus.Error(SpeakToRecordError.Network)
            }
            return RecordActor(statusFlow = flowOf(status), stopRecording = {})
        }

        val recording = Recording(speechRecognizer, audioQueue, tracker, isOnline = { isOnline })
        // On the main thread, the task failed with kLSRErrorDomain 300, "Failed to initialize
        // recognizer", when it was started on the audio queue.
        recording.startRecognition()
        dispatch_async(audioQueue) { recording.startAudio() }
        return RecordActor(
            statusFlow = recording.statusFlow,
            stopRecording = { dispatch_async(audioQueue) { recording.stop() } },
            cancelRecording = { dispatch_async(audioQueue) { recording.cancel() } },
        )
    }
}

/**
 * One recording. Except [startRecognition], its functions run on the [audioQueue] only, so they
 * don't need any locking.
 */
private class Recording(
    // Held for the whole recording, so the recognizer isn't released while its task runs.
    private val speechRecognizer: SFSpeechRecognizer,
    private val audioQueue: dispatch_queue_t,
    private val tracker: Tracker,
    private val isOnline: () -> Boolean,
) {

    val statusFlow = MutableSharedFlow<SpeakToRecordStatus>(
        // The statuses are emitted before the flow is subscribed
        replay = 1,
        // Not acceptable to lose any events
        extraBufferCapacity = Int.MAX_VALUE,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val audioSession = AVAudioSession.sharedInstance()
    private val audioEngine = AVAudioEngine()
    private val recognitionRequest = SFSpeechAudioBufferRecognitionRequest().apply {
        shouldReportPartialResults = false
    }
    private var recognitionTask: SFSpeechRecognitionTask? = null

    private var isSessionActive = false
    private var isTapInstalled = false
    private var isListening = false
    private var isFinished = false

    /**
     * Called on the main thread, before [startAudio] is dispatched to the [audioQueue].
     */
    fun startRecognition() {
        recognitionTask = speechRecognizer.recognitionTaskWithRequest(recognitionRequest) { result, error ->
            // Called on the main queue.
            dispatch_async(audioQueue) { onRecognition(result, error) }
        }
    }

    fun startAudio() {
        audioSession.setCategory(AVAudioSessionCategoryRecord, AVAudioSessionModeMeasurement, options = 0u, null)
        audioSession.setActive(true, null)
        isSessionActive = true

        // Guard against invalid audio formats. When the microphone route/hardware is
        // not ready (e.g. missing permission, mic in use, no input available), the
        // input node can report a format with 0 channels or 0 sample rate. Calling
        // installTapOnBus with such a format raises an unrecoverable AVFAudio
        // exception (com.apple.coreaudio.avfaudio) that crashes the app.
        val inputNode = audioEngine.inputNode
        val recordingFormat = inputNode.outputFormatForBus(0u)
        if (recordingFormat.channelCount == 0u || recordingFormat.sampleRate == 0.0) {
            Logger.e(
                SpeakToRecordException("Invalid recording format"),
                "Invalid recording format: channelCount=${recordingFormat.channelCount}, " +
                    "sampleRate=${recordingFormat.sampleRate}"
            )
            recognitionTask?.cancel()
            finish(SpeakToRecordStatus.Error(SpeakToRecordError.MicrophoneUnavailable))
            return
        }

        inputNode.installTapOnBus(0u, bufferSize = 1024u, format = recordingFormat) { buffer, _ ->
            if (buffer != null) {
                recognitionRequest.appendAudioPCMBuffer(buffer)
            }
        }
        isTapInstalled = true

        audioEngine.prepare()
        // Fails when e.g. a phone call holds the microphone.
        if (!audioEngine.startAndReturnError(null)) {
            Logger.e(SpeakToRecordException("Audio engine failed to start"), "Audio engine failed to start")
            recognitionTask?.cancel()
            finish(SpeakToRecordStatus.Error(SpeakToRecordError.MicrophoneUnavailable))
            return
        }

        isListening = true
        statusFlow.tryEmit(SpeakToRecordStatus.ReadyToSpeak)
        Logger.d("SpeechRecognizer: Start listening, locale=${NSLocale.appLocale.localeIdentifier}")
        tracker.logEvent("speak_to_record_start")
    }

    fun stop() {
        // Nothing to stop when the start failed.
        if (!isListening) return
        isListening = false

        statusFlow.tryEmit(SpeakToRecordStatus.Recognizing)
        recognitionRequest.endAudio()
        stopAudio()
    }

    fun cancel() {
        if (isFinished) return
        Logger.d("SpeechRecognizer: Cancel")
        recognitionTask?.cancel()
        finish(status = null)
    }

    private fun onRecognition(result: SFSpeechRecognitionResult?, error: NSError?) {
        // e.g. the callback of a cancelled task.
        if (isFinished) return

        if (error != null) {
            val errorMessage = "${error.domain} ${error.code}: ${error.localizedDescription}"
            Logger.e(SpeakToRecordException(errorMessage), "SpeechRecognizer Error: $errorMessage")

            val status = error.toStatus().let {
                // Offline, the errors of the server recognition don't say it's the network.
                val isVague = it is SpeakToRecordStatus.Error &&
                    (it.reason == SpeakToRecordError.LanguageNotSupported || it.reason == SpeakToRecordError.Unknown)
                if (isVague && !isOnline()) SpeakToRecordStatus.Error(SpeakToRecordError.Network) else it
            }
            if (status is SpeakToRecordStatus.Error) {
                tracker.logEvent(
                    event = "speak_to_record_error",
                    params = mapOf("code" to error.code, "domain" to error.domain.orEmpty())
                )
            }
            finish(status)
            return
        }

        if (result != null && result.isFinal()) {
            val text = result.bestTranscription.formattedString
            Logger.d("SpeechRecognizer: Results received $text")
            finish(SpeakToRecordStatus.fromTranscript(text))
        }
    }

    /**
     * Releases the microphone and the audio session, then emits the [status], `null` to emit
     * nothing.
     */
    private fun finish(status: SpeakToRecordStatus?) {
        if (isFinished) return
        isFinished = true
        isListening = false

        stopAudio()
        recognitionRequest.endAudio()
        if (isSessionActive) {
            isSessionActive = false
            // Lets the other apps resume their audio.
            audioSession.setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        }
        status?.let(statusFlow::tryEmit)
    }

    private fun stopAudio() {
        audioEngine.stop()
        if (isTapInstalled) {
            isTapInstalled = false
            audioEngine.inputNode.removeTapOnBus(0u)
        }
    }
}

/**
 * Apple doesn't document the codes of these domains, they're the ones seen in the field.
 *
 * @return `null` for the errors to ignore.
 */
private fun NSError.toStatus(): SpeakToRecordStatus? {
    val reason = when {
        // The request was cancelled, e.g. the user stopped.
        code == 216L -> return null
        // "Retry", which is like no match.
        code == 1L || code == 203L -> return SpeakToRecordStatus.NoResult
        domain == ASSISTANT_ERROR_DOMAIN -> when (code) {
            // No speech detected.
            1110L -> return SpeakToRecordStatus.NoResult
            // A recognition is already running.
            1100L -> SpeakToRecordError.Busy
            // Siri and Dictation are disabled.
            1700L -> SpeakToRecordError.SpeechRecognitionPermissionDenied
            else -> SpeakToRecordError.Unknown
        }

        domain == LOCAL_SPEECH_ERROR_DOMAIN -> when (code) {
            // The speech assets of the language aren't installed.
            102L -> SpeakToRecordError.LanguageNotSupported
            // Siri and Dictation are disabled.
            201L -> SpeakToRecordError.SpeechRecognitionPermissionDenied
            else -> SpeakToRecordError.Unknown
        }

        domain == NSURLErrorDomain -> SpeakToRecordError.Network
        else -> SpeakToRecordError.Unknown
    }
    return SpeakToRecordStatus.Error(reason)
}

private const val ASSISTANT_ERROR_DOMAIN = "kAFAssistantErrorDomain"
private const val LOCAL_SPEECH_ERROR_DOMAIN = "kLSRErrorDomain"
