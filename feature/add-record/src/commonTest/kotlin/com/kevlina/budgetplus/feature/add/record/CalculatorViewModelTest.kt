package com.kevlina.budgetplus.feature.add.record

import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.kevlina.budgetplus.core.common.ExpressionEvaluator
import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.data.fixtures.FakeBookRepo
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import com.kevlina.budgetplus.core.data.fixtures.FakeVibratorManager
import com.kevlina.budgetplus.core.data.remote.Book
import com.kevlina.budgetplus.core.settings.api.CalculatorSettings
import com.kevlina.budgetplus.core.unit.test.BaseTest
import com.kevlina.budgetplus.feature.add.record.ui.CalculatorAction
import com.kevlina.budgetplus.feature.add.record.ui.CalculatorButton
import com.kevlina.budgetplus.feature.freeze.FreezeBookViewModel
import com.kevlina.budgetplus.feature.freeze.createFreezeBookVm
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalculatorViewModelTest: BaseTest(observeComposeSnapshots = true) {

    @Test
    fun `clearing the pricing`() = runTest {
        val calculator = createCalculator()
        val statement = "36"
        calculator.input(statement)
        assertEquals(statement, calculator.priceText.text)

        calculator.clearPrice()
        assertEquals(CalculatorViewModel.EMPTY_PRICE, calculator.priceText.text)
    }

    @Test
    fun `evaluating the result`() = runTest {
        val calculator = createCalculator()
        calculator.needEvaluate.test {
            assertFalse(awaitItem())
            calculator.input("3×6")
            assertTrue(awaitItem())
            calculator.evaluate()
            assertFalse(awaitItem())
            assertEquals("18", calculator.priceText.text)
        }
    }

    @Test
    fun `complicated statement should be evaluated correctly`() = runTest {
        val calculator = createCalculator()
        calculator.input("2.54+1.65×64.2÷9.01")
        calculator.evaluate()
        assertEquals("14.3", calculator.priceText.text)
    }

    @Test
    fun `price follows the expression before it is evaluated`() = runTest {
        val calculator = createCalculator()
        assertEquals(0.0, calculator.price.value)

        calculator.input("1000")
        assertEquals(1000.0, calculator.price.value)
        calculator.input("+")
        assertEquals(1000.0, calculator.price.value)
        calculator.input("500×2")
        assertEquals(2000.0, calculator.price.value)
        assertEquals("1,000+500×2", calculator.priceText.text)

        calculator.onInput(CalculatorButton.Delete)
        assertEquals(1500.0, calculator.price.value)

        calculator.clearPrice()
        assertEquals(0.0, calculator.price.value)
    }

    @Test
    fun `price ignores the trailing dot`() = runTest {
        val calculator = createCalculator()
        calculator.input("1+2.")
        assertEquals(3.0, calculator.price.value)
    }

    @Test
    fun `price is null when the expression is invalid`() = runTest {
        val calculator = createCalculator()
        calculator.input("5÷0")
        assertNull(calculator.price.value)

        calculator.input(".5")
        assertEquals(10.0, calculator.price.value)
    }

    @Test
    fun `operator should be replaced correctly`() = runTest {
        val calculator = createCalculator()
        calculator.input("3+-1×+÷2")
        assertEquals("3-1÷2", calculator.priceText.text)
    }

    @Test
    fun `duplicated dot should be omitted`() = runTest {
        val calculator = createCalculator()
        calculator.input("1.5.4+2..1...2")
        assertEquals("1.54+2.12", calculator.priceText.text)
    }

    @Test
    fun `numbers are rendered with grouping separators while typing`() = runTest {
        val calculator = createCalculator()
        calculator.input("1000+2000")
        assertEquals("1,000+2,000", calculator.priceText.text)
    }

    @Test
    fun `grouping separators are applied to the integer part only`() = runTest {
        val calculator = createCalculator()
        calculator.input("1234567.89")
        assertEquals("1,234,567.89", calculator.priceText.text)
    }

    @Test
    fun `delete button should work correctly`() = runTest {
        val calculator = createCalculator()
        calculator.input("123")
        calculator.onInput(CalculatorButton.Delete)
        calculator.input("+321")
        calculator.onInput(CalculatorButton.Delete)
        calculator.evaluate()
        assertEquals("44", calculator.priceText.text)
    }

    @Test
    fun `ok sends the record event`() = runTest {
        val calculator = createCalculator()
        calculator.input("10")
        calculator.evaluate()
        assertTrue(calculator.recordFlow.value.consume() != null)
    }

    @Test
    fun `ok does not send the record event on a frozen book`() = runTest {
        val freezeBookVm = createFreezeBookVm(
            bookRepo = FakeBookRepo(book = Book(id = "frozen")),
            preference = FakePreference {
                set(stringPreferencesKey("activatedBookIdKey"), "activated")
            },
        )
        // The calculator UI keeps the frozen state subscribed while it's shown.
        freezeBookVm.isBookFrozen.launchIn(backgroundScope)
        runCurrent()

        val calculator = createCalculator(freezeBookVm)
        calculator.input("10")
        calculator.evaluate()
        assertNull(calculator.recordFlow.value.consume())
    }

    private fun TestScope.createCalculator(
        freezeBookVm: FreezeBookViewModel = createFreezeBookVm(),
    ) = CalculatorViewModel(
        vibrator = FakeVibratorManager(),
        calculatorSettings = CalculatorSettings(
            appScope = backgroundScope,
            preference = FakePreference(),
            tracker = FakeTracker(),
        ),
        snackbarSender = FakeSnackbarSender(),
        speakToRecordVm = fakeSpeakToRecordVm,
        freezeBookVm = freezeBookVm,
        expressionEvaluator = ExpressionEvaluator(),
        appScope = backgroundScope
    )
}

fun CalculatorViewModel.input(statement: String) {
    statement.toCharArray().forEach { char ->
        val btn = CalculatorButton.entries.first { it.text == char }
        onInput(btn)
    }
}

fun CalculatorViewModel.evaluate() {
    onCalculatorAction(CalculatorAction.Ok)
}
