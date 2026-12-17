package com.nova.app

import android.content.Context
import com.nova.memory.MemoryFile
import com.nova.memory.NovaMemoryStore
import java.io.File

/**
 * Where the memory lives on the phone: one encrypted file under the app's own storage, sealed with
 * the Keystore key. Nothing is written in the clear, and a phone with no key writes nothing at all.
 *
 * The presence is deliberately not here: presence is a state, not a fact about the person, so it
 * never goes into the fact store and never reaches the prompt as something remembered.
 */
object MemoryOnDevice {

    fun file(context: Context): File = File(context.filesDir, "memory.bin")

    fun store(context: Context): NovaMemoryStore =
        NovaMemoryStore(KeystoreSealer(), MemoryFile(file(context)))
}
