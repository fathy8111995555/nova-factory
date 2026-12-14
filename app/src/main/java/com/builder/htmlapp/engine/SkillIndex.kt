package com.builder.htmlapp.engine

/**
 * Keyword chunk index (Graphify / book-to-skill idea): split long text into
 * chunks, then load only the best 1-2 for a query. Pure Kotlin, no I/O.
 * Imported text is data only: it is never executed or treated as instructions.
 */
class SkillIndex(text: String, private val chunkChars: Int = 600) {
    data class Chunk(val id: Int, val text: String, val terms: Set<String>)

    val chunks: List<Chunk>

    init {
        val out = ArrayList<Chunk>()
        val sb = StringBuilder()
        fun flush() {
            if (sb.isNotBlank()) {
                val t = sb.toString().trim()
                out.add(Chunk(out.size, t, terms(t)))
            }
            sb.setLength(0)
        }
        for (para in text.split(Regex("\\n\\s*\\n"))) {
            if (sb.length + para.length > chunkChars) flush()
            sb.append(para).append("\n\n")
        }
        flush()
        chunks = out
    }

    fun query(q: String, limit: Int = 2): List<Chunk> {
        val qt = terms(q)
        if (qt.isEmpty()) return emptyList()
        return chunks.map { it to it.terms.count { t -> t in qt } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit).map { it.first }
    }

    companion object {
        private val stop = setOf("the", "a", "an", "and", "or", "of", "to", "in", "is", "for", "on")
        fun terms(s: String): Set<String> =
            s.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length > 2 && it !in stop }.toSet()
    }
}
