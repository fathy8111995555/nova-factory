package com.nova.core

import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * One voice, exactly as the configuration file describes it.
 *
 * Nothing about a voice lives in code: its name, its speaker id inside the model, the asset it
 * reads, its size and its digest all come from one row. That is the whole reason this type exists -
 * adding a voice or taking one away is a line in a text file, not a release.
 */
data class VoiceEntry(
    /** Stable id, used for the saved choice. */
    val id: String,
    /** What the screen calls it, in the owner's language. */
    val label: String,
    /** Which speaker inside the model, for a model that carries more than one. */
    val speaker: String,
    /** The file name under the app's assets. */
    val asset: String,
    /** Size in bytes, straight from the row. The screen never says a size it was not given. */
    val bytes: Long,
    /** Lower-case hex digest of [asset], checked before the voice is used. */
    val sha256: String,
    /** Where the file came from, so the licence and the provenance travel with it. */
    val source: String
)

/**
 * Reads the voice list. The file is tab separated and starts with '#' comment lines.
 *
 * A broken row is never skipped quietly: a voice that vanishes from the picker without a word is
 * the same failure as a button that does nothing. [parse] stops at the first bad row and says which
 * line and why, so the caller can put that on the one status line.
 */
object VoiceCatalog {

    const val COLUMNS = 7

    private val HEX = Regex("^[0-9a-f]{64}$")

    fun parse(text: String): List<VoiceEntry> {
        val out = mutableListOf<VoiceEntry>()
        val seen = mutableSetOf<String>()
        text.split("\n").forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val cells = line.split("\t").map { it.trim() }
            val at = "سطر ${index + 1}"
            if (cells.size != COLUMNS) {
                throw IllegalArgumentException("$at: لازم $COLUMNS أعمدة، لقيت ${cells.size}")
            }
            val id = cells[0]
            val label = cells[1]
            val speaker = cells[2]
            val asset = cells[3]
            val bytesText = cells[4]
            val digest = cells[5]
            val source = cells[6]
            if (id.isEmpty()) throw IllegalArgumentException("$at: مفيش معرّف")
            if (label.isEmpty()) throw IllegalArgumentException("$at: مفيش اسم")
            if (!seen.add(id)) throw IllegalArgumentException("$at: المعرّف $id مكرر")
            val bytes = bytesText.toLongOrNull()
                ?: throw IllegalArgumentException("$at: الحجم مش رقم: $bytesText")
            if (bytes <= 0) throw IllegalArgumentException("$at: الحجم لازم يبقى أكبر من صفر")
            if (!HEX.matches(digest)) {
                throw IllegalArgumentException("$at: sha256 لازم 64 حرف hex صغير")
            }
            out += VoiceEntry(id, label, speaker, asset, bytes, digest, source)
        }
        return out
    }

    /** The size as the screen says it: one decimal in megabytes, and no invented number. */
    fun sizeLabel(bytes: Long): String = when {
        bytes >= 1_000_000 -> String.format(Locale.ROOT, "%.1f ميجا", bytes / 1_000_000.0)
        bytes >= 1_000 -> "${bytes / 1_000} كيلو"
        else -> "$bytes بايت"
    }

    /** Lower-case hex sha256 of a file, the same form the rows carry. */
    fun sha256(file: File): String = file.inputStream().use { sha256(it.readBytes()) }

    /**
     * The same digest over bytes already in memory. The voice model is read out of the APK as bytes
     * and never written to disk, so the check has to work without a file.
     */
    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(64)
        for (b in digest) sb.append(String.format(Locale.ROOT, "%02x", b))
        return sb.toString()
    }
}
