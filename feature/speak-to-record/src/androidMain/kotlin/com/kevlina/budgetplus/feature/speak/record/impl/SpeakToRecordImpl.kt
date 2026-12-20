package com.kevlina.budgetplus.feature.speak.record.impl

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.feature.speak.record.RecordActor
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecord
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordError
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import java.util.Locale

@ContributesBinding(AppScope::class)
internal class SpeakToRecordImpl(
    private val context: Context,
    private val tracker: Tracker,
) : SpeakToRecord {

    override fun startRecording(): RecordActor {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Logger.e(SpeakToRecordException("Feature is not supported"), "Feature is not supported")
            return RecordActor(
                statusFlow = flowOf(SpeakToRecordStatus.DeviceNotSupported),
                stopRecording = {}
            )
        }

        val statusFlow = MutableSharedFlow<SpeakToRecordStatus>(
            // Not acceptable to lose any events
            extraBufferCapacity = Int.MAX_VALUE,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.setRecognitionListener(object : SimpleRecognitionListener() {
            override fun onReadyForSpeech(bundle: Bundle) {
                Logger.d("SpeechRecognizer: Ready for speech")
                statusFlow.tryEmit(SpeakToRecordStatus.ReadyToSpeak)
            }

            override fun onResults(results: Bundle) {
                recognizer.destroy()

                val data = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                Logger.d("SpeechRecognizer: Results received $data")
                // First element is the most likely candidate.
                statusFlow.tryEmit(SpeakToRecordStatus.fromTranscript(data?.firstOrNull()))
            }

            override fun onError(code: Int) {
                recognizer.destroy()

                Logger.e(SpeakToRecordException("Error $code"), "SpeechRecognizer Error $code")
                val status = SpeakToRecordStatus.fromErrorCode(code).let {
                    // Without the language downloaded for offline use, the recognizer needs the
                    // server, and reports the language as unavailable when it's offline.
                    if (it.isLanguageError && !context.isOnline()) {
                        SpeakToRecordStatus.Error(SpeakToRecordError.Network)
                    } else {
                        it
                    }
                }
                statusFlow.tryEmit(status)

                if (status is SpeakToRecordStatus.Error) {
                    tracker.logEvent(
                        event = "speak_to_record_error",
                        params = mapOf("code" to code)
                    )
                }
            }
        })

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                Locale.getDefault().toLanguageTag()
            )

        Logger.d("SpeechRecognizer: Start listening, locale=${Locale.getDefault()}")
        tracker.logEvent("speak_to_record_start")
        recognizer.startListening(recognizerIntent)

        return RecordActor(
            statusFlow = statusFlow,
            stopRecording = {
                statusFlow.tryEmit(SpeakToRecordStatus.Recognizing)
                recognizer.stopListening()
            },
            cancelRecording = {
                recognizer.cancel()
                recognizer.destroy()
            }
        )
    }
}

private fun SpeakToRecordStatus.Companion.fromErrorCode(code: Int): SpeakToRecordStatus {
    val reason = when (code) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            -> SpeakToRecordError.Network

        SpeechRecognizer.ERROR_AUDIO -> SpeakToRecordError.MicrophoneUnavailable

        // The user said nothing, or nothing which could be recognized.
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        SpeechRecognizer.ERROR_NO_MATCH,
            -> return SpeakToRecordStatus.NoResult

        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS,
            -> SpeakToRecordError.Busy

        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeakToRecordError.MicrophonePermissionDenied

        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            -> SpeakToRecordError.LanguageNotSupported

        else -> SpeakToRecordError.Unknown
    }
    return SpeakToRecordStatus.Error(reason)
}

private val SpeakToRecordStatus.isLanguageError: Boolean
    get() = this is SpeakToRecordStatus.Error && reason == SpeakToRecordError.LanguageNotSupported

private fun Context.isOnline(): Boolean {
    val connectivityManager = getSystemService(ConnectivityManager::class.java) ?: return true
    val capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
    return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}
