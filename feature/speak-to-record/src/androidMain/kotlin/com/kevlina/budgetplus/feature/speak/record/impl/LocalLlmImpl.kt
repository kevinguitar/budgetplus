package com.kevlina.budgetplus.feature.speak.record.impl

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.data.BookRepo
import com.kevlina.budgetplus.core.data.LocalLlm
import com.kevlina.budgetplus.core.data.LocalLlmRecord
import com.kevlina.budgetplus.core.data.remote.categoriesOf
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

/**
 * Gemini Nano through the ML Kit GenAI Prompt API. AICore runs the model and shares it between
 * the apps, so it adds nothing to the app size. Only some flagship devices support it.
 *
 * https://developers.google.com/ml-kit/genai/prompt/android
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class LocalLlmImpl(
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val bookRepo: BookRepo,
) : LocalLlm {

    private val model: GenerativeModel by lazy { Generation.getClient() }

    private var downloadJob: Job? = null

    override suspend fun isSupported(): Boolean {
        val status = checkStatus()
        return status != null && status != FeatureStatus.UNAVAILABLE
    }

    override fun prepare() {
        appScope.launch {
            if (checkStatus() == FeatureStatus.DOWNLOADABLE) {
                download()
            }
        }
    }

    override suspend fun parseRecord(
        instructions: String,
        text: String,
        type: RecordType,
    ): LocalLlmRecord? {
        when (checkStatus()) {
            FeatureStatus.AVAILABLE -> Unit
            FeatureStatus.DOWNLOADABLE -> {
                download()
                return null
            }
            // Downloading or unavailable.
            else -> return null
        }

        val categories = bookRepo.bookState.value?.categoriesOf(type).orEmpty()
        val request = generateContentRequest(TextPart(buildPrompt(instructions, text, categories))) {
            temperature = 0F
            topK = 1
            candidateCount = 1
            maxOutputTokens = 128
        }
        val output = model.generateContent(request).candidates.firstOrNull()?.text
        Logger.d("LocalLlm: Gemini Nano output $output")
        return output?.let(::parseOutput)
    }

    private suspend fun checkStatus(): Int? {
        return try {
            model.checkStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e, "LocalLlm: Failed to check the Gemini Nano status")
            null
        }
    }

    private fun download() {
        if (downloadJob?.isActive == true) return
        downloadJob = appScope.launch {
            try {
                model.download().collect { status ->
                    when (status) {
                        DownloadStatus.DownloadCompleted -> Logger.i("LocalLlm: Gemini Nano downloaded")
                        is DownloadStatus.DownloadFailed -> {
                            Logger.w(status.e, "LocalLlm: Failed to download Gemini Nano")
                        }

                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(e, "LocalLlm: Failed to download Gemini Nano")
            }
        }
    }

    // The Prompt API has no structured output for the dynamic categories, ask for JSON instead.
    private fun buildPrompt(instructions: String, text: String, categories: Set<String>): String = buildString {
        appendLine(instructions)
        if (categories.isNotEmpty()) {
            appendLine("The user's categories: " + categories.joinToString { "\"$it\"" })
        }
        appendLine(
            "Reply with only a JSON object with the keys \"name\", \"price\" and \"category\", " +
                "use null for the ones you leave out. For example: " +
                "{\"name\": \"Dinner\", \"price\": 10, \"category\": null}"
        )
        appendLine()
        append("The user said: \"").append(text).append('"')
    }

    private fun parseOutput(output: String): LocalLlmRecord? {
        val start = output.indexOf('{')
        val end = output.lastIndexOf('}')
        if (start !in 0..<end) return null

        val json = try {
            JSONObject(output.substring(start, end + 1))
        } catch (e: JSONException) {
            Logger.w(e, "LocalLlm: Gemini Nano didn't reply a JSON object")
            return null
        }

        val price = when (val value = if (json.isNull("price")) null else json.opt("price")) {
            is Number -> value.toDouble()
            is String -> value.replace(",", "").toDoubleOrNull()
            else -> null
        }
        return LocalLlmRecord(
            name = json.optStringOrNull("name"),
            price = price,
            category = json.optStringOrNull("category"),
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        return if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
    }
}
