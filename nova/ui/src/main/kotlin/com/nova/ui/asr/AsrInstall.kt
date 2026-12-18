package com.nova.ui.asr

import com.nova.agent.asr.AsrFile
import com.nova.agent.asr.AsrFiles
import com.nova.agent.asr.HashCheck
import java.io.File

/**
 * What a speech-model install is missing, and how many bytes that is.
 *
 * The files are the ones [AsrFiles] pins, so "missing" is decided by the pin and not by a file
 * existing: a half-written or wrong file is missing, and the install replaces it.
 */
data class AsrInstallPlan(val missing: List<AsrFile>) {
    val ready: Boolean get() = missing.isEmpty()
    val bytes: Long get() = missing.sumOf { it.bytes }

    /** Arabic for the screen: the size before a single byte is fetched. */
    fun sizeLine(): String = "موديل التفريغ محتاج ${AsrInstall.human(bytes)} تنزيل."
}

/**
 * The install itself, with the network kept outside.
 *
 * [AsrFetcher] is the only part that talks to the world, so the rules here - what counts as
 * missing, what happens to a file whose digest is wrong, what cancel does to the files already
 * written - are all testable on the JVM. Nothing is renamed into place until its digest matches,
 * and a refused file is deleted rather than left looking installed.
 */
object AsrInstall {

    /** Where one pinned file comes from. Returns an error to show, or null when the bytes are on disk. */
    fun interface AsrFetcher {
        fun fetch(pin: AsrFile, target: File, onProgress: (Long, Long) -> Unit): String?
    }

    fun plan(dir: File, pins: List<AsrFile> = AsrFiles.files): AsrInstallPlan {
        val missing = pins.filterNot { pin ->
            val f = File(dir, pin.name)
            f.isFile && HashCheck.matches(f, pin)
        }
        return AsrInstallPlan(missing)
    }

    /**
     * Fetches what the plan lists. Returns null when every file is in place and verified, or the
     * first error. [cancelled] is asked between files and between progress reports: a cancel keeps
     * the files already finished and drops the one in flight, so the next install resumes.
     */
    fun install(
        plan: AsrInstallPlan,
        dir: File,
        fetcher: AsrFetcher,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
        cancelled: () -> Boolean = { false },
    ): String? {
        if (plan.ready) return null
        dir.mkdirs()
        var done = 0L
        val total = plan.bytes
        for (pin in plan.missing) {
            if (cancelled()) return CANCELLED
            val target = File(dir, pin.name)
            val part = File(dir, pin.name + ".part")
            if (part.exists()) part.delete()
            var lastReported = 0L
            val error = fetcher.fetch(pin, part) { soFar, _ ->
                /* One report per megabyte: a 61 MB file must not send 61,000 callbacks to a screen. */
                if (soFar - lastReported >= 1L shl 20) {
                    lastReported = soFar
                    onProgress(done + soFar, total)
                }
            }
            if (error != null) {
                part.delete()
                return error
            }
            if (!HashCheck.matches(part, pin)) {
                part.delete()
                return "الملف ${pin.name} نزل مش مطابق للبصمة."
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                return "مش قادر أحفظ ${pin.name}."
            }
            done += pin.bytes
            onProgress(done, total)
        }
        return if (cancelled()) CANCELLED else null
    }

    const val CANCELLED = "اتلغى."

    /** Bytes in the form a person reads: 71.8 MB, not 75,293,000. */
    fun human(bytes: Long): String {
        if (bytes <= 0) return "٠ ميجا"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f ميجا", mb)
    }
}
