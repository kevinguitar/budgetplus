package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.common.RecordType

/**
 * The on-device large language model: Gemini Nano (ML Kit GenAI Prompt API) on Android, and
 * Apple Foundation Models on iOS. Only the flagship devices support it.
 */
interface LocalLlm {

    /**
     * Whether this device can run the model. The model doesn't have to be downloaded yet, see
     * [prepare].
     */
    suspend fun isSupported(): Boolean

    /**
     * Starts to download the model when the system hasn't done it yet. Returns right away, a
     * [parseRecord] call before the download completes returns `null`.
     */
    fun prepare()

    /**
     * Extracts a record from the [text] the user said.
     *
     * @param instructions what the model is asked to do.
     * @param type the model picks the category from the current book's categories of this type.
     *  It may still return a category outside of them, the caller is responsible to validate it.
     * @return `null` when the model isn't available or fails to answer.
     */
    suspend fun parseRecord(
        instructions: String,
        text: String,
        type: RecordType,
    ): LocalLlmRecord?
}

data class LocalLlmRecord(
    val name: String?,
    val price: Double?,
    val category: String?,
)
