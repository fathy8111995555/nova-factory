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

/**
 * The table as it is read: the id of every symbol, and which of them are vowels.
 *
 * The vowel set is not a detail. The model takes stress as a parallel feature that rides on the next
 * *vowel*, so a stress mark standing before a consonant belongs to the vowel that follows it. Without
 * this, كَلْب would come out with the stress on the k and sound wrong in a way no error would show.
 */
data class SymbolTable(val ids: Map<String, Int>, val vowels: Set<String>)

object TinyVocaText {

    const val COLUMNS = 3
    const val SPACE = "<sp>"
    const val PAD = "<pad>"

    /** Reads the table. Throws on a duplicate symbol or a row that is not three cells. */
    fun parseTable(text: String): SymbolTable {
        val out = LinkedHashMap<String, Int>()
        val vowels = LinkedHashSet<String>()
        text.split("\n").forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val cells = line.split("\t").map { it.trim() }
            val at = "سطر ${index + 1}"
            if (cells.size != COLUMNS) throw IllegalArgumentException("$at: لازم $COLUMNS أعمدة، لقيت ${cells.size}")
            val id = cells[0].toIntOrNull() ?: throw IllegalArgumentException("$at: المعرّف مش رقم")
            if (out.put(cells[1], id) != null) throw IllegalArgumentException("$at: الرمز ${cells[1]} مكرر")
            if (cells[2] == "vowel") vowels.add(cells[1])
        }
        if (out.isEmpty()) throw IllegalArgumentException("جدول الرموز فاضي")
        return SymbolTable(out, vowels)
    }

    /**
     * Phonemes to ids. Words are separated by spaces and each boundary becomes one <sp> token,
     * ˈ and ˌ ride on the next token as the parallel stress feature, and the longest symbol that
     * matches wins so aː, tʃ and eɪ stay single tokens.
     */
    fun tokenize(phonemes: String, table: SymbolTable): Tokenized {
        val space = table.ids[SPACE] ?: throw IllegalArgumentException("الجدول مفيهوش $SPACE")
        val multi = table.ids.keys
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
                val id = table.ids[token] ?: throw IllegalArgumentException("الرمز $token مش في الجدول")
                ids.add(id)
                if (token in table.vowels) {
                    stress.add(pending)
                    pending = 0
                } else {
                    stress.add(0)
                }
                i += token.length
            }
        }
        if (pending != 0) throw IllegalArgumentException("علامة شدة في آخر الكلام من غير حرف متحرك بعدها")
        return Tokenized(ids.toIntArray(), stress.toIntArray())
    }

    /** eSpeak's separator preserves phone boundaries that longest-match segmentation can lose. */
    private fun tokenizeSeparated(ipa: String, table: SymbolTable): Tokenized {
        val ids = ArrayList<Int>()
        val stress = ArrayList<Int>()
        for (word in ipa.trim().split(Regex("\\s+"))) {
            if (word.isEmpty()) continue
            if (ids.isNotEmpty()) {
                ids.add(table.ids.getValue(SPACE))
                stress.add(0)
            }
            var pending = 0
            for (chunk in word.split('|')) {
                val mark = when (chunk.firstOrNull()) { 'ˈ' -> 1; 'ˌ' -> 2; else -> 0 }
                if (mark != 0) pending = mark
                val phone = if (mark != 0) chunk.drop(1) else chunk
                if (phone.isEmpty() && mark != 0) continue
                val id = table.ids[phone] ?: throw IllegalArgumentException("رمز نطق مش مدعوم: $phone")
                ids.add(id)
                val vowel = phone in table.vowels
                stress.add(if (vowel) pending else 0)
                if (vowel) pending = 0
            }
            require(pending == 0) { "علامة نطق ملهاش حرف متحرك بعدها" }
        }
        return Tokenized(ids.toIntArray(), stress.toIntArray())
    }

    /** The ids of a whole utterance: <bos>, the words, <eos>. */
    fun sentence(phonemes: String, table: SymbolTable): Tokenized {
        val body = if ('|' in phonemes) tokenizeSeparated(phonemes, table) else tokenize(phonemes, table)
        val bos = table.ids["<bos>"] ?: throw IllegalArgumentException("الجدول مفيهوش <bos>")
        val eos = table.ids["<eos>"] ?: throw IllegalArgumentException("الجدول مفيهوش <eos>")
        val ids = IntArray(body.size + 2)
        val stress = IntArray(body.size + 2)
        ids[0] = bos
        body.ids.copyInto(ids, 1)
        body.stress.copyInto(stress, 1)
        ids[ids.size - 1] = eos
        return Tokenized(ids, stress)
    }
}
