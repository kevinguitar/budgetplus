package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.data.remote.Author
import com.kevlina.budgetplus.core.data.remote.Record
import kotlinx.datetime.LocalDate

interface RecordRepo {

    fun createRecord(record: Record)

    /**
     *  @return Batch id
     */
    fun batchRecord(
        record: Record,
        startDate: LocalDate,
        frequency: BatchFrequency,
        times: Int,
    ): String

    suspend fun editRecord(
        oldRecord: Record,
        newDate: LocalDate,
        newCategory: String,
        newName: String,
        newPriceText: String,
        newAuthor: Author?,
    )

    /**
     *  @return How many records were edited?
     */
    suspend fun editBatch(
        oldRecord: Record,
        newDate: LocalDate,
        newCategory: String,
        newName: String,
        newPriceText: String,
        newAuthor: Author?,
    ): Int

    fun duplicateRecord(record: Record)

    suspend fun deleteRecord(recordId: String)

    /**
     *  Deletes multiple records by their ids.
     *  @return How many records were deleted?
     */
    suspend fun deleteRecords(recordIds: List<String>): Int

    /**
     *  @return How many records were deleted?
     */
    suspend fun deleteBatch(record: Record): Int

    fun renameCategories(events: List<CategoryRenameEvent>)

}

data class CategoryRenameEvent(
    val from: String,
    val to: String,
)