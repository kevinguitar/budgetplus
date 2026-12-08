package com.kevlina.budgetplus.core.data.fixtures

import androidx.annotation.RestrictTo
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.data.LocalLlm
import com.kevlina.budgetplus.core.data.LocalLlmRecord

@RestrictTo(RestrictTo.Scope.TESTS)
class FakeLocalLlm(
    var isSupported: Boolean = false,
    var record: LocalLlmRecord? = null,
) : LocalLlm {

    var isSupportedCount = 0
        private set

    var prepareCount = 0
        private set

    var lastText: String? = null
        private set

    var lastType: RecordType? = null
        private set

    override suspend fun isSupported(): Boolean {
        isSupportedCount++
        return isSupported
    }

    override fun prepare() {
        prepareCount++
    }

    override suspend fun parseRecord(
        instructions: String,
        text: String,
        type: RecordType,
    ): LocalLlmRecord? {
        lastText = text
        lastType = type
        return record
    }
}
