package com.kevlina.budgetplus.feature.speak.record

/**
 * Represents the various states or results of a speech-to-record process.
 */
sealed interface SpeakToRecordStatus {

    data object DeviceNotSupported : SpeakToRecordStatus

    data object ReadyToSpeak : SpeakToRecordStatus

    data object Recognizing : SpeakToRecordStatus

    /**
     * The speech is converted to [text], which is being parsed into a record.
     */
    data class Transcribed(val text: String) : SpeakToRecordStatus

    data object NoResult : SpeakToRecordStatus

    data class Error(val reason: SpeakToRecordError) : SpeakToRecordStatus

    data class Success(
        val name: String,
        val price: Double?,
        /**
         * One of the categories the parser was given, `null` when none of them is inferred.
         */
        val category: String? = null,
    ) : SpeakToRecordStatus

    companion object {

        fun fromTranscript(text: String?): SpeakToRecordStatus {
            return if (text.isNullOrBlank()) NoResult else Transcribed(text)
        }
    }
}

/**
 * Why the speech recognition failed. Each platform maps its own error codes to these, so the
 * messages are localized in one place.
 */
enum class SpeakToRecordError {
    Network,
    Busy,
    LanguageNotSupported,
    MicrophoneUnavailable,
    MicrophonePermissionDenied,
    SpeechRecognitionPermissionDenied,
    Unknown,
}
