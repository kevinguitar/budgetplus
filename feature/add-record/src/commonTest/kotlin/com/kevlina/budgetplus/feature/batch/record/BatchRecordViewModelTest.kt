package com.kevlina.budgetplus.feature.batch.record

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.viewModelScope
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.nav.BookDest
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.core.data.BatchFrequency
import com.kevlina.budgetplus.core.data.BatchUnit
import com.kevlina.budgetplus.core.data.RecordRepo
import com.kevlina.budgetplus.core.data.fixtures.FakeAuthManager
import com.kevlina.budgetplus.core.data.fixtures.FakeBookRepo
import com.kevlina.budgetplus.core.data.fixtures.FakeRecordRepo
import com.kevlina.budgetplus.core.data.fixtures.FakeUserRepo
import com.kevlina.budgetplus.core.data.remote.Record
import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.data.remote.toAuthor
import com.kevlina.budgetplus.feature.add.record.RecordAuthorViewModel
import com.kevlina.budgetplus.feature.category.pills.CategoriesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class BatchRecordViewModelTest {

    @Test
    fun `type is initially Expense`() {
        val model = createModel()
        assertEquals(RecordType.Expense, model.type.value)
    }

    @Test
    fun `setType updates type`() {
        val model = createModel()
        model.setType(RecordType.Income)
        assertEquals(RecordType.Income, model.type.value)
    }

    @Test
    fun `frequency is initially 1 Month`() {
        val model = createModel()
        assertEquals(BatchFrequency(duration = 1, unit = BatchUnit.Month), model.frequency.value)
    }

    @Test
    fun `setDuration updates frequency duration`() {
        val model = createModel()
        model.setDuration(3)
        assertEquals(3, model.frequency.value.duration)
        assertEquals(BatchUnit.Month, model.frequency.value.unit)
    }

    @Test
    fun `setUnit updates frequency unit`() {
        val model = createModel()
        model.setUnit(BatchUnit.Week)
        assertEquals(BatchUnit.Week, model.frequency.value.unit)
        assertEquals(1, model.frequency.value.duration)
    }

    @Test
    fun `times is initially the minimum batch times`() {
        val model = createModel()
        assertEquals(2, model.times.value)
    }

    @Test
    fun `setTimes updates times`() {
        val model = createModel()
        model.setTimes(10)
        assertEquals(10, model.times.value)
    }

    @Test
    fun `batchTimes range is 2 to 30`() {
        val model = createModel()
        assertEquals(2, model.batchTimes.first())
        assertEquals(30, model.batchTimes.last())
    }

    @Test
    fun `isBatchButtonEnabled is false when category is null`() {
        val model = createModel()
        // Category is null by default
        assertFalse(model.isBatchButtonEnabled.value)
    }

    @Test
    fun `batchRecord uses the picked member and then resets to me`() {
        Dispatchers.setMain(StandardTestDispatcher())
        val model = createModel()
        model.categoriesVm.setCategory("Rent")
        model.priceText.setTextAndPlaceCursorAtEnd("100")
        model.authorVm.setAuthor(alina)

        model.batchRecord()
        // Drop the queued success message, string resources can't be loaded in the unit tests.
        model.viewModelScope.cancel()

        assertEquals(alina.toAuthor(), recordRepo.lastBatchedRecord?.author)
        assertEquals("me", recordRepo.lastBatchedRecord?.createdBy)
        assertEquals(me, model.authorVm.author)
    }

    private val me = User(id = "me", name = "Kevin")
    private val alina = User(id = "alina", name = "Alina")
    private val recordRepo = BatchRecordRepo()

    private fun createModel(): BatchRecordViewModel {
        val bookRepo = FakeBookRepo()
        val authManager = FakeAuthManager(user = me)
        return BatchRecordViewModel(
            categoriesVm = CategoriesViewModel(bookRepo = bookRepo),
            authorVm = RecordAuthorViewModel(
                userRepo = FakeUserRepo(mapOf("me" to me, "alina" to alina)),
                authManager = authManager,
            ),
            bookRepo = bookRepo,
            navController = NavController(startRoot = BookDest.Record),
            recordRepo = recordRepo,
            authManager = authManager,
            snackbarSender = FakeSnackbarSender(),
        )
    }

    private class BatchRecordRepo : RecordRepo by FakeRecordRepo {

        var lastBatchedRecord: Record? = null

        override fun batchRecord(
            record: Record,
            startDate: LocalDate,
            frequency: BatchFrequency,
            times: Int,
        ): String {
            lastBatchedRecord = record
            return "batch"
        }
    }
}
