package com.kevlina.budgetplus.feature.speak.record.impl

import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.data.AppLanguageProvider
import com.kevlina.budgetplus.core.data.BookRepo
import com.kevlina.budgetplus.core.data.LocalLlm
import com.kevlina.budgetplus.core.data.LocalLlmRecord
import com.kevlina.budgetplus.core.data.remote.categoriesOf
import com.kevlina.budgetplus.core.settings.api.SpeakToRecordSettings
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Parses what the user said into a record. Uses the on-device LLM when it's turned on and
 * available, and falls back to [SmartSpeechParser] for whatever the LLM can't answer.
 */
@Inject
class SpeakResultParser(
    private val settings: SpeakToRecordSettings,
    private val localLlm: LocalLlm,
    private val bookRepo: BookRepo,
    private val appLanguageProvider: AppLanguageProvider,
    private val tracker: Tracker,
) {

    /**
     * @param type the result's category is always one of the current book's categories of this
     *  type.
     */
    suspend fun parse(text: String?, type: RecordType): SpeakToRecordStatus {
        if (text.isNullOrBlank()) {
            return SpeakToRecordStatus.NoResult
        }

        val categories = bookRepo.bookState.value?.categoriesOf(type).orEmpty().toList()
        val smartResult = SmartSpeechParser.parse(text, categories)
        val llmResult = if (settings.shouldUseLocalLlm()) {
            parseWithLocalLlm(text, type)
        } else {
            null
        }

        val result = if (llmResult == null) {
            smartResult
        } else {
            SpeakToRecordStatus.Success(
                name = llmResult.name
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && it.isInUserWords(text) }
                    ?: smartResult.name,
                // The LLM misreads the numerals sometimes, e.g. 10,000 for "만 오천 원" (15,000).
                price = SmartSpeechParser.findAmount(text)?.takeIf { it.isSpelledOut }?.value
                    ?: llmResult.price?.takeIf { it > 0 }
                    ?: smartResult.price,
                category = llmResult.category
                    ?.trim()
                    ?.let { category -> categories.find { it.equals(category, ignoreCase = true) } }
                    ?: smartResult.category,
            )
        }

        Logger.d("SpeakResultParser: Parsed $result, llm=${llmResult != null}")
        tracker.logEvent(
            event = "speak_to_record_success",
            params = mapOf(
                "parser" to if (llmResult == null) "smart" else "local_llm",
                "has_price" to (result.price != null),
                "has_category" to (result.category != null),
            )
        )
        return result
    }

    private suspend fun parseWithLocalLlm(text: String, type: RecordType): LocalLlmRecord? {
        val start = TimeSource.Monotonic.markNow()
        val result = try {
            withTimeoutOrNull(localLlmTimeout) {
                localLlm.parseRecord(
                    instructions = buildInstructions(appLanguageProvider.getLanguage()),
                    text = text,
                    type = type,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(e, "SpeakResultParser: Local LLM failed")
            null
        }

        Logger.d("SpeakResultParser: Local LLM returned $result in ${start.elapsedNow()}")
        if (result == null) {
            tracker.logEvent("speak_to_record_local_llm_failed")
        }
        return result
    }

    /**
     * Small models sometimes translate the name despite the instructions, e.g. "Coffee" for
     * "スタバでコーヒー 500円". Only accept a name whose letters are all in what the user said.
     */
    private fun String.isInUserWords(text: String): Boolean {
        val userLetters = text.lowercase().toSet()
        return lowercase().all { !it.isLetter() || it in userLetters }
    }

    /**
     * The instructions are in English, the language both models follow the best, while the user
     * can speak any language. The speech is recognized in the app language, so telling the model
     * the language, e.g. Traditional Chinese, keeps the name in the right script.
     *
     * The categories aren't listed here, each [LocalLlm] gives them to its model in its own way.
     */
    private fun buildInstructions(appLanguage: String): String = buildString {
        appendLine("You turn what a user said to a budgeting app into a record of an expense or an income.")
        languageNames[appLanguage.lowercase()]?.let { appendLine("The user speaks $it.") }
        appendLine(
            "- name: what the money was spent on or received for, usually 1 to 3 words, in the user's " +
                "own words. Never translate them. Leave out the amount, the currency and the filler words " +
                "like \"I paid\" or \"for the\". Start with a capital letter in the languages which have " +
                "letter cases, e.g. \"Dinner\" for \"I paid \$10 for the dinner\"."
        )
        appendLine(
            "- price: the amount as a plain number, e.g. 10 for \"\$10\", 1250 for \"1,250 dollars\", " +
                "150 for \"一百五十元\" and 10000 for \"만 원\". Leave it out when the user doesn't say " +
                "an amount."
        )
        appendLine(
            "- category: the one of the user's categories which fits the record the best. " +
                "Leave it out when none of them fits."
        )
    }
}

// The values of the app_language string resource.
private val languageNames = mapOf(
    "en" to "English",
    "zh-tw" to "Traditional Chinese",
    "zh-cn" to "Simplified Chinese",
    "ja" to "Japanese",
    "ko" to "Korean",
)

// The model may need a few seconds for the first prompt after it's loaded.
private val localLlmTimeout = 6.seconds
