package com.kevlina.budgetplus.core.data

import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.record_duplicated
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.parseToPrice
import com.kevlina.budgetplus.core.common.randomUUID
import com.kevlina.budgetplus.core.common.withCurrentTime
import com.kevlina.budgetplus.core.data.remote.Author
import com.kevlina.budgetplus.core.data.remote.Record
import com.kevlina.budgetplus.core.data.remote.createdOn
import com.kevlina.budgetplus.core.data.remote.isBatched
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class RecordRepoImpl(
    private val recordDbClient: RecordDbClient,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val authManager: AuthManager,
    private val currencyExchangeRepo: CurrencyExchangeRepo,
    private val tracker: Tracker,
    private val snackbarSender: SnackbarSender,
) : RecordRepo {

    override fun createRecord(record: Record) {
        appScope.launch {
            try {
                recordDbClient.add(record)
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
        tracker.logEvent("record_created")
    }

    override fun batchRecord(
        record: Record,
        startDate: LocalDate,
        frequency: BatchFrequency,
        times: Int,
    ): String {
        val batchId = randomUUID()
        var currentDate: LocalDate

        repeat(times) { index ->
            val multiplier = index * frequency.duration
            val unit = when (frequency.unit) {
                BatchUnit.Month -> DateTimeUnit.MONTH
                BatchUnit.Week -> DateTimeUnit.WEEK
                BatchUnit.Day -> DateTimeUnit.DAY
            }
            currentDate = startDate.plus(multiplier, unit)

            createRecord(record.copy(
                date = currentDate.toEpochDays(),
                timestamp = currentDate.withCurrentTime,
                batchId = batchId
            ))
        }
        tracker.logEvent("record_batched")
        return batchId
    }

    override suspend fun editRecord(
        oldRecord: Record,
        newDate: LocalDate,
        newCategory: String,
        newName: String,
        newPriceText: String,
        newAuthor: Author?,
    ) {
        // Keep the record's original time
        val originalTime = Instant.fromEpochSeconds(oldRecord.createdOn)
            .toLocalDateTime(TimeZone.UTC)
            .time

        // If the record was created in the preferred currency, the edited price text represents
        // the preferred price, so recalculate the book's price from the current exchange rate.
        val newPrice: Double
        val newPreferredPrice: Double?
        val preferredCurrencyCode = oldRecord.preferredCurrencyCode
        if (preferredCurrencyCode == null) {
            newPrice = newPriceText.parseToPrice()
            newPreferredPrice = null
        } else {
            val preferredPrice = newPriceText.parseToPrice()
            newPreferredPrice = preferredPrice
            newPrice = currencyExchangeRepo.convertToBookCurrency(
                price = preferredPrice,
                fromCurrencyCode = preferredCurrencyCode,
            ) ?: fallbackBookPrice(oldRecord, preferredPrice)
        }

        val newRecord = oldRecord.copy(
            date = newDate.toEpochDays(),
            timestamp = LocalDateTime(newDate, originalTime).toInstant(TimeZone.UTC).epochSeconds,
            category = newCategory,
            name = newName,
            price = newPrice,
            preferredPrice = newPreferredPrice,
            author = newAuthor,
            // Backfill it from the old author, so they can still edit the record after reassigning it.
            createdBy = oldRecord.createdBy ?: oldRecord.author?.id
        )
        recordDbClient.set(oldRecord.id, newRecord)
        tracker.logEvent("record_edited")
    }

    /**
     * When the live exchange rate can't be resolved, preserve the record's original conversion
     * ratio (book price / preferred price) so editing still yields a sensible book price.
     */
    private fun fallbackBookPrice(oldRecord: Record, newPreferredPrice: Double): Double {
        val oldPreferredPrice = oldRecord.preferredPrice
        return if (oldPreferredPrice != null && oldPreferredPrice != 0.0) {
            newPreferredPrice * (oldRecord.price / oldPreferredPrice)
        } else {
            oldRecord.price
        }
    }

    override suspend fun editBatch(
        oldRecord: Record,
        newDate: LocalDate,
        newCategory: String,
        newName: String,
        newPriceText: String,
        newAuthor: Author?,
    ): Int {
        // If record isn't batched for some reason, simply edit it.
        if (!oldRecord.isBatched) {
            editRecord(
                oldRecord = oldRecord,
                newDate = newDate,
                newCategory = newCategory,
                newName = newName,
                newPriceText = newPriceText,
                newAuthor = newAuthor
            )
            return 1
        }

        val oldDate = LocalDate.fromEpochDays(oldRecord.date)
        val daysDiff = newDate.minus(oldDate).days

        val records = recordDbClient.queryByBatchAndDate(oldRecord.batchId, oldRecord.date)
        records.forEach { (_, record) ->
            val date = LocalDate.fromEpochDays(record.date)
            editRecord(
                oldRecord = record,
                newDate = date.plus(daysDiff, DateTimeUnit.DAY),
                newCategory = newCategory,
                newName = newName,
                newPriceText = newPriceText,
                newAuthor = newAuthor
            )
        }

        tracker.logEvent("record_batch_edited")
        return records.size
    }

    override fun duplicateRecord(record: Record) {
        val duplicatedRecord = record.copy(
            id = "",
            // Keep the author, but the person who duplicates it is the one who created the new record
            createdBy = authManager.userState.value?.id,
            // Do not carry the batch info to duplicates
            batchId = null
        )
        appScope.launch {
            try {
                recordDbClient.add(duplicatedRecord)
                snackbarSender.send(Res.string.record_duplicated)
                tracker.logEvent("record_duplicated")
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    override suspend fun deleteRecord(recordId: String) {
        recordDbClient.delete(recordId)
        tracker.logEvent("record_deleted")
    }

    override suspend fun deleteRecords(recordIds: List<String>): Int {
        recordIds.forEach { id ->
            recordDbClient.delete(id)
        }
        tracker.logEvent("record_multi_deleted")
        return recordIds.size
    }

    override suspend fun deleteBatch(record: Record): Int {
        // If record isn't batched for some reason, simply delete it.
        if (!record.isBatched) {
            deleteRecord(record.id)
            return 1
        }

        val records = recordDbClient.queryByBatchAndDate(record.batchId, record.date)
        records.forEach { (id, _) ->
            deleteRecord(id)
        }

        tracker.logEvent("record_batch_deleted")
        return records.size
    }

    override fun renameCategories(
        events: List<CategoryRenameEvent>,
    ) {
        appScope.launch(Dispatchers.IO) {
            var dbUpdateCount = 0

            events.forEach { event ->
                try {
                    val records = recordDbClient.queryByCategory(event.from)

                    records.forEach { (docId, record) ->
                        val newRecord = record.copy(category = event.to)
                        recordDbClient.set(docId, newRecord)
                    }
                    dbUpdateCount += records.size
                } catch (e: Exception) {
                    Logger.e(e, "RecordRepo: renameCategories failed")
                }
            }

            if (dbUpdateCount > 0) {
                tracker.logEvent(
                    event = "categories_renamed",
                    params = mapOf("db_update_count" to dbUpdateCount)
                )
            }
        }
    }
}