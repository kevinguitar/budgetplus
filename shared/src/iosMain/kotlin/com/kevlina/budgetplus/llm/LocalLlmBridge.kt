package com.kevlina.budgetplus.llm

import com.kevlina.budgetplus.book.BudgetPlusIosAppGraphHolder
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.data.remote.categoriesOf

/**
 * Bridge to Apple Foundation Models, which is Swift only. The Swift layer registers its
 * [LocalLlmDelegate] in iOSApp.swift at app launch.
 */
@Suppress("unused") // Called from iOSApp.swift
object LocalLlmBridge {

    internal var delegate: LocalLlmDelegate? = null
        private set

    fun setDelegate(delegate: LocalLlmDelegate) {
        this.delegate = delegate
    }

    /**
     * The current book's categories of the [type], which the model picks from.
     */
    fun categories(type: RecordType): List<String> {
        return BudgetPlusIosAppGraphHolder.graph.bookRepo.bookState.value
            ?.categoriesOf(type)
            .orEmpty()
            .toList()
    }
}

/**
 * Implemented in Swift with Foundation Models.
 */
interface LocalLlmDelegate {

    /**
     * Whether the device is eligible for Apple Intelligence and the user turned it on. The model
     * may still be downloading.
     */
    fun isSupported(): Boolean

    /**
     * Asks the model to extract a record from the [text]. Exactly one of the callbacks is called,
     * on any thread.
     *
     * @param type the category in the result must be one of [LocalLlmBridge.categories] of it.
     * @param onResult receives the name, the price and the category, each of them can be null.
     */
    fun parseRecord(
        instructions: String,
        text: String,
        type: RecordType,
        onResult: (name: String?, price: Double?, category: String?) -> Unit,
        onError: (message: String) -> Unit,
    )
}
