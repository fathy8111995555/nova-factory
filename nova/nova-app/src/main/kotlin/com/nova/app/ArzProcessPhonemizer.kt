package com.nova.app

import android.content.Context
import com.nova.ui.PhonemizeFailed
import com.nova.ui.Phonemizer
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/** Runs a separate, bundled CLI. The app never loads the eSpeak executable as a library. */
internal class ArzProcessPhonemizer(context: Context) : Phonemizer {
    private val app = context.applicationContext
    private val executable = File(app.applicationInfo.nativeLibraryDir, "libnova_arz.so")
    private val dataRoot by lazy { installData() }

    override fun phonemes(text: String): String {
        if (text.length > 1200) throw PhonemizeFailed("النص طويل. جرّب جزء أقصر.")
        if (!executable.canExecute()) throw PhonemizeFailed("أداة النطق مش موجودة أو مش قابلة للتشغيل.")
        val parts = mutableListOf<String>()
        val run = StringBuilder()
        var language: String? = null
        fun flush() {
            if (run.isNotBlank()) parts += phonemesForRun(run.toString(), checkNotNull(language))
            run.clear()
            language = null
        }
        for (m in segments.findAll(Normalizer.normalize(text, Normalizer.Form.NFC))) {
            val word = m.value
            val pause = punctuation[word]
            if (pause != null) {
                flush()
                parts += pause
            } else {
                val latin = word.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
                val target = if (latin) "en-us" else "arz"
                if (language != null && language != target) flush()
                language = target
                if (run.isNotEmpty()) run.append(' ')
                run.append(word)
            }
        }
        flush()
        if (parts.isEmpty()) throw PhonemizeFailed("مفيش كلام أقدر أنطقه في النص ده.")
        return parts.joinToString(" ")
    }

    private fun phonemesForRun(text: String, language: String): String {
        val output = File.createTempFile("nova-ipa", ".txt", app.cacheDir)
        val diagnostics = File.createTempFile("nova-ipa-diag", ".txt", app.cacheDir)
        var process: Process? = null
        try {
            val child = ProcessBuilder(
                executable.absolutePath, "--path=${dataRoot.absolutePath}", "-q", "--ipa", "--sep=|", "-v", language, "--stdin"
            ).redirectOutput(output).redirectError(diagnostics).start()
            process = child
            child.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(text); it.newLine() }
            if (!child.waitFor(8, TimeUnit.SECONDS)) throw PhonemizeFailed("أداة النطق أخدت وقت طويل.")
            if (child.exitValue() != 0 || diagnostics.length() != 0L || output.length() !in 1L..32768L) {
                throw PhonemizeFailed("أداة النطق مقدرتش تقرا الجزء ده.")
            }
            return output.readText().trim().also {
                if (it.isEmpty()) throw PhonemizeFailed("أداة النطق مقدرتش تقرا الجزء ده.")
            }
        } catch (e: PhonemizeFailed) {
            throw e
        } catch (e: Exception) {
            throw PhonemizeFailed("مش قادر أشغّل أداة النطق.", e)
        } finally {
            if (process?.isAlive == true) process.destroyForcibly()
            output.delete()
            diagnostics.delete()
        }
    }

    private fun installData(): File = synchronized(installLock) {
        val revision = app.assets.open("$asset/revision").bufferedReader().use { it.readText().trim() }
        require(revision.matches(Regex("[0-9a-f]{40}")))
        val parent = File(app.noBackupFilesDir, "arz-$revision")
        val destination = File(parent, "espeak-ng-data")
        val staging = File(parent, "staging")
        if (files.all { File(destination, it).length() > 0 }) return@synchronized parent
        staging.deleteRecursively()
        try {
            for (name in files) {
                val target = File(staging, name)
                target.parentFile?.mkdirs()
                app.assets.open("$asset/$name").use { stream -> target.outputStream().use { stream.copyTo(it) } }
                check(target.length() > 0)
            }
            if (destination.exists()) destination.deleteRecursively()
            check(staging.renameTo(destination))
        } finally {
            staging.deleteRecursively()
        }
        parent
    }

    private companion object {
        val installLock = Any()
        const val asset = "arz-data"
        val files = listOf("arz_dict", "en_dict", "phondata", "phonindex", "phontab", "intonations", "lang/sem/arz", "lang/gmw/en", "lang/gmw/en-US")
        val segments = Regex("[\\p{L}\\p{M}\\p{N}']+|[،,.؟?!:;؛…]")
        val punctuation = mapOf("،" to ",", "," to ",", "." to ".", "؟" to "?", "?" to "?", "!" to "!", ":" to ":", ";" to ";", "؛" to ";", "…" to "…")
    }
}
