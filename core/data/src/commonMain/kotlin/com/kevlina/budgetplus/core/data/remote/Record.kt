package com.kevlina.budgetplus.core.data.remote

import androidx.compose.runtime.Immutable
import com.kevlina.budgetplus.core.common.RecordType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.Serializable

/**
 * Represents a financial record, which can be either an expense or income.
 *
 * @param preferredPrice presented only when the record was created in the preferred currency.
 * @param preferredCurrencyCode presented only when [preferredPrice] is not null.
 * @param author the person who spent or earned it, not necessarily the one who recorded it.
 * @param createdBy id of the user who recorded it. It's null for the records created before members
 *  could record for each other, the [author] is the one who recorded it in that case.
 */
@Immutable
@Serializable
data class Record(
    val id: String = "",
    val type: RecordType = RecordType.Expense,
    val category: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val preferredPrice: Double? = null,
    val preferredCurrencyCode: String? = null,
    val author: Author? = null,
    val createdBy: String? = null,
    val date: Long = 0,
    val timestamp: Long? = null,
    val batchId: String? = null,
)

val Record.createdOn: Long
    get() = timestamp ?: LocalDate.fromEpochDays(date.toInt())
        .atStartOfDayIn(TimeZone.UTC)
        .epochSeconds

/**
 * Whether the record belongs to the user, or was recorded by the user for another member.
 */
fun Record.isOwnedBy(userId: String?): Boolean =
    author?.id == userId || (createdBy != null && createdBy == userId)

val Record.isBatched: Boolean
    get() = batchId != null
