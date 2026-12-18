package nova.prompt

/**
 * ليه الرسالة اتقبلت أو اترفضت. مش للزينة: من غيرها بنبقى عارفين إن حاجة اترفضت،
 * مش عارفين ليه، وده أول طريق إن البوابة تتوسّع لحد ما تسيب كل حاجة تعدي.
 */
enum class GateReason {
    PREFERENCE,   // تفضيل صريح
    DECISION,     // قرار بيفتحدد شكل المنتج (بيبقى مثبّت)
    CONSTRAINT,   // قيد: جهاز، فلوس، وقت، وصول
    CORRECTION,   // تصحيح صريح لحقيقة موجودة
    DUPLICATE,    // نفس حقيقة موجودة — بتأكيد مش إضافة
    SECRET,       // فيها سر
    QUOTED,       // نص جاي من حد تاني
    QUESTION,     // سؤال
    REQUEST,      // طلب أو تعليمة
    COMMENT,      // تعليق عابر
    EMPTY
}

/**
 * حقيقة مرشّحة — لسه من غير معرّف، وممكن تكون تصحيح لحقيقة موجودة.
 *
 * @param supersedesId لو مش null، دي **بديل** للحقيقة دي مش إضافة جنبها
 * @param confirmsFactId لو مش null، الرسالة دي تأكيد لحقيقة موجودة (بيزوّد أيام التأكيد)
 */
data class FactCandidate(
    val text: String,
    val kind: FactKind,
    val supersedesId: String? = null,
    val pinned: Boolean = false,
    val confirmsFactId: String? = null
)

data class GateResult(val fact: FactCandidate?, val reason: GateReason, val rule: String) {
    val accepted: Boolean get() = fact != null
}

/**
 * بوابة الاستخلاص: الرسالة بتبقى حقيقة **بس** لو هي واحدة من أربعة:
 * تفضيل صريح، قرار مثبّت، قيد، أو تصحيح صريح لحقيقة موجودة.
 *
 * كل حاجة تانية بترجع `null` بسبب مسجّل. ده مش تشدد زيادة: الباني وصّل الاستدعاء على كل رسالة،
 * فلو البوابة واسعة، السؤال بيبقى حقيقة، والنص المنسوخ بيبقى حقيقة، والتصحيح بيبقى حقيقة مضادة،
 * والذاكرة بتتراكم بدل ما تتعلّم.
 *
 * القرارات كلها ميكانيكية ومحددة: نفس الرسالة → نفس النتيجة، من غير أي موديل ولا عشوائية.
 */
object FactGate {

    // ---------- علامات النصوص الجاية من حد تاني ----------
    private val QUOTE_MARKERS = listOf(
        "«", "»", "\"", "قال لي", "قالت لي", "بيقتبس", "منقول", "بيبعتلي", "بعتلي",
        "من الإيميل", "من الايميل", "على لسان", "حرفيًا", "حرفيا", "نقلًا عن", "نقلا عن",
        "forwarded", "الرسالة دي من", "واحد بيقول", "حد بيقول", "صاحبي بيقول", "مكتوب فيه"
    )

    // ---------- التصحيح ----------
    private val CORRECTION_MARKERS = listOf(
        "غلط", "تصحيح", "مش صح", "مش كده", "بالعكس", "الحقيقة إن", "الحقيقه ان", "غير كده", "مش زي ما"
    )

    // ---------- السؤال ----------
    private val QUESTION_STARTS = listOf(
        "ايه", "إيه", "ليه", "ليه ", "كيف", "ازاي", "إزاي", "هل", "امتى", "إمتى", "فين", "مين",
        "كام", "قد ايه", "قد إيه", "ينفع", "هو ", "هي ", "طب "
    )

    /** سؤال كمان لما ينتهي بكلمة استفهام، زي «مساحة التطبيق كام» و«وصلت لحد فين». */
    private val QUESTION_ENDS = listOf(
        "كام", "ايه", "إيه", "فين", "مين", "ليه", "امتى", "إمتى", "ازاي", "إزاي", "قد ايه", "قد إيه"
    )

    // ---------- القرار ----------
    private val DECISION_MARKERS = listOf(
        "أهم حاجة", "اهم حاجة", "القرار", "من دلوقتي", "من دلوقت", "قاعدة", "مبدأ", "مش هيتغير",
        "نعتمد", "الخطة إن", "الخطه ان", "قررت", "اتفقنا إن", "اتفقنا ان", "يثبت"
    )

