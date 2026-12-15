package com.builder.htmlapp.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Small per-app notes Nova keeps (for example "WhatsApp: the user prefers voice notes").
 * Pure logic. Stored by the caller as one JSON string. Capped so it stays light on weak phones.
 */
object PerAppMemory {
    const val MAX_PER_APP = 20
    const val MAX_NOTE_LEN = 200

    fun parse(saved: String?): Map<String, List<String>> {
        if (saved.isNullOrBlank()) return emptyMap()
        return try {
            val o = JSONObject(saved)
            val out = LinkedHashMap<String, List<String>>()
            for (k in o.keys()) {
                val a = o.optJSONArray(k) ?: continue
                val l = ArrayList<String>()
                for (i in 0 until a.length()) l.add(a.optString(i))
                out[k] = l
            }
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun serialize(m: Map<String, List<String>>): String {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, JSONArray(v))
        return o.toString()
    }

    /** Adds a note. Duplicates are ignored. Oldest notes drop when over the cap. */
    fun add(m: Map<String, List<String>>, pkg: String, note: String): Map<String, List<String>> {
        val n = note.trim().take(MAX_NOTE_LEN)
        if (n.isEmpty()) return m
        val cur = m[pkg] ?: emptyList()
        if (n in cur) return m
        return m + (pkg to (cur + n).takeLast(MAX_PER_APP))
    }

    fun forApp(m: Map<String, List<String>>, pkg: String): List<String> = m[pkg] ?: emptyList()

    fun clear(m: Map<String, List<String>>, pkg: String): Map<String, List<String>> = m - pkg

    /** Short text for a model prompt. Empty when there are no notes. */
    fun promptFor(m: Map<String, List<String>>, pkg: String): String {
        val l = forApp(m, pkg)
        return if (l.isEmpty()) "" else l.joinToString("\n") { "- $it" }
    }
}
