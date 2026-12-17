package nova.presence

import nova.presence.*
import org.junit.Assert.assertEquals
import org.junit.Test

val CAIRO: java.util.TimeZone = java.util.TimeZone.getTimeZone("Africa/Cairo")

fun at(hour: Int, minute: Int = 0): Long {
    val c = java.util.Calendar.getInstance(CAIRO)
    c.set(2026, java.util.Calendar.DECEMBER, 17, hour, minute, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

var passed = 0
var failed = 0
fun check(name: String, ok: Boolean, detail: String = "") {
    if (ok) { passed++; println("PASS  $name") }
    else { failed++; println("FAIL  $name" + if (detail.isNotEmpty()) "  → $detail" else "") }
}
fun eq(name: String, expected: Any?, actual: Any?) = check(name, expected == actual, "expected=$expected actual=$actual")

fun presenceMain() {
    val rules = PresenceRules()

    // ---------- الحضور ----------
    val noon = at(14)
    eq("حضور: قدامها من ٣٠ ثانية",
        PresenceState.PRESENT, rules.compute(noon, noon - 30_000, true, CAIRO).state)
    eq("حضور: قدامها من ١٠ دقايق = جاهزة",
        PresenceState.READY, rules.compute(noon, noon - 10 * 60_000, true, CAIRO).state)
    eq("حضور: برّه التطبيق من ٣ ساعات = بعيدة",
        PresenceState.AWAY, rules.compute(noon, noon - 3 * 3_600_000, true.not(), CAIRO).state)
    eq("حضور: غايب ٣٠ ساعة = بعيدة",
        PresenceState.AWAY, rules.compute(noon, noon - 30 * 3_600_000, false, CAIRO).state)
    check("حضور: الغياب الطويل ليه سبب مختلف",
        rules.compute(noon, noon - 30 * 3_600_000, false, CAIRO).reason.contains("أكتر من يوم"))

    val night = at(4)
    eq("حضور: ساعات الهدوء وسايبها = ساكتة",
        PresenceState.QUIET, rules.compute(night, night - 30 * 60_000, false, CAIRO).state)
    eq("حضور: ساعات الهدوء بس لسه بيتكلم = حاضرة",
        PresenceState.PRESENT, rules.compute(night, night - 60_000, true, CAIRO).state)
    eq("حضور: ١ الفجر مش سكوت (فتحي بيسهر)",
        PresenceState.PRESENT, rules.compute(at(1), at(1) - 60_000, true, CAIRO).state)

    check("ساعات الهدوء: ٠٢:٢٩ مش جواها", !rules.inQuietHours(at(2, 29), CAIRO))
    check("ساعات الهدوء: ٠٢:٣٠ جواها", rules.inQuietHours(at(2, 30), CAIRO))
    check("ساعات الهدوء: ٠٤:٠٠ جواها", rules.inQuietHours(at(4), CAIRO))
    check("ساعات الهدوء: ٠٨:٣٠ خلصت", !rules.inQuietHours(at(8, 30), CAIRO))
    check("ساعات الهدوء: ٢٣:٠٠ مش جواها", !rules.inQuietHours(at(23), CAIRO))

    check("الكلام: حاضرة بتتكلم", rules.maySpeak(PresenceState.PRESENT))
    check("الكلام: جاهزة بتتكلم", rules.maySpeak(PresenceState.READY))
    check("الكلام: بعيدة ما بتتكلمش", !rules.maySpeak(PresenceState.AWAY))
    check("الكلام: ساكتة في نص الليل", !rules.maySpeak(PresenceState.QUIET))

    // ---------- إحساس بالوقت ----------
    eq("وقت: ٨ الصبح", "الصبح", TimeSense.partOfDay(at(8), CAIRO))
    eq("وقت: ١ الظهر", "الضهر", TimeSense.partOfDay(at(13), CAIRO))
    eq("وقت: ٤ العصر", "العصر", TimeSense.partOfDay(at(16), CAIRO))
    eq("وقت: ٧ المغرب", "المغرب", TimeSense.partOfDay(at(18, 30), CAIRO))
    eq("وقت: ١٠ بالليل", "بالليل", TimeSense.partOfDay(at(21), CAIRO))
    eq("وقت: ٣ الفجر", "الفجر", TimeSense.partOfDay(at(3), CAIRO))

    val t = at(14)
    eq("عدّى: ٣٠ ثانية", "لسه", TimeSense.since(t, t - 30_000))
    eq("عدّى: دقيقة", "من دقيقة", TimeSense.since(t, t - 60_000))
    eq("عدّى: دقيقتين", "من دقيقتين", TimeSense.since(t, t - 2 * 60_000))
    eq("عدّى: ٥ دقايق", "من 5 دقايق", TimeSense.since(t, t - 5 * 60_000))
    eq("عدّى: ١٥ دقيقة", "من 15 دقيقة", TimeSense.since(t, t - 15 * 60_000))
    eq("عدّى: ساعتين", "من ساعتين", TimeSense.since(t, t - 2 * 3_600_000))
    eq("عدّى: ٥ ساعات", "من 5 ساعات", TimeSense.since(t, t - 5 * 3_600_000))
    eq("عدّى: امبارح", "من امبارح", TimeSense.since(t, t - 26 * 3_600_000))
    eq("عدّى: ٣ أيام", "من 3 أيام", TimeSense.since(t, t - 3 * 86_400_000))
    eq("عدّى: شهر", "من شهر", TimeSense.since(t, t - 40L * 86_400_000))

    check("رجوع: ١٠ دقايق", TimeSense.returnLine(t, t - 10 * 60_000).contains("فا"), TimeSense.returnLine(t, t - 10 * 60_000))
    check("رجوع: ساعتين فيه جزء اليوم",
        TimeSense.returnLine(t, t - 2 * 3_600_000).contains("الضهر"), TimeSense.returnLine(t, t - 2 * 3_600_000))
    check("رجوع: ١٠ ساعات بيقول غياب",
        TimeSense.returnLine(t, t - 10 * 3_600_000).contains("غايب"), TimeSense.returnLine(t, t - 10 * 3_600_000))
    check("رجوع: ٣ أيام فيه غياب وجزء اليوم",
        TimeSense.returnLine(t, t - 3 * 86_400_000).let { it.contains("غايب") && it.contains("أيام") && it.contains("الضهر") },
        TimeSense.returnLine(t, t - 3 * 86_400_000))

    println()
    println("الحضور والوقت: $passed نجحت، $failed فشلت")
}

/** منفذ في الذاكرة لاختبار المتتبع. */
class MemPresence : PresencePort {
    var act: Long? = null
    var seen: Long? = null
    override fun lastActivity() = act
    override fun saveActivity(now: Long) { act = now }
    override fun lastSeen() = seen
    override fun saveSeen(now: Long) { seen = now }
}

fun trackerTests() {
    val mem = MemPresence()
    var now = at(14)
    val tr = PresenceTracker(mem) { now }

    tr.touch()
    eq("متتبع: اللمسة اتسجلت", now, mem.act)
    eq("متتبع: قدامها بعد لمسة", PresenceState.PRESENT, tr.state(true).state)
    now += 10 * 60_000
    eq("متتبع: بعد ١٠ دقايق جاهزة", PresenceState.READY, tr.state(true).state)
    now += 5 * 3_600_000
    eq("متتبع: برّه التطبيق بعيدة", PresenceState.AWAY, tr.state(false).state)
    check("متتبع: بعيدة ما تتكلمش من نفسها", !tr.maySpeak(false))

    val mem2 = MemPresence()
    var t2 = at(14)
    val tr2 = PresenceTracker(mem2) { t2 }
    eq("متتبع: أول فتح مفيش سطر", null, tr2.onOpen())
    t2 += 3_600_000
    eq("متتبع: غياب ساعة مش «طويل» فمفيش سطر", null, tr2.onOpen())
    t2 += 10 * 3_600_000
    val line = tr2.onOpen()
    check("متتبع: رجع بعد ١٠ ساعات ففيه سطر", line != null && line.contains("غايب"), "$line")
    eq("متتبع: الفتح التاني على طول مفيش سطر", null, tr2.onOpen())
}

/** The presence rules as one JUnit test: the checks are the same ones, the failure is an assertion. */
class PresenceTest {
    @Test
    fun thePresenceRulesHold() {
    presenceMain()
    trackerTests()
    promptLineTests()
    println()
    println("الإجمالي: $passed نجحت، $failed فشلت")
    assertEquals("$failed of ${passed + failed} checks failed", 0, failed)
}

fun promptLineTests() {
    val t = at(14)
    val present = Presence(PresenceState.PRESENT, t, "قدامها")
    val ready = Presence(PresenceState.READY, t, "سايبها")
    val away = Presence(PresenceState.AWAY, t, "برّه")
    val quiet = Presence(PresenceState.QUIET, at(4), "نص الليل")

    val lp = PresenceLine.forPrompt(present, t)
    val lr = PresenceLine.forPrompt(ready, t)
    val la = PresenceLine.forPrompt(away, t)
    val lq = PresenceLine.forPrompt(quiet, at(4))

    check("سطر: حاضرة فيه جزء اليوم والاسم", lp.contains("الضهر") && lp.contains("فا"), lp)
    check("سطر: جاهزة بيقول رد قصير", lr.contains("قصير"), lr)
    check("سطر: بعيدة بيقول ما تبدأش", la.contains("ما تبدأش"), la)
    check("سطر: ساكتة بيقول ما تبدأش ولا تنبيهات", lq.contains("ما تبدأش") && lq.contains("تنبيهات"), lq)
    check("سطر: كله سطر واحد ومحدود", listOf(lp, lr, la, lq).all { !it.contains("\n") && it.length <= 120 },
        "${listOf(lp, lr, la, lq).map { it.length }}")
    check("سطر: الاسم بيتغير", PresenceLine.forPrompt(present, t, name = "فتحي").contains("فتحي"))
}
}
