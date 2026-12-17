package com.nova.agent

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Running the check and handing the failure back to the model.
 *
 * This is the difference between a model that says it changed something and one that changed it: the
 * check is run by the code, its error is read by the model as a message, and the model gets one more
 * try. Two tries, then it stops and says so - a loop with no ceiling is a loop that never ends.
 */
class Verify(
    private val root: File,
    private val maxAttempts: Int = 2,
    private val timeoutSeconds: Long = 120,
) {
    data class Outcome(val ok: Boolean, val output: String, val attempts: Int)

    /** Run one command inside the workspace and return what it said, trimmed to something readable. */
    fun run(command: List<String>): Outcome {
        var attempts = 0
        var output = ""
        while (attempts < maxAttempts) {
            attempts++
            val result = runCatching {
                val process = ProcessBuilder(command)
                    .directory(root)
                    .redirectErrorStream(true)
                    .start()
                val text = process.inputStream.bufferedReader().use { it.readText() }
                process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                val code = if (process.isAlive) { process.destroyForcibly(); -1 } else process.exitValue()
                code to text
            }.getOrElse { -2 to ("مش قادر أشغّل الفحص: ${it.message}") }
            val (code, text) = result
            output = text.trim().takeLast(4_000)
            if (code == 0) return Outcome(true, output, attempts)
        }
        return Outcome(false, output.ifEmpty { "الفحص فشل من غير رسالة." }, attempts)
    }

    /** The message the model reads after a failed check: the file, the line, and what the check said. */
    fun reflection(outcome: Outcome): String = buildString {
        appendLine("الفحص فشل بعد ${outcome.attempts} محاولة. دي رسالته:")
        appendLine(outcome.output)
        append("صلّح السبب. لو مش قادر، قول إنك مش قادر بالسبب.")
    }
}
