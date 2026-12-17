package com.nova.agent

import java.io.File

/** What happens during a run, in order. The screen reads this; nothing else invents a state. */
sealed interface LoopEvent {
    data class ModelSaid(val turn: Int, val text: String) : LoopEvent
    data class ToolRan(val turn: Int, val name: String, val ok: Boolean, val output: String) : LoopEvent
    data class Stopped(val reason: String) : LoopEvent
    data class Finished(val summary: String, val turns: Int) : LoopEvent
}

/** The end of a run. [reason] is set when it stopped early, in Arabic, for the person to read. */
data class LoopResult(val ok: Boolean, val summary: String, val turns: Int, val reason: String? = null)

/**
 * The loop that turns a chat into work: ask, call one tool, read the result, ask again.
 *
 * Two rules make it safe to leave running. It ends only on an explicit completion block, so a model
 * that wanders cannot look finished; and it always ends with a reason, so a stop is never silent. The
 * tools themselves declare their risk, and a tool that changes the phone does not run until someone
 * said yes - the prompt is not trusted for that.
 */
class ToolLoop(
    private val tools: List<Tool>,
    private val budget: ContextBudget,
    private val ask: (String) -> String,
    private val guard: Guard = Guard(),
    private val maxTurns: Int = 6,
    /* Where the actions land. The gate digests the files an action names, and a gate that is not
       told where the workspace is has nothing to digest: every action would be recorded as having
       changed nothing. */
    private val workspace: File? = null,
    /* The one place an action happens. Without an approval path the gate answers no, so a write is
       refused instead of quietly running. */
    private val gate: Gate = Gate({ Answer.NO }),
    private val onEvent: (LoopEvent) -> Unit = {},
) {
    private val byName = tools.associateBy { it.spec.name }

    fun run(question: String, history: List<String> = emptyList()): LoopResult {
        guard.reset()
        val observations = mutableListOf<String>()
        var turn = 0
        while (turn < maxTurns) {
            turn++
            val fitted = budget.fit(history + observations, question)
            val prompt = buildString {
                appendLine(ToolParse.contract(tools.map { it.spec }))
                appendLine()
                appendLine("المطلوب: $question")
                if (fitted.history.isNotEmpty()) {
                    appendLine()
                    appendLine("اللي فات:")
                    fitted.history.forEach { appendLine(it) }
                }
            }
            val reply = runCatching { ask(prompt) }.getOrElse { error ->
                val reason = "الموديل مردّش: ${error.message ?: "سبب مش معروف"}"
                onEvent(LoopEvent.Stopped(reason))
                return LoopResult(false, "", turn, reason)
            }
            onEvent(LoopEvent.ModelSaid(turn, reply))
            when (val parsed = ToolParse.parse(reply)) {
                is Parsed.Done -> {
                    onEvent(LoopEvent.Finished(parsed.summary, turn))
                    return LoopResult(true, parsed.summary, turn)
                }
                is Parsed.Bad -> {
                    observations.add("ملاحظة: ${parsed.reason}")
                    onEvent(LoopEvent.ToolRan(turn, "—", false, parsed.reason))
                }
                is Parsed.Call -> {
                    val tool = byName[parsed.name]
                    if (tool == null) {
                        val reason = "مفيش أداة اسمها ${parsed.name}"
                        observations.add("ملاحظة: $reason")
                        onEvent(LoopEvent.ToolRan(turn, parsed.name, false, reason))
                        guard.record(false)?.let { return stop(it, turn) }
                        continue
                    }
                    if (tool.spec.risk == Risk.REFUSED) {
                        val reason = "${tool.spec.name} مرفوضة في الكود، مش محتاجة سؤال."
                        onEvent(LoopEvent.Stopped(reason))
                        return LoopResult(false, "", turn, reason)
                    }
                    guard.check(parsed.name, parsed.args)?.let { return stop(it, turn) }
                    val outcome = gate.run(tool, parsed.args, workspace)
                    if (outcome.refused) {
                        val reason = outcome.result.output
                        onEvent(LoopEvent.Stopped(reason))
                        return LoopResult(false, "", turn, reason)
                    }
                    val result = outcome.result
                    onEvent(LoopEvent.ToolRan(turn, parsed.name, result.ok, result.output))
                    observations.add(
                        if (result.ok) "نتيجة أداة: ${parsed.name}\n${result.output}" else "خطأ من ${parsed.name}: ${result.output}",
                    )
                    guard.record(result.ok)?.let { return stop(it, turn) }
                }
            }
        }
        val reason = "وقفت بعد $maxTurns دورات من غير بلوك إنهاء."
        onEvent(LoopEvent.Stopped(reason))
        return LoopResult(false, "", turn, reason)
    }

    private fun stop(reason: String, turn: Int): LoopResult {
        onEvent(LoopEvent.Stopped(reason))
        return LoopResult(false, "", turn, reason)
    }
}
