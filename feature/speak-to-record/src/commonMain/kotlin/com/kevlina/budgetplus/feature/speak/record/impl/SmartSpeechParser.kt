package com.kevlina.budgetplus.feature.speak.record.impl

import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus

/**
 * The rule-based parser, used when the on-device LLM isn't available or is turned off.
 *
 * - The amount can be anywhere in the sentence. When there are several numbers, the one with a
 *   currency, e.g. "$12", "12 dollars" or "12元", wins over the others, otherwise the last one.
 * - The name is the sentence without the amount.
 * - The category is only picked when the sentence mentions one of the [categories] by name.
 */
internal object SmartSpeechParser {

    fun parse(text: String, categories: Collection<String>): SpeakToRecordStatus.Success {
        val amount = findAmount(text)
        val name = if (amount == null) {
            text.trim()
        } else {
            text.removeRange(amount.range).cleanUpName()
        }
        return SpeakToRecordStatus.Success(
            name = name,
            price = amount?.value,
            category = findCategory(text, categories),
        )
    }

    class Amount(
        val value: Double,
        val range: IntRange,
        val hasCurrency: Boolean,
        /**
         * Said in CJK or Korean numerals, e.g. "一百五十元" or "만 오천 원". The parser reads them
         * more reliably than the on-device LLM.
         */
        val isSpelledOut: Boolean,
    )

    fun findAmount(text: String): Amount? {
        val arabicAmounts = arabicAmountRegex.findAll(text).mapNotNull { match ->
            val number = match.groupValues[2].replace(",", "").toDoubleOrNull()
                ?: return@mapNotNull null
            val multiplier = match.groupValues[3].firstOrNull()?.let(::multiplierOf) ?: 1L
            Amount(
                value = number * multiplier,
                range = match.range,
                hasCurrency = match.groupValues[1].isNotEmpty() || match.groupValues[4].isNotEmpty(),
                isSpelledOut = false,
            )
        }
        // Numerals are only treated as amounts with a currency, otherwise "一杯咖啡" would be 1
        // cup of coffee for 1 dollar.
        val numeralAmounts = numeralAmountRegex.findAll(text).mapNotNull { match ->
            findNumeralAmount(text, match)
        }

        val amounts = mutableListOf<Amount>()
        // A longer amount wins over the parts of it, e.g. "1만 5천 원" over "5천 원".
        (arabicAmounts + numeralAmounts)
            .filter { it.value > 0 }
            .sortedWith(compareBy({ it.range.first }, { -it.range.last }))
            .forEach { amount ->
                val isPartOfOther = amounts.any { other ->
                    amount.range.first >= other.range.first && amount.range.last <= other.range.last
                }
                if (!isPartOfOther) amounts.add(amount)
            }
        return amounts.lastOrNull { it.hasCurrency } ?: amounts.lastOrNull()
    }

    /**
     * The numerals may come with the end of the previous word, e.g. the particle "이" in
     * "커피값이 만 원", or a word made of numerals, e.g. "오이 천 원" (cucumber 1,000 won). Drop
     * the groups from the start until the rest is a valid number.
     */
    private fun findNumeralAmount(text: String, match: MatchResult): Amount? {
        // The numerals are at the start of the match.
        val numeralsEnd = match.range.first + match.groupValues[1].length
        var start = match.range.first
        while (start < numeralsEnd) {
            val candidate = text.substring(start, numeralsEnd)
            val isAttachedToWord = start > 0 && text[start - 1].isHangul() && text[start].isHangul()
            val value = if (isAttachedToWord) null else parseNumerals(candidate)
            if (value != null) {
                // Plain digits are left to the Arabic amounts.
                if (candidate.none { cjkDigitOf(it) != null || multiplierOf(it) != null }) return null
                return Amount(
                    value = value,
                    range = start..match.range.last,
                    hasCurrency = true,
                    isSpelledOut = true,
                )
            }
            val nextGroup = candidate.indexOfFirst { it.isWhitespace() }
            if (nextGroup < 0) return null
            start += nextGroup + 1
        }
        return null
    }

    /**
     * Parses the CJK and Korean numerals, mixed with digits, e.g. "一百零五", "1萬5千" and
     * "만 오천". Includes the Chinese spoken shorthands like "一百五" (150) and "一萬二" (12,000).
     *
     * @return `null` when it isn't a valid number, e.g. two digits in a row.
     */
    private fun parseNumerals(numerals: String): Double? {
        var total = 0.0
        var section = 0.0
        var digit: Double? = null
        var isDigitSpelledOut = false
        var lastUnit = 1L
        var isAfterZero = false

        for (token in numeralTokenRegex.findAll(numerals).map { it.value }) {
            val arabic = token.toDoubleOrNull()
            val charDigit = cjkDigitOf(token.first())
            val unit = multiplierOf(token.first())
            when {
                arabic != null || (charDigit != null && charDigit > 0) -> {
                    if (digit != null) return null
                    digit = arabic ?: charDigit?.toDouble()
                    isDigitSpelledOut = arabic == null
                }

                charDigit == 0L -> {
                    isAfterZero = true
                    digit = null
                }

                unit != null && unit >= 10_000 -> {
                    section += digit ?: 0.0
                    total += (if (section == 0.0) 1.0 else section) * unit
                    section = 0.0
                    digit = null
                    lastUnit = unit
                    isAfterZero = false
                }

                unit != null -> {
                    section += (digit ?: 1.0) * unit
                    digit = null
                    lastUnit = unit
                    isAfterZero = false
                }

                else -> return null
            }
        }

        val trailingDigit = digit ?: 0.0
        section += if (lastUnit >= 100 && !isAfterZero && isDigitSpelledOut) {
            // The shorthand: the trailing digit is one unit below the last unit.
            trailingDigit * lastUnit / 10
        } else {
            trailingDigit
        }
        return (total + section).takeIf { it > 0 }
    }

