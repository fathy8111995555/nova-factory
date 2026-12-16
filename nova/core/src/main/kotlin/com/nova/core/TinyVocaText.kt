package com.nova.core

/**
 * The model's own symbol table, and the one rule that turns phonemes into the ids it expects.
 *
 * The table is data, not code: it ships as a file and is read at runtime, because the order of the
 * symbols is baked into the model's weights. A symbol that is not in the table is never guessed at:
 * it stops the sentence with a line naming it, since a wrong id would come out as noise and a
 * missing one as silence.
 */
data class Tokenized(val ids: IntArray, val stress: IntArray) {
    val size: Int get() = ids.size
}

object TinyVocaText {

    const val COLUMNS = 3
    const val SPACE = "<sp>"
    const val PAD = "<pad>"

    /** symbol -> id, in file order. Throws on a duplicate symbol or a row that is not three cells. */
    fun parseTable(text: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        text.split("\n").forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val cells = line.split("\t").map { it.trim() }
            val at = "سطر ${index + 1}"
            if (cells.size != COLUMNS) throw IllegalArgumentException("$at: لازم $COLUMNS أعمدة، لقيت ${cells.size}")
            val id = cells[0].toIntOrNull() ?: throw IllegalArgumentException("$at: المعرّف مش رقم")
            if (out.put(cells[1], id) != null) throw IllegalArgumentException("$at: الرمز ${cells[1]} مكرر")
        }
        if (out.isEmpty()) throw IllegalArgumentException("جدول الرموز فاضي")
        return out
    }

    /**
     * Phonemes to ids. Words are separated by spaces and each boundary becomes one <sp> token,
     * ˈ and ˌ ride on the next token as the parallel stress feature, and the longest symbol that
     * matches wins so aː, tʃ and eɪ stay single tokens.
     */
    fun tokenize(phonemes: String, table: Map<String, Int>): Tokenized {
        val space = table[SPACE] ?: throw IllegalArgumentException("الجدول مفيهوش $SPACE")
        val multi = table.keys
            .filter { it.length > 1 && !it.startsWith("<") }
            .sortedByDescending { it.length }
        val ids = ArrayList<Int>()
        val stress = ArrayList<Int>()
        var pending = 0
        var first = true
        for (word in phonemes.trim().split(" ")) {
            if (word.isEmpty()) continue
            if (!first) {
                ids.add(space)
                stress.add(0)
            }
            first = false
            var i = 0
            while (i < word.length) {
                val ch = word[i]
                if (ch == 'ˈ' || ch == 'ˌ') {
                    pending = if (ch == 'ˈ') 1 else 2
                    i += 1
                    continue
                }
                var token: String? = null
                for (candidate in multi) {
                    if (word.startsWith(candidate, i)) {
                        token = candidate
                        break
                    }
                }
                if (token == null) token = ch.toString()
                val id = table[token] ?: throw IllegalArgumentException("الرمز $token مش في الجدول")
                ids.add(id)
                stress.add(pending)
                pending = 0
                i += token.length
            }
        }
        if (pending != 0) throw IllegalArgumentException("علامة شدة في آخر الكلام من غير حرف متحرك بعدها")
        return Tokenized(ids.toIntArray(), stress.toIntArray())
    }

    /** The ids of a whole utterance: <bos>, the words, <eos>. */
    fun sentence(phonemes: String, table: Map<String, Int>): Tokenized {
        val body = tokenize(phonemes, table)
        val bos = table["<bos>"] ?: throw IllegalArgumentException("الجدول مفيهوش <bos>")
        val eos = table["<eos>"] ?: throw IllegalArgumentException("الجدول مفيهوش <eos>")
        val ids = IntArray(body.size + 2)
        val stress = IntArray(body.size + 2)
        ids[0] = bos
        body.ids.copyInto(ids, 1)
        body.stress.copyInto(stress, 1)
        ids[ids.size - 1] = eos
        return Tokenized(ids, stress)
    }
}
