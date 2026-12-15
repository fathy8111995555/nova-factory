package com.builder.htmlapp.engine

/**
 * توجيه ببلاش: أوامر بسيطة تتنفّذ محليًا من غير أي موديل.
 * ده اللي بيخلي الرد فوري ويوفّر البطارية والتوكنز.
 *
 * innovator: تطبيع عربي (تشكيل/همزات/أرقام هندية)، حدود كلمات للبادئات،
 * وأي أمر مركّب ("افتح يوتيوب وشغل أغنية") يروح لحلقة الوكيل بدل ما يتفتح تطبيق غلط.
 */
enum class RouteKind { DIRECT_TOOL, AGENT_LOOP }

data class Route(
    val kind: RouteKind,
    val tool: String? = null,
    val arg: String = "",
    val reason: String = ""
)

object IntentRouter {

    private val openPrefixes = listOf("افتحلي", "افتح", "شغل", "open", "launch")
    private val alarmPrefixes = listOf("منبه", "نبهني", "alarm")
    private val greetings = listOf("يا نوفا", "نوفا", "nova")
    private val fillers = listOf("تطبيق", "برنامج", "app", "the")

    private val connectors = listOf(" and ", " then ", " ثم ", " بعدين ")

    private val appAliases = mapOf(
        "واتساب" to "com.whatsapp",
        "واتس اب" to "com.whatsapp",
        "واتس" to "com.whatsapp",
        "whatsapp" to "com.whatsapp",
        "يوتيوب" to "com.google.android.youtube",
        "youtube" to "com.google.android.youtube",
        "الكاميرا" to "com.android.camera",
        "كاميرا" to "com.android.camera",
        "camera" to "com.android.camera",
        "الاعدادات" to "com.android.settings",
        "اعدادات" to "com.android.settings",
        "settings" to "com.android.settings",
        "الرسايل" to "com.google.android.apps.messaging",
        "رسايل" to "com.google.android.apps.messaging",
        "الرسائل" to "com.google.android.apps.messaging",
        "messages" to "com.google.android.apps.messaging",
        "المنبه" to "com.google.android.deskclock",
        "clock" to "com.google.android.deskclock",
        "كروم" to "com.android.chrome",
        "chrome" to "com.android.chrome",
        "الخرائط" to "com.google.android.apps.maps",
        "خرائط" to "com.google.android.apps.maps",
        "maps" to "com.google.android.apps.maps",
        "جيميل" to "com.google.android.gm",
        "gmail" to "com.google.android.gm",
        "التقويم" to "com.google.android.calendar",
        "calendar" to "com.google.android.calendar",
        "الصور" to "com.google.android.apps.photos",
        "photos" to "com.google.android.apps.photos"
    )

    /** تشكيل، تطويل، همزات، تاء مربوطة/ياء، وأرقام هندية -> شكل موحّد للمقارنة. */
    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        // NFKC folds full-width letters (ｐａｙ -> pay); zero-width characters inside a word are dropped.
        val folded = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC)
            .replace(Regex("[\\u200B-\\u200D\\u2060\\uFEFF]"), "")
        for (ch in folded.trim()) {
            when {
                ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640' -> {}
                ch == 'أ' || ch == 'إ' || ch == 'آ' -> sb.append('ا')
                ch == 'ى' -> sb.append('ي')
                ch == 'ة' -> sb.append('ه')
                ch in '\u0660'..'\u0669' -> sb.append('0' + (ch - '\u0660'))
                ch in '\u06F0'..'\u06F9' -> sb.append('0' + (ch - '\u06F0'))
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun stripWord(text: String, words: List<String>): String {
        for (w in words) {
            if (text == w) return ""
            if (text.startsWith("$w ")) return text.substring(w.length).trim()
        }
        return text
    }

    private fun startsWithWord(text: String, words: List<String>): String? =
        words.firstOrNull { text == it || text.startsWith("$it ") }

    private fun looksCompound(rest: String): Boolean {
        val padded = " $rest "
        if (connectors.any { padded.contains(it) }) return true
        // "يوتيوب وشغل": كلمة تانية بتبدأ بواو العطف
        return rest.split(' ').drop(1).any { it.length > 3 && it.startsWith("و") }
    }

    fun route(command: String): Route {
        val text = normalize(command)

        if (text.isEmpty()) return Route(RouteKind.AGENT_LOOP, reason = "طلب فاضي")

        val body = stripWord(text, greetings)

        // "افتح واتساب" / "open youtube" / "افتح تطبيق كروم"
        val prefix = startsWithWord(body, openPrefixes.map { normalize(it) })
        if (prefix != null) {
            var rest = body.substring(prefix.length).trim()
            rest = stripWord(rest, fillers.map { normalize(it) })
            if (rest.isNotEmpty()) {
                val pkg = appAliases[rest]
                if (pkg != null) {
                    return Route(RouteKind.DIRECT_TOOL, tool = "open_app", arg = pkg, reason = "فتح تطبيق بأمر مباشر")
                }
                // اسم مش معروف: نبعته زي ما هو بس لو كلمة أو اتنين ومفيهوش أمر تاني.
                // "شغل" لوحدها بتكون غالبًا "شغل أغنية": مفيش فتح بإسم مجهول معاها.
                val words = rest.split(' ')
                if (prefix != "شغل" && words.size <= 2 && !looksCompound(rest)) {
                    // الاسم الأصلي بحروفه (قبل التطبيع)
                    val orig = command.trim().split(Regex("\\s+"))
                    val original = orig.takeLast(words.size).joinToString(" ")
                    return Route(RouteKind.DIRECT_TOOL, tool = "open_app", arg = original, reason = "فتح تطبيق بأمر مباشر")
                }
                return Route(RouteKind.AGENT_LOOP, reason = "أمر مركّب بعد الفتح")
            }
        }

        // "منبه 7" / "نبهني 6:30" : لازم يكون فيه وقت، غير كده الوكيل يسأل.
        if (startsWithWord(body, alarmPrefixes.map { normalize(it) }) != null) {
            val time = Regex("""(\d{1,2})(?:[:.](\d{2}))?""").find(body)?.value.orEmpty()
            if (time.isNotEmpty()) {
                return Route(RouteKind.DIRECT_TOOL, tool = "set_alarm", arg = time, reason = "منبّه بأمر مباشر")
            }
            return Route(RouteKind.AGENT_LOOP, reason = "منبّه من غير وقت")
        }

        // أي حاجة تانية محتاجة نظر الشاشة
        return Route(RouteKind.AGENT_LOOP, reason = "محتاج حلقة الوكيل")
    }
}

/**
 * استقرار الشاشة: بنستنى الشاشة تهدى قبل ما ناخد قرار.
 * نفس منطق IdleWaiter في OpenPhoneUse: أول شرط يتحقق يخلّص الانتظار.
 */
object StepSettle {

    const val QUIET_MS = 150L
    const val IDENTICAL_SAMPLE_MS = 120L
    const val MAX_WAIT_MS = 1500L

    fun isSettled(
        previousSample: String?,
        currentSample: String,
        quietMs: Long,
        waitedMs: Long
    ): Boolean {
        if (waitedMs >= MAX_WAIT_MS) return true
        if (quietMs >= QUIET_MS) return true
        if (previousSample != null && previousSample == currentSample) return true
        return false
    }
}

