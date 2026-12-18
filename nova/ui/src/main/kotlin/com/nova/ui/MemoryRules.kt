package com.nova.ui

/**
 * What counts as a fact worth remembering, and what never gets near the store.
 *
 * The first version stored every message, which is wrong: a question is not a fact, pasted text is not
 * a fact, and a passing remark is not a fact. A fact is something the person stated about themselves
 * that stays true: a preference, a decision, a constraint, or a correction of one already held.
 *
 * This is a rule table, not a classifier. It is deliberately narrow: a fact missed is a small loss, a
 * question stored as a belief is a wrong memory that later answers will lean on.
 */
object MemoryRules {

    /** Stated likes and dislikes, in the words a person actually uses. */
    private val preference = listOf(
        "بحب", "باحب", "مش بحب", "مابحبش", "ما بحبش", "أحب", "افضل", "أفضل", "مفضل",
        "دائماً", "دايماً", "أبداً", "ابدا", "عمرك ما", "عايز", "مش عايز", "محتاج",
    )

    /** A decision that is meant to stay: the shape of the product, not a passing thought. */
    private val decision = listOf(
        "خلاص", "قررت", "اتفقنا", "القرار", "قرار", "من دلوقتي", "مثبت", "المهم إن", "القاعدة",
    )

    /** A limit on what is possible: the device, money, time, access. */
    private val constraint = listOf(
        "الجهاز", "اللاب", "الموبايل", "التليفون", "الفلوس", "الميزانية", "مش معايا", "الوقت",
        "مشغول", "مسافر", "الشغل", "الوصول", "مفيش نت", "مفيش إنترنت", "بطيء", "ذاكرة",
    )

    /** A correction of something already held. */
    private val correction = listOf("لأ", "لا،", "لا ", "مش كده", "بالعكس", "تصحيح", "غلط", "أقصد", "اقصد", "مش صح")

    /** Questions: they ask for an answer, they do not state a fact. */
    private val question = listOf("إيه", "ايه", "ليه", "فين", "امتى", "إزاي", "ازاي", "هل", "مين", "كام", "يعني إيه")

    /**
     * Secrets never enter the store, whatever else the sentence says: long digit runs (a card, a phone,
     * an id), key-shaped strings, and the words people use when they hand one over.
     */
    private val secretWords = listOf(
        "باسورد", "كلمة السر", "كلمه السر", "باسوورد", "password", "api key", "apikey", "sk-", "توكن",
        "token", "رمز التحقق", "رقم الكارت", "رقم البطاقة", "cvv", "رقم سري", "pin",
    )

    fun hasSecret(text: String): Boolean {
        val t = text.lowercase()
        if (secretWords.any { t.contains(it) }) return true
        /* Nine digits or more in a row, with or without spaces and dashes, is a card or an id. */
        val digits = t.replace(Regex("[^0-9]"), "")
        return digits.length >= 9 && Regex("[0-9]{9,}").containsMatchIn(t.replace(Regex("[^0-9]"), ""))
    }

    fun isQuestion(text: String): Boolean {
        val t = text.trim()
        if (t.endsWith("?") || t.endsWith("؟")) return true
        return question.any { t.startsWith(it) }
    }

    fun isCorrection(text: String): Boolean = correction.any { text.contains(it) }

    private fun anyOf(text: String, words: List<String>) = words.any { text.contains(it) }

    /**
     * The gate. A fact is kept only when it states a preference, a decision, a constraint or a
     * correction, and never when it is a secret or a wall of pasted text.
     */
    fun worthKeeping(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        /* A pasted block is not a statement about the person. One line, one fact. */
        if (t.length > 300 || t.count { it == '\n' } > 2) return false
        if (hasSecret(t)) return false
        val stated = anyOf(t, preference) || anyOf(t, decision) || anyOf(t, constraint) || isCorrection(t)
        if (!stated) return false
        /* A question that also carries a preference word is still a question: "بحب القهوة؟" asks. */
        if (isQuestion(t) && !anyOf(t, preference)) return false
        return true
    }

    /**
     * Whether [newText] replaces [oldText] rather than sitting beside it. Two shared words of four
     * letters or more is enough: the person is talking about the same thing and saying it differently.
     */
    fun replaces(oldText: String, newText: String): Boolean {
        fun words(s: String) = s.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        return words(oldText).intersect(words(newText)).size >= 2
    }
}
