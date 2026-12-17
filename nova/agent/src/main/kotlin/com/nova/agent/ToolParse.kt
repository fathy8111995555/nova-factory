package com.nova.agent

/**
 * Reading one tool call out of a model's reply, strictly.
 *
 * The model is told to answer with one fenced block, and anything else is a refusal with a reason.
 * Being strict here is what keeps a half-written or invented call from reaching a tool: a call that
 * does not parse is an error the model reads back, not a guess the code makes.
 */
sealed interface Parsed {
    data class Call(val name: String, val args: Map<String, String>) : Parsed
    data class Done(val summary: String) : Parsed
    data class Bad(val reason: String) : Parsed
}

object ToolParse {

    private const val OPEN = "```"

    /** The first fenced block, its language tag, and its body. */
    private fun fenced(reply: String): Pair<String, String>? {
        val start = reply.indexOf(OPEN)
        if (start < 0) return null
        val afterOpen = start + OPEN.length
        val lineEnd = reply.indexOf('\n', afterOpen)
        if (lineEnd < 0) return null
        val tag = reply.substring(afterOpen, lineEnd).trim().lowercase()
        val end = reply.indexOf(OPEN, lineEnd)
        if (end < 0) return null
        return tag to reply.substring(lineEnd + 1, end)
    }

    fun parse(reply: String): Parsed {
        val block = fenced(reply) ?: return Parsed.Bad("مفيش بلوك أدوات في الرد.")
        val (tag, body) = block
        val json = runCatching { org.json.JSONObject(body.trim()) }
            .getOrElse { return Parsed.Bad("البلوك مش JSON سليم.") }
        return when (tag) {
            "done" -> {
                val summary = json.optString("summary").trim()
                if (summary.isEmpty()) Parsed.Bad("بلوك الإنهاء من غير ملخص.") else Parsed.Done(summary)
            }
            "tool" -> {
                val name = json.optString("tool").trim()
                if (name.isEmpty()) return Parsed.Bad("النداء من غير اسم أداة.")
                val argsJson = json.optJSONObject("args") ?: return Parsed.Bad("النداء من غير وسايط.")
                val args = LinkedHashMap<String, String>()
                argsJson.keys().forEach { key -> args[key] = argsJson.optString(key) }
                Parsed.Call(name, args)
            }
            else -> Parsed.Bad("البلوك اسمه [$tag] مش tool ولا done.")
        }
    }

    /** What the model is told to answer with, in the same words every turn. */
    fun contract(tools: List<ToolSpec>): String = buildString {
        appendLine("عندك الأدوات دي وبس:")
        tools.forEach { appendLine("- ${it.name}(${it.args.joinToString(", ")}): ${it.description}") }
        appendLine()
        appendLine("لو محتاج أداة، ابعت بلوك واحد بس بالشكل ده:")
        appendLine("```tool")
        appendLine("{\"tool\": \"read_file\", \"args\": {\"path\": \"notes.txt\"}}")
        appendLine("```")
        appendLine("ولو خلصت، ابعت بلوك الإنهاء ده، ومفيش غيره:")
        appendLine("```done")
        appendLine("{\"summary\": \"اللي اتعمل في سطر\"}")
        appendLine("```")
        append("ممنوع أي كلام تاني مع البلوك. من غير بلوك إنهاء الشغل ما ينتهيش.")
    }
}