    // ---------- التفضيل ----------
    private val PREFERENCE_MARKERS = listOf(
        "بحب", "مش بحب", "بكره", "أكره", "اكره", "مفضل", "أفضل", "افضل", "بفضل",
        "عايز", "عاوز", "مش عايز", "مش عاوز", "بستخدم", "بستعمل", "دايماً", "دايما",
        "مستحيل", "بيمشي معايا", "مريح ليا", "مش مرتاح"
    )

    // ---------- القيود ----------
    private val CONSTRAINT_MARKERS = listOf(
        "اللاب", "لاب توب", "لاب توبي", "الموبايل", "الجهاز", "رام", "جيجا", "كارت الشاشة",
        "المعالج", "مساحة", "النت", "الباقة", "معنديش", "معايا", "مش عندي", "بفلوس",
        "مجاني", "مجانا", "ميزانية", "ميزانيتي", "المرتب", "سعر", "توقيت", "ساعتي",
        "مفتاح", "api", "اشتراك", "صلاحية", "بسافر", "مشغول", "الشغل", "شغلي"
    )

    // ---------- الطلب / التعليمة ----------
    private val REQUEST_MARKERS = listOf(
        "عايزك", "عاوزك", "محتاج منك", "لازم", "يلا", "بسرعة", "بسرعه",
        "اعمل", "أعمل", "اشتغل", "انشر", "ابعت", "ابعث", "راجع", "صلح", "صلّح",
        "نزل", "جرب", "جرّب", "دور", "قول لي", "سجل", "ظبط", "امسح", "كمّل", "كمل",
        "رجع", "شوف", "بلاش", "خلاص", "خلي", "حط", "ضيف", "عدل", "احسب", "افتح", "قفل"
    )

    // ---------- الأسرار ----------
    private val SECRET_REGEXES = listOf(
        Regex("sk-[A-Za-z0-9_-]{12,}"),
        Regex("(?i)\\b[A-Fa-f0-9]{32,}\\b"),
        Regex("\\b\\d{16}\\b"),
        Regex("(?i)(password|passwd|token|secret|api[_-]?key)\\s*[:=]\\s*\\S{6,}")
    )

    private val STOP = setOf(
        "في", "من", "على", "عن", "الى", "إلى", "ان", "أن", "إن", "هو", "هي", "هما", "انا", "أنا",
        "احنا", "ده", "دي", "كده", "دا", "كان", "كانت", "مع", "بس", "كل", "حاجة", "كلام", "او",
        "أو", "لا", "ما", "لو", "عشان", "علشان", "زي", "برضو", "طيب", "يعني", "اللي", "اللى", "مش"
    )

    fun candidate(message: String, recentFacts: List<MemoryFact> = emptyList()): GateResult {
        val raw = message.trim()
        if (raw.isEmpty()) return GateResult(null, GateReason.EMPTY, "empty")

        val norm = normalize(raw)

        // ١) سر: ما يتخزنش أصلاً، حتى لو الجملة شكلها تفضيل.
        if (SECRET_REGEXES.any { it.containsMatchIn(raw) }) {
            return GateResult(null, GateReason.SECRET, "secret-pattern")
        }

        // ٢) نص جاي من حد تاني: مش حقيقة عن فا.
        val quote = QUOTE_MARKERS.firstOrNull { matches(raw, norm, it) }
        if (quote != null) return GateResult(null, GateReason.QUOTED, "quote-marker:$quote")

        // ٣) تصحيح صريح لحقيقة موجودة.
        val correction = CORRECTION_MARKERS.firstOrNull { matches(raw, norm, it) } ?: startsWithNo(raw)
        if (correction != null) {
            val target = bestMatch(norm, recentFacts)
            if (target != null) {
                return GateResult(
                    FactCandidate(raw, target.kind, supersedesId = target.id, pinned = target.pinned),
                    GateReason.CORRECTION, "correction:$correction→${target.id}"
                )
            }
            return GateResult(null, GateReason.COMMENT, "correction-without-target")
        }

        // ٤) تكرار: تأكيد مش إضافة.
        val same = bestMatch(norm, recentFacts, requireFull = true)
        if (same != null) {
            return GateResult(
                FactCandidate(raw, same.kind, confirmsFactId = same.id, pinned = same.pinned),
                GateReason.DUPLICATE, "duplicate→${same.id}"
            )
        }

        // ٥) سؤال.
        val lastToken = norm.split(' ').lastOrNull() ?: ""
        if (raw.endsWith("؟") || raw.endsWith("?") ||
            QUESTION_STARTS.any { startsWith(norm, it) } ||
            QUESTION_ENDS.any { normalize(it) == lastToken }
        ) {
            return GateResult(null, GateReason.QUESTION, "question")
        }

        // ٥ب) «عايزك/عاوزك» + فعل = طلب، مش تفضيل — «عايز» لوحدها تفضل تفضيل.
        if (matches(raw, norm, "عايزك") || matches(raw, norm, "عاوزك") || matches(raw, norm, "محتاج منك")) {
            return GateResult(null, GateReason.REQUEST, "request:addressed-imperative")
        }

        // ٦) قرار: بيتحول لحقيقة مثبّتة.
        val decision = DECISION_MARKERS.firstOrNull { matches(raw, norm, it) }
        if (decision != null) {
            return GateResult(
                FactCandidate(raw, FactKind.PREFERENCE, pinned = true),
                GateReason.DECISION, "decision:$decision"
            )
        }

        // ٧) تفضيل صريح.
        val pref = PREFERENCE_MARKERS.firstOrNull { matches(raw, norm, it) }
        if (pref != null) {
            return GateResult(FactCandidate(raw, FactKind.PREFERENCE), GateReason.PREFERENCE, "preference:$pref")
        }

        // ٨) قيد.
        val constraint = CONSTRAINT_MARKERS.firstOrNull { matches(raw, norm, it) }
        if (constraint != null) {
            return GateResult(FactCandidate(raw, FactKind.CONSTRAINT), GateReason.CONSTRAINT, "constraint:$constraint")
        }

        // ٩) طلب أو تعليمة.
        val request = REQUEST_MARKERS.firstOrNull { matches(raw, norm, it) }
        if (request != null) return GateResult(null, GateReason.REQUEST, "request:$request")

        // ١٠) تعليق عابر.
        return GateResult(null, GateReason.COMMENT, "no-signal")
    }

