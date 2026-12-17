package nova.presence

/**
 * حالة الحضور: مش زينة، هي اللي بتحدد إذا نوفا تتكلم ولا تسكت، وإيه اللي تقوله أول ما يفتح.
 *
 * كل الحساب هنا دالة نقية بتاخد الساعة والحالة من برّه، عشان تتختبر على JVM من غير جهاز
 * ومن غير انتظار حقيقي.
 */
enum class PresenceState {
    /** قدامها دلوقتي وبيرد. */
    PRESENT,

    /** التطبيق مفتوح بس سايبه شوية: جاهزة، ما تبدأش كلام. */
    READY,

    /** مش قدامها من ساعات: لما يرجع تقول له غيابه في سطر. */
    AWAY,

    /** في نص الليل: ساكتة خالص، ومفيش تنبيهات. */
    QUIET
}

data class Presence(
    val state: PresenceState,
    val since: Long,
    val reason: String
)

/**
 * قواعد الحضور. الأرقام كلها بارامترات عشان تتظبط من غير ما تتكتب تاني.
 */
class PresenceRules(
    val quietStartMinute: Int = 2 * 60 + 30,    // ٠٢:٣٠ — فتحي بيسهر، فالسكوت بعد ما ينام
    val quietEndMinute: Int = 8 * 60 + 30,      // ٠٨:٣٠
    val presentWindowMs: Long = 2L * 60_000L,
    val readyWindowMs: Long = 15L * 60_000L,
    val awayWindowMs: Long = 24L * 60L * 60_000L,
    val quietIdleMs: Long = 10L * 60_000L
) {

    /** دقيقة اليوم لساعة معينة، بتوقيت الجهاز. */
    private fun minuteOfDay(now: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Int {
        val c = java.util.Calendar.getInstance(zone)
        c.timeInMillis = now
        return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
    }

    fun inQuietHours(now: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Boolean {
        val m = minuteOfDay(now, zone)
        return if (quietStartMinute <= quietEndMinute) {
            m >= quietStartMinute && m < quietEndMinute
        } else {
            m >= quietStartMinute || m < quietEndMinute   // بتعدي نص الليل
        }
    }

    /**
     * @param foreground التطبيق قدامه دلوقتي
     * @param lastActivityAt آخر مرة عمل حاجة (رسالة أو لمسة)
     */
    fun compute(
        now: Long,
        lastActivityAt: Long,
        foreground: Boolean,
        zone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Presence {
        val idle = (now - lastActivityAt).coerceAtLeast(0L)
        if (inQuietHours(now, zone) && idle >= quietIdleMs) {
            return Presence(PresenceState.QUIET, lastActivityAt, "نص الليل وسايبها")
        }
        if (foreground && idle <= presentWindowMs) {
            return Presence(PresenceState.PRESENT, lastActivityAt, "قدامها")
        }
        if (foreground) {
            return Presence(PresenceState.READY, lastActivityAt, "التطبيق مفتوح وسايبه")
        }
        return if (idle <= awayWindowMs) {
            Presence(PresenceState.AWAY, lastActivityAt, "برّه التطبيق")
        } else {
            Presence(PresenceState.AWAY, lastActivityAt, "غايب أكتر من يوم")
        }
    }

    /** هل تتكلم من نفسها في الحالة دي؟ السكوت في نص الليل وفي الغياب. */
    fun maySpeak(state: PresenceState): Boolean =
        state == PresenceState.PRESENT || state == PresenceState.READY
}

/**
 * إحساس بالوقت: الجزء من اليوم، وقد إيه عدّى، بكلام مصري طبيعي.
 */
object TimeSense {

    /** الجزء من اليوم بتوقيت الجهاز. */
    fun partOfDay(now: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
        val c = java.util.Calendar.getInstance(zone)
        c.timeInMillis = now
        return when (c.get(java.util.Calendar.HOUR_OF_DAY)) {
            in 4..10 -> "الصبح"
            in 11..14 -> "الضهر"
            in 15..17 -> "العصر"
            in 18..19 -> "المغرب"
            in 20..23 -> "بالليل"
            else -> "الفجر"
        }
    }

    /** عدّى إيه، بصيغة مصرية. */
    fun since(now: Long, then: Long): String {
        val ms = (now - then).coerceAtLeast(0L)
        val minutes = ms / 60_000L
        val hours = ms / 3_600_000L
        val days = ms / 86_400_000L
        return when {
            minutes < 1L -> "لسه"
            minutes < 60L -> "من " + unit(minutes.toInt(), "دقيقة", "دقيقتين", "دقايق")
            hours < 24L -> "من " + unit(hours.toInt(), "ساعة", "ساعتين", "ساعات")
            days == 1L -> "من امبارح"
            days < 30L -> "من " + unit(days.toInt(), "يوم", "يومين", "أيام")
            else -> "من " + unit((days / 30L).toInt(), "شهر", "شهرين", "شهور")
        }
    }

    private fun unit(n: Int, one: String, two: String, many: String): String = when {
        n == 1 -> one
        n == 2 -> two
        n in 3..10 -> "$n $many"
        else -> "$n $one"
    }

    /** سطر واحد عند الرجوع، من غير مبالغة ولا ادعاء إحساس. */
    fun returnLine(now: Long, lastSeenAt: Long, name: String = "فا"): String {
        val gap = (now - lastSeenAt).coerceAtLeast(0L)
        return when {
            gap < 30L * 60_000L -> "أهلاً يا $name."
            gap < 6L * 3_600_000L -> "أهلاً يا $name، " + partOfDay(now) + "."
            gap < 30L * 3_600_000L -> "بقالك " + since(now, lastSeenAt).removePrefix("من ") + " غايب يا $name."
            else -> "بقالك " + since(now, lastSeenAt).removePrefix("من ") + " غايب يا $name، " + partOfDay(now) + "."
        }
    }
}

/**
 * مكان تخزين آخر نشاط وآخر ظهور.
 *
 * **مش المفروض تتحفظ في مخزن الحقائق المشفّر**: الحضور حالة لحظية، ولو دخلت في نفس الملف
 * هتطلع في بلوك البرومبت كأنها حقيقة عن فتحي. المكان الطبيعي ليها DataStore (أو prefs) في `app/`.
 */
interface PresencePort {
    fun lastActivity(): Long?
    fun saveActivity(now: Long)
    fun lastSeen(): Long?
    fun saveSeen(now: Long)
}

/**
 * اللي التطبيق بينادي عليه: لمسة كل ما يعمل حاجة، وسؤال عن الحالة، وسطر واحد أول ما يرجع.
 */
class PresenceTracker(
    private val port: PresencePort,
    private val rules: PresenceRules = PresenceRules(),
    /** الاسم من identity.name في `app/`، والافتراضي اللي بيناديه بيه. */
    private val name: () -> String = { "فا" },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    /** كل رسالة أو لمسة. */
    fun touch(now: Long = clock()) {
        port.saveActivity(now)
    }

    fun state(foreground: Boolean, now: Long = clock()): Presence {
        val last = port.lastActivity() ?: now
        return rules.compute(now, last, foreground)
    }

    fun maySpeak(foreground: Boolean, now: Long = clock()): Boolean =
        rules.maySpeak(state(foreground, now).state)

    /**
     * أول ما يفتح: بترجّع سطر الرجوع لو الغياب يستاهل، وبتعلّم آخر ظهور.
     * بترجّع null لو لسه شايفها قريب — عشان ما تكررش نفس الترحيب كل مرة.
     */
    fun onOpen(now: Long = clock(), gapForLineMs: Long = 6L * 3_600_000L): String? {
        val seen = port.lastSeen()
        port.saveSeen(now)
        if (seen == null) return null
        return if (now - seen >= gapForLineMs) TimeSense.returnLine(now, seen, name()) else null
    }
}

/**
 * سطر واحد بيتحط في البرومبت: الحالة + جزء اليوم. من غير أي ادعاء إحساس، ومن غير أوامر
 * للموديل غير اللي محتاجها: يتكلم امتى ويسكت امتى.
 */
object PresenceLine {

    fun forPrompt(
        presence: Presence,
        now: Long,
        name: String = "فا",
        zone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): String {
        val part = TimeSense.partOfDay(now, zone)
        return when (presence.state) {
            PresenceState.PRESENT -> "دلوقتي $part، و$name قدامك. رد عادي."
            PresenceState.READY -> "دلوقتي $part، والشاشة مفتوحة و$name سايبها. رد قصير لو كلّمك."
            PresenceState.AWAY -> "دلوقتي $part، و$name برّه التطبيق. ما تبدأش كلام من نفسك."
            PresenceState.QUIET -> "دلوقتي $part، وساعات هدوء. ما تبدأش كلام ولا تنبيهات."
        }
    }
}
