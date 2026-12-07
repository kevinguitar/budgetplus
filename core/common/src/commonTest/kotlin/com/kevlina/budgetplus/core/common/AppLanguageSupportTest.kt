package com.kevlina.budgetplus.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageSupportTest {

    @Test
    fun `resolve supported app language returns korean for korean locale`() {
        assertEquals("ko", resolveSupportedAppLanguage(listOf("ko-KR")))
    }

    @Test
    fun `resolve supported app language returns japanese for japanese locale`() {
        assertEquals("ja", resolveSupportedAppLanguage(listOf("ja-JP")))
    }

    @Test
    fun `resolve supported app language returns zh-tw for traditional chinese locale`() {
        assertEquals("zh-tw", resolveSupportedAppLanguage(listOf("zh-Hant-TW")))
    }

    @Test
    fun `resolve supported app language returns zh-hk for hong kong locales`() {
        assertEquals("zh-hk", resolveSupportedAppLanguage(listOf("zh-Hant-HK")))
        assertEquals("zh-hk", resolveSupportedAppLanguage(listOf("zh-HK")))
    }

    @Test
    fun `resolve supported app language returns zh-mo for macau locales`() {
        assertEquals("zh-mo", resolveSupportedAppLanguage(listOf("zh-Hant-MO")))
        assertEquals("zh-mo", resolveSupportedAppLanguage(listOf("zh-MO")))
    }

    @Test
    fun `resolve supported app language returns zh-tw for traditional chinese without a known region`() {
        assertEquals("zh-tw", resolveSupportedAppLanguage(listOf("zh-Hant")))
        assertEquals("zh-tw", resolveSupportedAppLanguage(listOf("zh-Hant-US")))
    }

    @Test
    fun `picker shows a single traditional chinese option`() {
        assertEquals(1, supportedAppLanguages.count { it.displayName.contains("繁體中文") })
    }

    @Test
    fun `traditional chinese code follows the device region`() {
        val traditionalChinese = supportedAppLanguages.first { it.code == "zh-tw" }
        assertEquals("zh-hk", traditionalChinese.codeForRegion("HK"))
        assertEquals("zh-mo", traditionalChinese.codeForRegion("MO"))
        assertEquals("zh-tw", traditionalChinese.codeForRegion("TW"))
        assertEquals("zh-tw", traditionalChinese.codeForRegion("US"))
        assertEquals("zh-tw", traditionalChinese.codeForRegion(null))
    }

    @Test
    fun `other languages ignore the device region`() {
        val japanese = supportedAppLanguages.first { it.code == "ja" }
        assertEquals("ja", japanese.codeForRegion("HK"))
        val simplifiedChinese = supportedAppLanguages.first { it.code == "zh-cn" }
        assertEquals("zh-cn", simplifiedChinese.codeForRegion("HK"))
    }

    @Test
    fun `resolve supported app language returns zh-cn for simplified chinese in hong kong`() {
        assertEquals("zh-cn", resolveSupportedAppLanguage(listOf("zh-Hans-HK")))
    }

    @Test
    fun `resolve supported app language returns zh-cn for simplified chinese locale`() {
        assertEquals("zh-cn", resolveSupportedAppLanguage(listOf("zh-Hans-CN")))
    }

    @Test
    fun `resolve supported app language returns english for english locale`() {
        assertEquals("en", resolveSupportedAppLanguage(listOf("en-US")))
    }

    @Test
    fun `resolve supported app language returns first supported language`() {
        assertEquals("ja", resolveSupportedAppLanguage(listOf("fr-FR", "ja-JP", "ko-KR")))
    }

    @Test
    fun `resolve supported app language falls back to null for unsupported languages`() {
        assertEquals(null, resolveSupportedAppLanguage(listOf("fr-FR", "de-DE")))
    }

    @Test
    fun `resolve supported app language falls back to null for empty list`() {
        assertEquals(null, resolveSupportedAppLanguage(emptyList()))
    }
}