    // ---------- أدوات ----------

    /**
     * مطابقة علامة: النص الخام أولاً، وبعدين النص الموحّد.
     * العلامة اللي بتتوحّد لنص فاضي (زي «) ما بتتطابقش على الموحّد — وإلا بتبقى بتطابق كل حاجة.
     */
    private fun matches(raw: String, norm: String, marker: String): Boolean {
        if (marker.isNotEmpty() && raw.contains(marker)) return true
        val n = normalize(marker)
        return n.isNotEmpty() && norm.contains(n)
    }

    private fun startsWith(norm: String, marker: String): Boolean {
        val n = normalize(marker)
        return n.isNotEmpty() && norm.startsWith(n)
    }

    private fun startsWithNo(raw: String): String? {
        val t = raw.trim()
        return if (t == "لأ" || t.startsWith("لأ ") || t.startsWith("لأ،")) "لأ" else null
    }

    /** أحسن حقيقة مطابقة. `requireFull` بيطلب تطابق كامل (للتكرار)، وإلا اكتفاء بالتداخل (للتصحيح). */
    fun bestMatch(norm: String, facts: List<MemoryFact>, requireFull: Boolean = false): MemoryFact? {
        val msgTokens = tokens(norm)
        if (msgTokens.isEmpty()) return null
        var best: MemoryFact? = null
        var bestScore = 0.0
        for (f in facts) {
            val ft = tokens(normalize(f.text))
            if (ft.isEmpty()) continue
            val overlap = ft.count { it in msgTokens }
            if (overlap == 0) continue
            val score = overlap.toDouble() / ft.size
            val ok = if (requireFull) score >= 0.9 else (overlap >= 2 || score >= 0.5)
            if (ok && score > bestScore) { best = f; bestScore = score }
        }
        return best
    }

    /** توحيد: تطويل، تشكيل، همزات، ى/ي، ة/ه، أرقام عربية، ترقيم، مسافات. */
    fun normalize(text: String): String {
        val sb = StringBuilder()
        for (ch in text) {
            val c = when (ch) {
                '\u0640' -> continue
                in '\u064B'..'\u0652' -> continue
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                'ة' -> 'ه'
                '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'
                '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'
                else -> ch
            }
            sb.append(if (c.isLetterOrDigit() || c == ' ') c else ' ')
        }
        return sb.toString().lowercase().split(' ').filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun tokens(norm: String): Set<String> =
        norm.split(' ').filter { it.length >= 3 && it !in STOP }.toSet()
}

/**
 * The gate's own view of a fact already held, so it can decide DUPLICATE and CORRECTION without
 * knowing the store. [DeviceMemory] maps the store's entries onto this before asking.
 */
enum class FactKind { PREFERENCE, DECISION, CONSTRAINT, OTHER }

data class MemoryFact(
    val id: String,
    val text: String,
    val kind: FactKind,
    val pinned: Boolean = false,
    val days: Int,
    val firstSeen: Long,
    val lastSeen: Long,
)
