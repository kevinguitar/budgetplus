package com.kevlina.budgetplus.speak.record.impl

import androidx.datastore.preferences.core.booleanPreferencesKey
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.data.LocalLlmRecord
import com.kevlina.budgetplus.core.data.fixtures.FakeAppLanguageProvider
import com.kevlina.budgetplus.core.data.fixtures.FakeBookRepo
import com.kevlina.budgetplus.core.data.fixtures.FakeLocalLlm
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import com.kevlina.budgetplus.core.data.remote.Book
import com.kevlina.budgetplus.core.settings.api.SpeakToRecordSettings
import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus
import com.kevlina.budgetplus.feature.speak.record.impl.SpeakResultParser
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpeakResultParserTest {

    @Test
    fun `parse normal phrase`() = runTest {
        val result = createParser().parse("Bento 100", RecordType.Expense)
        assertEquals(
            SpeakToRecordStatus.Success(
                name = "Bento",
                price = 100.0
            ),
            result
        )
    }

    @Test
    fun `parse normal phrase with dollar`() = runTest {
        val result = createParser().parse("Bento 100 dollar", RecordType.Expense)
        assertEquals(
            SpeakToRecordStatus.Success(
                name = "Bento",
                price = 100.0
            ),
            result
        )
    }

    @Test
    fun `parse normal phrase without space`() = runTest {
        val result = createParser().parse("Bento100dollar", RecordType.Expense)
        assertEquals(
            SpeakToRecordStatus.Success(
                name = "Bento",
                price = 100.0
            ),
            result
        )
    }

    @Test
    fun `parse price with decimal`() = runTest {
        val result = createParser().parse("Supermarket 56.32", RecordType.Expense)
        assertEquals(
            SpeakToRecordStatus.Success(
                name = "Supermarket",
                price = 56.32
            ),
            result
        )
    }

    @Test
    fun `parse name with number`() = runTest {
        val result = createParser().parse("5 star hotel 9999", RecordType.Expense)
        assertEquals(
            SpeakToRecordStatus.Success(
                name = "5 star hotel",
                price = 9999.0
            ),
            result
        )
    }

    @Test
    fun `blank text has no result`() = runTest {
        assertEquals(SpeakToRecordStatus.NoResult, createParser().parse("  ", RecordType.Expense))
        assertEquals(SpeakToRecordStatus.NoResult, createParser().parse(null, RecordType.Expense))
    }

    @Test
    fun `use the local LLM by default when the device supports it`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "Dinner", price = 10.0, category = "Food")
        )

        val result = createParser(localLlm).parse("I paid $10 for the dinner", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "Dinner", price = 10.0, category = "Food"),
            result
        )
        assertEquals("I paid $10 for the dinner", localLlm.lastText)
        assertEquals(RecordType.Expense, localLlm.lastType)
        assertEquals("local_llm", tracker.lastEvent?.second?.get("parser"))
    }

    @Test
    fun `do not use the local LLM when the user turned it off`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "Dinner", price = 10.0, category = "Food")
        )
        val preference = FakePreference {
            set(booleanPreferencesKey("speakToRecordUseLocalLlm"), false)
        }

        val result = createParser(localLlm, preference).parse("I paid $10 for the dinner", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "I paid for the dinner", price = 10.0),
            result
        )
        assertNull(localLlm.lastText)
        assertEquals("smart", tracker.lastEvent?.second?.get("parser"))
    }

    @Test
    fun `do not use the local LLM when the device does not support it`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = false,
            record = LocalLlmRecord(name = "Dinner", price = 10.0, category = "Food")
        )

        val result = createParser(localLlm).parse("I paid $10 for the dinner", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "I paid for the dinner", price = 10.0),
            result
        )
        assertNull(localLlm.lastText)
    }

    @Test
    fun `fall back to the rule-based parser when the local LLM fails`() = runTest {
        val localLlm = FakeLocalLlm(isSupported = true, record = null)

        val result = createParser(localLlm).parse("Taxi 15 dollars", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "Taxi", price = 15.0),
            result
        )
        assertEquals("smart", tracker.lastEvent?.second?.get("parser"))
    }

    @Test
    fun `fill in what the local LLM leaves out with the rule-based parser`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = " ", price = null, category = null)
        )

        val result = createParser(localLlm).parse("Food court lunch 12 dollars", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "Food court lunch", price = 12.0, category = "Food"),
            result
        )
    }

    @Test
    fun `ignore the local LLM name which isn't in the user's words`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "Coffee", price = 500.0, category = "Food")
        )

        val result = createParser(localLlm).parse("スタバでコーヒー 500円", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "スタバでコーヒー", price = 500.0, category = "Food"),
            result
        )
    }

    @Test
    fun `accept the local LLM name in the user's words with a different case`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "Coffees and bagel", price = 12.0, category = "Food")
        )

        val result = createParser(localLlm).parse("2 coffees and a bagel for 12 dollars", RecordType.Expense)

        assertEquals("Coffees and bagel", (result as SpeakToRecordStatus.Success).name)
    }

    @Test
    fun `prefer the spelled out amount over the local LLM price`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "택시비", price = 10_000.0, category = "Transport")
        )

        val result = createParser(localLlm).parse("택시비 만 오천 원", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "택시비", price = 15_000.0, category = "Transport"),
            result
        )
    }

    @Test
    fun `match the local LLM category to the user's category`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "Bus", price = 2.5, category = " transport ")
        )

        val result = createParser(localLlm).parse("Bus 2.5", RecordType.Expense)

        assertEquals("Transport", (result as SpeakToRecordStatus.Success).category)
    }

    @Test
    fun `pick from the categories of the record type`() = runTest {
        val result = createParser().parse("Food truck 9", RecordType.Income)

        assertEquals(
            SpeakToRecordStatus.Success(name = "Food truck", price = 9.0, category = null),
            result
        )
    }

    @Test
    fun `drop the local LLM category which isn't one of the user's categories`() = runTest {
        val localLlm = FakeLocalLlm(
            isSupported = true,
            record = LocalLlmRecord(name = "Movie", price = 12.0, category = "Entertainment")
        )

        val result = createParser(localLlm).parse("Movie 12", RecordType.Expense)

        assertEquals(
            SpeakToRecordStatus.Success(name = "Movie", price = 12.0, category = null),
            result
        )
    }

    private val tracker = FakeTracker()

    private fun TestScope.createParser(
        localLlm: FakeLocalLlm = FakeLocalLlm(),
        preference: FakePreference = FakePreference(),
    ) = SpeakResultParser(
        settings = SpeakToRecordSettings(
            appScope = backgroundScope,
            preference = preference,
            localLlm = localLlm,
            tracker = tracker,
        ),
        localLlm = localLlm,
        bookRepo = FakeBookRepo(
            book = Book(
                expenseCategories = setOf("Food", "Transport", "Daily"),
                incomeCategories = setOf("Salary"),
            )
        ),
        appLanguageProvider = FakeAppLanguageProvider(),
        tracker = tracker,
    )
}
