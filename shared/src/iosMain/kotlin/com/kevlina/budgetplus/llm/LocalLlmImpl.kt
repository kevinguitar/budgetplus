package com.kevlina.budgetplus.llm

import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.data.LocalLlm
import com.kevlina.budgetplus.core.data.LocalLlmRecord
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Apple Foundation Models, on the Apple Intelligence devices running iOS 26 or later. The system
 * owns the model, so it adds nothing to the app size.
 */
@ContributesBinding(AppScope::class)
internal class LocalLlmImpl : LocalLlm {

    private val delegate: LocalLlmDelegate?
        get() = LocalLlmBridge.delegate.also {
            if (it == null) Logger.w("LocalLlm: LocalLlmDelegate isn't registered")
        }

    override suspend fun isSupported(): Boolean = delegate?.isSupported() == true

    // The system downloads the model with Apple Intelligence, there's nothing to trigger.
    override fun prepare() = Unit

    override suspend fun parseRecord(
        instructions: String,
        text: String,
        type: RecordType,
    ): LocalLlmRecord? {
        val delegate = delegate ?: return null
        // A resume after the cancellation, e.g. the parser's timeout, is ignored.
        return suspendCancellableCoroutine { continuation ->
            delegate.parseRecord(
                instructions = instructions,
                text = text,
                type = type,
                onResult = { name, price, category ->
                    continuation.resume(LocalLlmRecord(name = name, price = price, category = category))
                },
                onError = { message ->
                    Logger.w("LocalLlm: Foundation Models failed, $message")
                    continuation.resume(null)
                }
            )
        }
    }
}
