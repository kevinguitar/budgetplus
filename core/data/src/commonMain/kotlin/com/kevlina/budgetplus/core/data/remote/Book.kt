package com.kevlina.budgetplus.core.data.remote

import com.kevlina.budgetplus.core.common.RecordType
import kotlinx.serialization.Serializable
import kotlin.time.Clock

@Serializable
data class Book(
    val id: String = "",
    val name: String = "",
    val ownerId: String = "",
    val authors: List<String> = emptyList(),
    val createdOn: Long = Clock.System.now().toEpochMilliseconds(),
    val expenseCategories: Set<String> = emptySet(),
    val incomeCategories: Set<String> = emptySet(),
    val currencyCode: String? = null,
    val archived: Boolean = false,
    val archivedOn: Long? = null,
    val allowMembersEdit: Boolean? = null,
)

fun Book.categoriesOf(type: RecordType): Set<String> = when (type) {
    RecordType.Expense -> expenseCategories
    RecordType.Income -> incomeCategories
}
