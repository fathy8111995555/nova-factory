package com.nova.agent

import java.io.File
import java.security.MessageDigest

/** What the person answered about one action. Only this answer lets a write happen. */
enum class Answer { YES, NO }

/** One action waiting for a person: what it is, on what, and the line the screen shows. */
data class Approval(val id: Long, val tool: String, val args: Map<String, String>, val line: String)

/**
 * What one action did, written down whether or not it changed anything.
 *
 * [before] and [after] are digests of every file the action named, so "it ran" is a fact about the
 * disk and not about what the model said. A write that left the file identical is recorded as such.
 */
data class Witness(
    val tool: String,
    val args: Map<String, String>,
    val asked: Boolean,
    val ran: Boolean,
    val ok: Boolean,
    val before: Map<String, String>,
    val after: Map<String, String>,
    val detail: String,
) {
    val changed: Boolean get() = ran && before != after
}

/**
 * The one place an action is allowed to happen.
 *
 * The model's output is never permission: a tool that changes the phone runs only after a person
 * answered yes to that exact action, and a tool the code refuses never runs and is never asked
 * about. Every call leaves a [Witness] behind, so the report can say what ran and what it changed
 * instead of trusting the model's account of it.
 */
class Gate(
    private val ask: (Approval) -> Answer,
    /* Deleting, sending and buying do not go through [ask]: they need this second, separate
       confirmation. No review callback means no path, and the action is refused rather than asked. */
    private val review: ((Approval) -> Answer)? = null,
    private val record: (Witness) -> Unit = {},
) {
    private var nextId = 1L
    private val log = mutableListOf<Witness>()

    /** Every action this run took, in order. */
    fun history(): List<Witness> = log.toList()

    fun run(tool: Tool, args: Map<String, String>, workspace: File? = null): GateOutcome {
        val spec = tool.spec
        if (spec.risk == Risk.REFUSED) {
            return GateOutcome(
                note(tool, args, workspace, asked = false, ran = false, ok = false,
                    detail = "${spec.name} مرفوضة في الكود: مش بتتنفذ ولا بتتسأل."),
                refused = true,
            )
        }
        var asked = false
        if (spec.risk == Risk.REVIEW) {
            asked = true
            val approval = Approval(
                id = nextId++,
                tool = spec.name,
                args = args,
                line = "مراجعة: ${spec.name} على ${args.values.joinToString(", ")}. مفيش تنفيذ غير بتأكيدك بإيدك.",
            )
            if (review == null || review.invoke(approval) != Answer.YES) {
                return GateOutcome(
                    note(tool, args, workspace, asked = true, ran = false, ok = false,
                        detail = "مراجعة: ${spec.name} واقفة لحد تأكيد بإيد فا، ومفيش مسار تاني."),
                    refused = true,
                )
            }
        }
        if (spec.risk == Risk.NEEDS_OK) {
            asked = true
            val approval = Approval(
                id = nextId++,
                tool = spec.name,
                args = args,
                line = "نوفا عايزة تنفّذ ${spec.name} على ${args.values.joinToString(", ")}. توافق؟",
            )
            if (ask(approval) != Answer.YES) {
                return GateOutcome(
                    note(tool, args, workspace, asked = true, ran = false, ok = false,
                        detail = "محتاج موافقة: ${spec.name} ماتنفذتش لأن محدش وافق."),
                    refused = true,
                )
            }
        }
        val before = fingerprints(args, workspace)
        val result = runCatching { tool.run(args) }.getOrElse { error ->
            ToolResult(false, "الأداة وقعت: ${error.message ?: error::class.simpleName}")
        }
        return GateOutcome(
            note(tool, args, workspace, asked = asked, ran = true, ok = result.ok,
                detail = result.output, before = before),
            ran = true,
        )
    }

    private fun note(
        tool: Tool,
        args: Map<String, String>,
        workspace: File?,
        asked: Boolean,
        ran: Boolean,
        ok: Boolean,
        detail: String,
        before: Map<String, String> = fingerprints(args, workspace),
    ): ToolResult {
        val after = fingerprints(args, workspace)
        val witness = Witness(tool.spec.name, args, asked, ran, ok, before, after, detail)
        log.add(witness)
        record(witness)
        return ToolResult(ok, detail)
    }

    /** A digest per path the action named, or "absent", so the witness can show a real change. */
    private fun fingerprints(args: Map<String, String>, workspace: File?): Map<String, String> {
        if (workspace == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (value in args.values) {
            val file = Tool.resolve(workspace, value) ?: continue
            out[value] = if (file.isFile) digest(file) else "absent"
        }
        return out
    }

    private fun digest(file: File): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                md.update(buffer, 0, read)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }.take(16)
    }.getOrElse { "unreadable" }
}

/** What the gate decided and what happened, so the loop can stop or carry on with the reason. */
data class GateOutcome(val result: ToolResult, val ran: Boolean = false, val refused: Boolean = false)
