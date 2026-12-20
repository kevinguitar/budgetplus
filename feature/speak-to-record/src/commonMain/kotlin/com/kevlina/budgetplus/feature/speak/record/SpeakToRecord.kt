package com.kevlina.budgetplus.feature.speak.record

import kotlinx.coroutines.flow.Flow

interface SpeakToRecord {

    /**
     * Start the speech recognition service, interact with [RecordActor] to listen
     * to all possible statues, and stop recording.
     */
    fun startRecording(): RecordActor

}

class RecordActor(
    val statusFlow: Flow<SpeakToRecordStatus>,
    val stopRecording: () -> Unit,
    /**
     * Gives up the recording without a result, e.g. when the recognition takes too long.
     */
    val cancelRecording: () -> Unit = {},
)
