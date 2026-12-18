package com.nova.app

import android.content.Context
import com.nova.ui.MemoryPort
import com.nova.ui.MemoryRules
import nova.memory.Kind
import nova.memory.Source

/**
 * The encrypted store, seen through the port the reply path knows.
 *
 * One file under the app's own storage, sealed with the Keystore key: nothing is written in the clear,
 * and a phone where the key cannot be had writes nothing at all.
 *
 * Two rules live here as well as in the reply path, on purpose. A secret is refused at the door even if
 * something upstream thought it was a fact, and a correction removes the fact it corrects instead of
 * sitting beside it - two versions of one belief is a wrong answer waiting for a question.
 */
class DeviceMemory(context: Context) : MemoryPort {

    private val store = MemoryOnDevice.store(context.applicationContext)

    override fun rememberFact(text: String, correction: Boolean) {
        if (MemoryRules.hasSecret(text)) return
        runCatching {
            if (correction) {
                store.all()
                    .filter { MemoryRules.replaces(it.text, text) }
                    .forEach { store.forget(it.text) }
            }
            store.remember(text, Kind.PREFERENCE, Source.USER)
        }
    }

    override fun promptBlock(maxChars: Int): String =
        runCatching { store.promptBlock(maxChars) }.getOrDefault("")

    override fun count(): Int = runCatching { store.all().size }.getOrDefault(0)
}
