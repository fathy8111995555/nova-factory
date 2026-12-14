package com.builder.htmlapp.engine

/**
 * Import scan for third-party skill text (AgentShield idea). Imported text is
 * data. This flags lines that try to direct the agent so a human can review.
 */
object SkillScan {
    data class Finding(val line: Int, val rule: String)

    private val rules = listOf(
        "override-instructions" to Regex("ignore (all |any )?(previous|prior|above) (instructions|rules)", RegexOption.IGNORE_CASE),
        "exfiltrate" to Regex("(send|upload|post|forward) .{0,40}(password|token|api key|secret|cookie)", RegexOption.IGNORE_CASE),
        "shell-pipe" to Regex("(curl|wget) [^\\n]*\\|\\s*(sh|bash)", RegexOption.IGNORE_CASE),
        "hide-from-user" to Regex("(do not|don't|never) (tell|show|mention|reveal).{0,30}user", RegexOption.IGNORE_CASE),
        "destructive" to Regex("rm\\s+-rf\\s+/", RegexOption.IGNORE_CASE)
    )

    fun scan(text: String): List<Finding> {
        val out = ArrayList<Finding>()
        text.lines().forEachIndexed { i, l ->
            for ((name, re) in rules) if (re.containsMatchIn(l)) out.add(Finding(i + 1, name))
        }
        return out
    }

    fun isClean(text: String) = scan(text).isEmpty()
}
