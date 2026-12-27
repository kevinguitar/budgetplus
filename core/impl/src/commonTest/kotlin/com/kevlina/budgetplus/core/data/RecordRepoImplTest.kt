package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.common.now
import com.kevlina.budgetplus.core.common.withCurrentTime
import com.kevlina.budgetplus.core.data.fixtures.FakeAuthManager
import com.kevlina.budgetplus.core.data.fixtures.FakeCurrencyExchangeRepo
import com.kevlina.budgetplus.core.data.fixtures.FakeRecordDbClient
import com.kevlina.budgetplus.core.data.remote.Author
import com.kevlina.budgetplus.core.data.remote.Record
import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.unit.test.BaseTest
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

class RecordRepoImplTest : BaseTest(useUnconfinedDispatcher = true) {

    @Test
    fun `createRecord should store the record in DB`() = runTest(testDispatcher) {
        createRepo().createRecord(testRecord)
        runCurrent()

        assertEquals(listOf(testRecord), recordDbClient.addedRecords)
        assertEquals("record_created", tracker.lastEventName)
    }

    @Test
    fun `batchRecord should record correct amount of records`() = runTest(testDispatcher) {
        val nTimes = 5
        val startDate = LocalDate.now()

        val batchId = createRepo().batchRecord(
            record = testRecord,
            startDate = startDate,
            frequency = BatchFrequency(duration = 3, unit = BatchUnit.Week),
            times = nTimes
        )
        runCurrent()

        assertEquals(nTimes, recordDbClient.addedRecords.size)
        repeat(nTimes) { index ->
            val multiplier = 3 * index.toLong()
            val batchDate = startDate.plus(multiplier, DateTimeUnit.WEEK)
            val addedRecord = recordDbClient.addedRecords[index]
            assertEquals(batchDate.toEpochDays(), addedRecord.date)
            assertEquals(batchId, addedRecord.batchId)
            assertEquals(testRecord.type, addedRecord.type)
            assertEquals(testRecord.category, addedRecord.category)
            assertEquals(testRecord.name, addedRecord.name)
            assertEquals(testRecord.price, addedRecord.price)
            assertEquals(testRecord.author, addedRecord.author)
        }
        assertEquals("record_batched", tracker.lastEventName)
    }

    @Test
    fun `editRecord should keep the record's original time`() = runTest {
        val localDateTime = (Clock.System.now() - 1.hours).toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        val timestamp = localDateTime.toInstant(TimeZone.UTC).epochSeconds
        val oldRecord = testRecord.copy(
            id = "old_record_id",
            timestamp = timestamp
        )
        val newDate = LocalDate.now().plus(1, DateTimeUnit.YEAR)

        createRepo().editRecord(
            oldRecord = oldRecord,
            newDate = newDate,
            newCategory = "New category",
            newName = "New name",
            newPriceText = "12345.6",
            newAuthor = oldRecord.author
        )

        assertEquals(1, recordDbClient.setRecords.size)
        val [id, record] = recordDbClient.setRecords.first()
        assertEquals("old_record_id", id)
        assertEquals(newDate.toEpochDays(), record.date)
        assertEquals(LocalDateTime(newDate, localDateTime.time).toInstant(TimeZone.UTC).epochSeconds, record.timestamp)
        assertEquals("New category", record.category)
        assertEquals("New name", record.name)
        assertEquals(12345.6, record.price)
        assertEquals("record_edited", tracker.lastEventName)
    }

    @Test
    fun `editRecord should remember who created an old record when its author changes`() = runTest {
        editAuthor(testRecord.copy(author = Author(id = "kevin"), createdBy = null))

        val [_, record] = recordDbClient.setRecords.first()
        assertEquals(Author(id = "alina"), record.author)
        assertEquals("kevin", record.createdBy)
    }

    @Test
    fun `editRecord should never overwrite who created the record`() = runTest {
        editAuthor(testRecord.copy(author = Author(id = "kevin"), createdBy = "creator"))

        val [_, record] = recordDbClient.setRecords.first()
        assertEquals("creator", record.createdBy)
    }

    private suspend fun TestScope.editAuthor(record: Record) = createRepo().editRecord(
        oldRecord = record,
        newDate = LocalDate.fromEpochDays(record.date),
        newCategory = record.category,
        newName = record.name,
        newPriceText = "10",
        newAuthor = Author(id = "alina")
    )

    @Test
    fun `duplicateRecord should keep the author and do not carry batch info`() =
        runTest(testDispatcher) {
            createRepo().duplicateRecord(testRecord.copy(createdBy = "someone", batchId = "batch"))
            runCurrent()

            assertEquals(1, recordDbClient.addedRecords.size)
            val addedRecord = recordDbClient.addedRecords.first()
            assertEquals(testRecord.author, addedRecord.author)
            assertEquals("me", addedRecord.createdBy)
            assertNull(addedRecord.batchId)
            assertEquals("record_duplicated", tracker.lastEventName)
        }

    @Test
    fun `deleteRecord should delete the record`() = runTest {
        createRepo().deleteRecord("old_record_id")

        assertEquals(listOf("old_record_id"), recordDbClient.deletedRecordIds)
        assertEquals("record_deleted", tracker.lastEventName)
    }


    private val testRecord = Record(
        type = RecordType.Expense,
        category = "Test category",
        name = "Dinner",
        price = 124.56,
        author = Author(name = "Test user"),
        date = LocalDate.now().toEpochDays(),
        timestamp = LocalDate.now().withCurrentTime,
    )

    private val recordDbClient = FakeRecordDbClient()
    private val authManager = FakeAuthManager(user = User(id = "me", name = "My user"))
    private val tracker = FakeTracker()

    private fun TestScope.createRepo() = RecordRepoImpl(
        recordDbClient = recordDbClient,
        appScope = backgroundScope,
        authManager = authManager,
        currencyExchangeRepo = FakeCurrencyExchangeRepo(),
        tracker = tracker,
        snackbarSender = FakeSnackbarSender()
    )
}