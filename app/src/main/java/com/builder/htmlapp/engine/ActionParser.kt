package com.builder.htmlapp.engine

/**
 * Parses a small action language for phone agents, e.g.
 *   do(action="Tap", element=[540,1200])
 *   do(action="Type", text="hello")
 *   do(action="Launch", app="Settings")
 * Format inspired by Open-AutoGLM (Apache-2.0). Own implementation, no code copied.
 */
object ActionParser {
    data class Action(val name: String, val args: Map<String, String>, val point: Pair<Int, Int>? = null)

    private val call = Regex("do\\(\\s*action\\s*=\\s*\"([A-Za-z_]+)\"(.*)\\)\\s*$", RegexOption.DOT_MATCHES_ALL)
    private val strArg = Regex("([A-Za-z_]+)\\s*=\\s*\"([^\"]*)\"")
    private val pointArg = Regex("element\\s*=\\s*\\[\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*\\]")
    private val allowed = setOf("Tap", "Type", "Swipe", "Launch", "Back", "Home", "Wait", "Take_over")

    fun parse(line: String): Action? {
        val m = call.find(line.trim()) ?: return null
        val name = m.groupValues[1]
        if (name !in allowed) return null
        val rest = m.groupValues[2]
        val args = strArg.findAll(rest).associate { it.groupValues[1] to it.groupValues[2] }
        val p = pointArg.find(rest)?.let {
            val x = it.groupValues[1].toIntOrNull() ?: return null
            val y = it.groupValues[2].toIntOrNull() ?: return null
            x to y
        }
        return Action(name, args, p)
    }
}
