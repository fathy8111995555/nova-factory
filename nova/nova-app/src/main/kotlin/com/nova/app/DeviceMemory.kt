package com.nova.app

import android.content.Context
import com.nova.ui.MemoryPort
import nova.memory.Kind
import nova.memory.Source

/**
 * The encrypted store, seen through the port the reply path knows.
 *
 * One file under the app's own storage, sealed with the Keystore key: the store writes nothing in the
 * clear, and a phone where the key cannot be had writes nothing at all. The write happens on the ask's
 * own thread and is small (at most 200 facts, 300 characters each), so it does not get a thread of its
 * own; the diagnostic line in the reply path shows the block it produced.
 */
class DeviceMemory(context: Context) : MemoryPort {

    private val store = MemoryOnDevice.store(context.applicationContext)

    /** A fact the person said. USER is what makes it confirmed; nothing the agent says is. */
    override fun rememberFact(text: String) {
        runCatching { store.remember(text, Kind.PREFERENCE, Source.USER) }
    }

    override fun promptBlock(maxChars: Int): String =
        runCatching { store.promptBlock(maxChars) }.getOrDefault("")

    override fun count(): Int = runCatching { store.all().size }.getOrDefault(0)
}
