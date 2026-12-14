package com.builder.htmlapp.engine

import java.io.File

/** Checks the model file and says in plain Arabic what to do when it is not usable. Null means ready. */
object LlamaModelCheck {
    fun problem(file: File, size: Long = LlamaModel.SIZE_BYTES, sha256: String = LlamaModel.SHA256): String? {
        if (!file.isFile) return "الموديل المحلي مش منزّل لسه. اكتب /model download عشان تنزّله."
        if (file.length() != size) return "ملف الموديل ناقص أو غلط. اكتب /model download عشان تنزّله تاني."
        if (!LlamaModel.verify(file, size, sha256)) return "ملف الموديل تالف (sha256 مش مطابق). اكتب /model download عشان تنزّله تاني."
        return null
    }
}

/**
 * Wraps the native engine. When the model file is missing or bad, [isAvailable] is false and
 * [generate] throws a clear message, so the native code never opens a bad file. The full hash is
 * checked once per file version (size + modified time), not on every call.
 */
class GuardedLlamaEngine(
    private val inner: LlamaEngine,
    private val file: File,
    private val size: Long = LlamaModel.SIZE_BYTES,
    private val sha256: String = LlamaModel.SHA256,
) : LlamaEngine {
    private var okKey: String? = null

    /** Plain-Arabic reason the model cannot run, or null when it is ready. */
    fun problemText(): String? = problem()

    private fun problem(): String? {
        val key = file.length().toString() + ":" + file.lastModified()
        if (file.isFile && key == okKey) return null
        val p = LlamaModelCheck.problem(file, size, sha256)
        okKey = if (p == null) key else null
        return p
    }

    override fun isAvailable(): Boolean = problem() == null && inner.isAvailable()

    override fun generate(prompt: String, maxTokens: Int): String {
        val p = problem()
        if (p != null) throw IllegalStateException(p)
        return inner.generate(prompt, maxTokens)
    }
}
