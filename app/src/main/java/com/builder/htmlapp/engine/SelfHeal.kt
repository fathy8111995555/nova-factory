package com.builder.htmlapp.engine

/**
 * Self-repair for Nova: when a step fails (exception, empty or blank answer), retry it a bounded number of
 * times, then fall back to the next option (another engine, model or tool), and say what happened.
 *
 * Hard limits, by design:
 *  - It only decides WHICH of the already-allowed attempts to run next. It never creates a new attempt,
 *    never edits code or settings, and holds no reference to RiskGate, ApprovalGate, AppPolicy or
 *    ProductionActionGate. Every attempt still goes through the same gates as the first one, because
 *    the caller builds each attempt from gated parts.
 *  - Retries and fallbacks are bounded (maxRetries per attempt, one pass over the list). No loops.
 *  - A refusal is not a failure. An attempt that returns a Refused outcome stops everything at once:
 *    money and ask-first refusals are never retried or routed around.
 *  - The report is plain text, so the owner always sees what was retried and why.
 */
object SelfHeal {
    /** An attempt returns Ok(value), Failed(reason) or Refused(reason). Exceptions count as Failed. */
    sealed class Outcome<out T> {
        data class Ok<T>(val value: T) : Outcome<T>()
        data class Failed(val reason: String) : Outcome<Nothing>()
        data class Refused(val reason: String) : Outcome<Nothing>()
    }

    class Attempt<T>(val name: String, val run: () -> Outcome<T>)

    data class Result<T>(val value: T?, val refused: Boolean, val events: List<String>) {
        val ok: Boolean get() = value != null
        fun report(): String = events.joinToString("\n")
    }

    fun <T> run(attempts: List<Attempt<T>>, maxRetries: Int = 1): Result<T> {
        val events = ArrayList<String>()
        val retries = maxRetries.coerceIn(0, 3)
        for (a in attempts) {
            var tries = 0
            while (tries <= retries) {
                val o: Outcome<T> = try { a.run() } catch (e: Exception) { Outcome.Failed(e.javaClass.simpleName) }
                when (o) {
                    is Outcome.Ok -> {
                        if (tries > 0 || events.isNotEmpty()) events.add("${a.name}: تمام بعد ما صلّحت")
                        return Result(o.value, false, events)
                    }
                    is Outcome.Refused -> {
                        events.add("${a.name}: مرفوض (${o.reason}). مش هعيد ولا هحوّل.")
                        return Result(null, true, events)
                    }
                    is Outcome.Failed -> {
                        events.add("${a.name}: فشل (${o.reason}) محاولة ${tries + 1}")
                        tries++
                    }
                }
            }
            events.add("${a.name}: هجرّب البديل")
        }
        events.add("كل البدائل فشلت. وقفت وبقولك.")
        return Result(null, false, events)
    }
}
