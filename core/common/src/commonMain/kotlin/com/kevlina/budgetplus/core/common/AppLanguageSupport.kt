package com.kevlina.budgetplus.core.common

/**
 * @param code the value written to `AppleLanguages` on iOS. For Traditional Chinese, use
 *  [codeForRegion] instead, so Hong Kong and Macau get their own copy.
 * @param iosPrefixes iOS preferred-language prefixes that map to this language.
 */
data class SupportedAppLanguage(
    val displayName: String,
    val code: String,
    val iosPrefixes: List<String> = listOf(code),
)

private const val TRADITIONAL_CHINESE = "zh-tw"

// Hong Kong and Macau share the Traditional Chinese option, and the region picks the variant.
private val traditionalChineseRegionCodes = mapOf("HK" to "zh-hk", "MO" to "zh-mo")

val supportedAppLanguages = listOf(
    SupportedAppLanguage(
        displayName = "繁體中文",
        code = TRADITIONAL_CHINESE,
        iosPrefixes = listOf("zh-Hant", "zh-TW", "zh-HK", "zh-MO"),
    ),
    SupportedAppLanguage(displayName = "简体中文", code = "zh-cn", iosPrefixes = listOf("zh-Hans")),
    SupportedAppLanguage(displayName = "日本語", code = "ja"),
    SupportedAppLanguage(displayName = "한국어", code = "ko"),
    SupportedAppLanguage(displayName = "English", code = "en"),
)

/** Returns the `AppleLanguages` code for this language in [region], an ISO 3166 country code. */
fun SupportedAppLanguage.codeForRegion(region: String?): String =
    if (code == TRADITIONAL_CHINESE) traditionalChineseRegionCodes[region?.uppercase()] ?: code else code

fun resolveSupportedAppLanguage(preferredLanguages: Iterable<String>): String? =
    preferredLanguages.firstNotNullOfOrNull { language ->
        supportedAppLanguages
            .firstOrNull { supported -> supported.iosPrefixes.any { language.startsWith(it, ignoreCase = true) } }
            ?.codeForRegion(language.regionSubtag())
    }

// iOS appends the device region to preferred languages, for example zh-Hant-HK.
private fun String.regionSubtag(): String? =
    split('-', '_').drop(1).firstOrNull { it.length == 2 && it.all(Char::isLetter) }
