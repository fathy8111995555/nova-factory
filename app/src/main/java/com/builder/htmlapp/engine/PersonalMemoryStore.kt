package com.builder.htmlapp.engine

import java.io.File

/**
 * Keeps [PersonalMemory] on disk so it survives restarts and app updates. On the phone, point it at a
 * file in the app's private files dir (kept across upgrades; Android removes it only on uninstall or
 * when the owner clears app data). The file is always encrypted (AES-256-GCM via [MemoryCrypto]).
 * The key comes from the caller (Android Keystore wiring is a separate step).
 * Writes go to a temp file and are renamed, so a crash never leaves a half-written memory.
 */
object PersonalMemoryStore {
    /** Returns false when the key is wrong, the file is damaged, or writing failed. Never throws. */
    fun save(mem: PersonalMemory, file: File, key: ByteArray): Boolean = try {
        val enc = MemoryCrypto.encrypt(key, mem.serialize().toByteArray(Charsets.UTF_8))
        file.absoluteFile.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeBytes(enc)
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    } catch (e: Exception) { false }

    /** Loads into [mem]. A missing file is an empty memory (true). A wrong key or damaged file returns false and leaves [mem] unchanged. */
    fun load(mem: PersonalMemory, file: File, key: ByteArray): Boolean {
        if (!file.exists()) return true
        val plain = try { MemoryCrypto.decrypt(key, file.readBytes()) } catch (e: Exception) { null } ?: return false
        mem.load(String(plain, Charsets.UTF_8))
        return true
    }

    /** Backup copy the owner controls: same encrypted format, written to the chosen private file. */
    fun exportTo(mem: PersonalMemory, target: File, key: ByteArray): Boolean = save(mem, target, key)

    /** Restores from a backup file. Entries are re-validated, so a tampered backup cannot add secrets. */
    fun importFrom(mem: PersonalMemory, source: File, key: ByteArray): Boolean {
        if (!source.exists()) return false
        return load(mem, source, key)
    }
}