    private fun Char.isHangul() = this in '\uAC00'..'\uD7A3'

    private fun cjkDigitOf(char: Char): Long? = when (char) {
        '零', '〇', '영' -> 0
        '一', '일' -> 1
        '二', '兩', '两', '이' -> 2
        '三', '삼' -> 3
        '四', '사' -> 4
        '五', '오' -> 5
        '六', '육' -> 6
        '七', '칠' -> 7
        '八', '팔' -> 8
        '九', '구' -> 9
        else -> null
    }

    private fun multiplierOf(char: Char): Long? = when (char) {
        '十', '십' -> 10
        '百', '백' -> 100
        '千', '천' -> 1_000
        '萬', '万', '만' -> 10_000
        '億', '亿', '억' -> 100_000_000
        else -> null
    }

    private fun findCategory(text: String, categories: Collection<String>): String? {
        val lowercaseText = text.lowercase()
        return categories
            .mapNotNull { category ->
                // Ignore the emojis and symbols, e.g. "🍔 Food" is mentioned as "food".
                val keyword = category
                    .filter { it.isLetterOrDigit() || it.isWhitespace() }
                    .trim()
                    .lowercase()
                if (keyword.isNotEmpty() && lowercaseText.containsWord(keyword)) {
                    category to keyword
                } else {
                    null
                }
            }
            // The most specific one wins, e.g. "Fast Food" over "Food".
            .maxByOrNull { (_, keyword) -> keyword.length }
            ?.first
    }

    /**
     * Whether [keyword] is in the text as a whole word, so "Rent" isn't found in "parent".
     * Languages which don't separate words with spaces, e.g. Chinese and Japanese, always match.
     */
    private fun String.containsWord(keyword: String): Boolean {
        var index = indexOf(keyword)
        while (index >= 0) {
            val before = getOrNull(index - 1)
            val after = getOrNull(index + keyword.length)
            if (isWordBoundary(before, keyword.first()) && isWordBoundary(after, keyword.last())) {
                return true
            }
            index = indexOf(keyword, startIndex = index + 1)
        }
        return false
    }

    private fun isWordBoundary(neighbor: Char?, edge: Char): Boolean {
        return neighbor == null || !neighbor.isSpacedWordChar() || !edge.isSpacedWordChar()
    }

    /**
     * Letters and digits of the scripts which separate words with spaces. The CJK scripts start
     * from U+2E80.
     */
    private fun Char.isSpacedWordChar() = isLetterOrDigit() && code < 0x2E80

    private fun String.cleanUpName(): String {
        return replace(whitespacesRegex, " ")
            .trim { it.isWhitespace() || it in namePunctuations }
    }
}

private const val namePunctuations = ",.，。、:：;；!！?？-–—"

private val whitespacesRegex = Regex("\\s+")

private const val currencyPrefix = "NT\\$|HK\\$|US\\$|\\$|¥|￥|€|£|₩|₫|฿|₹|₱"

// The longer names go first, the alternation takes the first match.
private const val cjkCurrencySuffix = "新台幣|台幣|美元|美金|港元|港幣|日圓|日元|韓元|人民幣|人民币|歐元|欧元|" +
    "塊錢|块钱|元|塊|块|圓|圆|円|ドル|ウォン|원|달러"

private const val latinCurrencySuffix = "dollars|dollar|bucks|buck|usd|twd|ntd|nt|hkd|sgd|jpy|yen|krw|won|" +
    "euros|euro|eur|pounds|pound|gbp|cny|rmb"

/**
 * Groups:
 * 1. The currency prefix, e.g. "$".
 * 2. The number, e.g. "1,200" or "4.5".
 * 3. The CJK multiplier, e.g. "1.5萬" or "1만".
 * 4. The currency suffix, e.g. "dollars" or "元".
 */
private val arabicAmountRegex = Regex(
    pattern = "($currencyPrefix)?\\s?" +
        "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)" +
        "\\s?([十百千萬万億亿백천만억])?" +
        "(?:\\s?((?:$latinCurrencySuffix)\\b|$cjkCurrencySuffix))?",
    option = RegexOption.IGNORE_CASE
)

private const val numeralChars = "零〇一二兩两三四五六七八九十百千萬万億亿영일이삼사오육칠팔구십백천만억"

// A group of digits and numerals, e.g. "1萬5千" or "오천".
private const val numeralGroup = "(?:\\d+(?:\\.\\d+)?|[$numeralChars])+"

/**
 * Group 1: the numerals, the groups can be separated by spaces in Korean, e.g. "만 오천".
 */
private val numeralAmountRegex = Regex(
    "($numeralGroup(?:\\s$numeralGroup)*)\\s?(?:$cjkCurrencySuffix)"
)

private val numeralTokenRegex = Regex("\\d+(?:\\.\\d+)?|\\S")
