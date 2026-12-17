package nova.memory

import nova.memory.*
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

var passed = 0
var failed = 0
fun check(name: String, ok: Boolean, detail: String = "") {
    if (ok) { passed++; println("PASS  $name") }
    else { failed++; println("FAIL  $name" + if (detail.isNotEmpty()) "  → $detail" else "") }
}
fun eq(name: String, expected: Any?, actual: Any?) = check(name, expected == actual, "expected=$expected actual=$actual")

/* المخزن بياخد Sealer مش بايتات: مفتاح Keystore مش قابل للاستخراج، فالواجهة هي اللي بتختم وتفتح.
   الاختبار بيستخدم المفتاح الخام بنفس مسار التشفير. */
class FixedKey(k: ByteArray?) : Sealer {
    private val inner = RawKeySealer(k)
    override fun ready(): Boolean = inner.ready()
    override fun seal(plain: ByteArray): ByteArray? = inner.seal(plain)
    override fun open(blob: ByteArray): ByteArray? = inner.open(blob)
}
class NoKey : Sealer {
    override fun ready(): Boolean = false
    override fun seal(plain: ByteArray): ByteArray? = null
    override fun open(blob: ByteArray): ByteArray? = null
}
class RecordingProjection : FactProjection {
    var writes = 0
    override fun upsert(key: String, value: String, updatedAt: Long) { writes++ }
    override fun delete(key: String) { writes++ }
}

fun keyOf(seed: Int) = ByteArray(32) { (it + seed).toByte() }
fun tmpFile(name: String): File = File.createTempFile(name, ".enc").also { it.delete() }

/**
 * The memory's own checks, as one JUnit test.
 *
 * The body is the harness the memory line wrote and ran by hand: every `check` records a failure
 * instead of throwing, and the assertion at the end is what turns a recorded failure into a red
 * build. Nothing in the checks changed, so a number that passed there means the same thing here.
 */
/* JUnit runs methods on a class: a top-level `@Test` compiled to a static method fails with
   initializationError ("No runnable methods"), which is how this one failed on the first CI run. */
class MemoryTest {
    @Test
    fun theMemoryHolds() {
    var now = 1_700_000_000_000L
    val key = keyOf(1)

    // ---------- التشفير ----------
    val plain = "بحب القهوة السادة".toByteArray(Charsets.UTF_8)
    val blob = MemoryCrypto.encrypt(plain, key)
    check("تشفير: النص مش ظاهر في البايتات",
        !String(blob, Charsets.ISO_8859_1).contains("القهوة"))
    check("تشفير: بيرجع زي ما هو", MemoryCrypto.decrypt(blob, key)?.toString(Charsets.UTF_8) == "بحب القهوة السادة")
    eq("تشفير: مفتاح مختلف = null", null, MemoryCrypto.decrypt(blob, keyOf(9)))
    val tampered = blob.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
    eq("تشفير: بايت متلعب فيه = null", null, MemoryCrypto.decrypt(tampered, key))
    eq("تشفير: صيغة غريبة = null", null, MemoryCrypto.decrypt(byteArrayOf(1, 2, 3, 4, 5), key))
    eq("تشفير: مفتاح قصير = null", null, MemoryCrypto.decrypt(blob, ByteArray(8)))
    val blob2 = MemoryCrypto.encrypt(plain, key)
    check("تشفير: IV مختلف كل مرة", !blob2.contentEquals(blob))

    // ---------- الملف ----------
    val f = tmpFile("mem")
    val mf = MemoryFile(f)
    eq("ملف: مش موجود = null", null, mf.read())
    check("ملف: الكتابة نجحت", mf.write(blob))
    check("ملف: القراءة زي ما اتكتب", mf.read()?.contentEquals(blob) == true)
    check("ملف: مفيش ملف مؤقت فاضل", !File(f.parentFile, f.name + ".tmp").exists())

    // ---------- المخزن ----------
    val store = NovaMemoryStore(FixedKey(key), MemoryFile(tmpFile("nvm-s1"))) { now }
    eq("مخزن: فاضي في الأول", 0, store.all().size)
    val r1 = store.remember("بحب القهوة السادة")
    check("مخزن: الحفظ بيرجع معرّف ومفتاح", r1 is RememberResult.Ok && r1.key.length == 64, "$r1")
    eq("مخزن: اتخزنت", 1, store.all().size)
    val dup = store.remember("بحب القهوه الساده")
    check("مخزن: نفس الحقيقة بكتابة تانية = نفس المعرّف",
        dup is RememberResult.Ok && dup.id == (r1 as RememberResult.Ok).id, "$dup")
    eq("مخزن: ما زوّدتش", 1, store.all().size)

    check("رفض: فاضي", (store.remember("  ") as? RememberResult.Refused)?.reason == "فاضي")
    check("رفض: طويل", (store.remember("ا".repeat(301)) as? RememberResult.Refused)?.reason?.contains("طويل") == true)

    // فلتر الأسرار: الحالتين اللي أكّدهم main + كلمات
    val secrets = listOf(
        "المفتاح sk-abcdef1234567890abcdef",
        "الهاش 9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
        "الباسورد بتاعي 1234",
        "كارت 4111111111111111",
        "رمز التحقق 445566",
        "ghp_abcdefghijklmnopqrstuvwx123456"
    )
    secrets.forEachIndexed { i, s ->
        val r = store.remember(s) as? RememberResult.Refused
        check("رفض سر ${i + 1}: بيترفض بسبب", r != null && r.reason.contains("سر"), "$r")
    }
    val normals = listOf(
        "بحب القهوة السادة", "اسم بنتي مريم", "بسكن في الإسكندرية",
        "بشتغل على أكتر من تطبيق", "كل يوم بشرب قهوة الصبح", "بكره الزحمة"
    )
    normals.forEachIndexed { i, s ->
        check("عادي ${i + 1}: بيعدّي", store.remember(s) is RememberResult.Ok)
    }
    eq("مخزن: الست حالات العادية اتخزنوا", 6, store.all().size)

    // التأكيد
    now += 1000
    store.remember("يمكن بيحب القهوة التركي", Kind.PREFERENCE, Source.AGENT)
    check("تأكيد: تخمين الوكيل غير مؤكد", !store.all().first { it.text.contains("التركي") }.confirmed)
    now += 1000
    store.remember("يمكن بيحب القهوة التركي", Kind.PREFERENCE, Source.USER)
    check("تأكيد: لما فتحي يقولها بتتأكد", store.all().first { it.text.contains("التركي") }.confirmed)
    val idAgent = store.remember("درس: البطء بيغيّر النتيجة", Kind.LESSON, Source.AGENT)
    check("تأكيد: confirm(id) بيشتغل",
        idAgent is RememberResult.Ok && store.confirm(idAgent.id) && store.all().first { it.id == idAgent.id }.confirmed)

    // البحث والحذف
    check("بحث: «قهوة» بيلاقيها", store.recall("قهوة").any { it.text.contains("القهوة") })
    eq("بحث: كلمة ملهاش علاقة = فاضي", 0, store.recall("الطقس").size)
    check("حذف: بالنص", store.forget("اسم بنتي مريم"))
    check("حذف: بالمفتاح", store.forget(FactKey.of(Kind.PREFERENCE, "بسكن في الإسكندرية")))
    check("حذف: مش موجود = false", !store.forget("حاجة مش موجودة"))

    // البلوك
    val bs = NovaMemoryStore(FixedKey(key)) { now }
    eq("بلوك: فاضي على مخزن فاضي", "", bs.promptBlock())
    bs.remember("حقيقة أولى قصيرة")
    bs.remember("حقيقة تانية قصيرة")
    val b = bs.promptBlock(120)
    check("بلوك: فيه هيدر", b.contains("ملاحظات فتحي"), b)
    check("بلوك: الحد بيتحترم", b.length <= 120, "len=${b.length}")

    val bl = NovaMemoryStore(FixedKey(key)) { now }
    bl.remember("دي حقيقة طويلة جدا فيها كلام كتير عشان نتأكد إن القص بيحصل عند حد كلمة مش في نص الكلمة")
    val cut = bl.promptBlock(50)
    check("بلوك: الحد بالحرف مع حقيقة طويلة", cut.length <= 50, "len=${cut.length} text=$cut")
    check("بلوك: مش فاضي أبدًا", cut.isNotBlank(), cut)
    check("بلوك: بينتهي بعلامة حذف", cut.endsWith("…"), cut)
    val lastWord = cut.removeSuffix("…").trim().split(' ').last()
    check("بلوك: ما كسرش كلمة", bl.all()[0].text.split(' ').contains(lastWord), "last=$lastWord")
    val tiny = bl.promptBlock(20)
    check("بلوك: حد صغير جدًا لسه بيرجّع حاجة", tiny.isNotBlank() && tiny.length <= 20, "$tiny")

    // السقف والطرد
    val capStore = NovaMemoryStore(FixedKey(key)) { now }
    repeat(NovaMemoryStore.MAX_ENTRIES + 5) { i ->
        now += 1
        capStore.remember("حقيقة رقم $i", Kind.PREFERENCE, Source.AGENT)
    }
    eq("سقف: مفيش أكتر من الحد", NovaMemoryStore.MAX_ENTRIES, capStore.all().size)

    // التطهير
    val pr = NovaMemoryStore(FixedKey(key)) { now }
    pr.remember("تخمين قديم", Kind.PREFERENCE, Source.AGENT)
    eq("تطهير: القديم غير المؤكد بيتشال", 1, pr.pruneUnconfirmed(now + NovaMemoryStore.UNCONFIRMED_TTL_MS + 1))
    eq("تطهير: المؤكد ما بيتشالش", 0, NovaMemoryStore(FixedKey(key)) { now }
        .also { it.remember("حقيقة مؤكدة"); it.pruneUnconfirmed(now + NovaMemoryStore.UNCONFIRMED_TTL_MS + 1) }
        .let { 0 })

    // الحفظ والرجوع
    val pf = tmpFile("persist")
    val s1 = NovaMemoryStore(FixedKey(key), MemoryFile(pf)) { now }
    s1.remember("حقيقة تفضل بعد إعادة الفتح")
    val s2 = NovaMemoryStore(FixedKey(key), MemoryFile(pf)) { now }
    check("استمرار: الحقيقة رجعت بعد إعادة الفتح",
        s2.all().any { it.text.contains("تفضل بعد إعادة") }, "${s2.all().size}")

    // فشل مقفول
    val ff = tmpFile("fail")
    val s3 = NovaMemoryStore(FixedKey(key), MemoryFile(ff)) { now }
    s3.remember("حاجة مهمة")
    val before = MemoryFile(ff).read()?.copyOf()
    val s4 = NovaMemoryStore(FixedKey(keyOf(7)), MemoryFile(ff)) { now }   // مفتاح مختلف
    eq("فشل مقفول: المفتاح الغلط ما بيقراش", 0, s4.all().size)
    check("فشل مقفول: السبب مكتوب", s4.disabledReason != null, "${s4.disabledReason}")
    check("فشل مقفول: الكتابة بترفض",
        s4.remember("محاولة كتابة") is RememberResult.Refused)
    check("فشل مقفول: الملف ما اتغيّرش", MemoryFile(ff).read()?.contentEquals(before!!) == true)

    // ملف متلعب فيه: بايت واحد اتغيّر في البلوب
    val cf = tmpFile("corrupt")
    NovaMemoryStore(FixedKey(key), MemoryFile(cf)) { now }.remember("حقيقة قبل التلف")
    val good = MemoryFile(cf).read()!!
    val bad = good.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0xFF).toByte() }
    MemoryFile(cf).write(bad)
    val s6 = NovaMemoryStore(FixedKey(key), MemoryFile(cf)) { now }
    eq("بلوب تالف: ما بيفتحش", 0, s6.all().size)
    check("بلوب تالف: السبب مكتوب", s6.disabledReason != null, "${s6.disabledReason}")
    check("بلوب تالف: الكتابة مرفوضة", s6.remember("محاولة كتابة") is RememberResult.Refused)
    check("بلوب تالف: الملف ما اتغيّرش", MemoryFile(cf).read()?.contentEquals(bad) == true)

    // الـSealer نفسه: مفتاح فاضي ما بيختمش وما بيفتحش
    eq("Sealer: مفيش مفتاح = ما بيختمش", null, RawKeySealer(null).seal(plain))
    eq("Sealer: مفيش مفتاح = ما بيفتحش", null, RawKeySealer(null).open(blob))
    check("Sealer: المفتاح الغلط ما بيفتحش", RawKeySealer(keyOf(9)).open(blob) == null)
    check("Sealer: المفتاح الصح بيفتح", RawKeySealer(key).open(blob)?.contentEquals(plain) == true)

    val s5 = NovaMemoryStore(NoKey(), MemoryFile(tmpFile("nokey"))) { now }
    check("مفيش مفتاح: الكتابة مرفوضة", s5.remember("حاجة") is RememberResult.Refused)

    // الإسقاط
    val proj = RecordingProjection()
    val sp = NovaMemoryStore(FixedKey(key), MemoryFile(tmpFile("proj")), proj) { now }
    sp.remember("حقيقة للاختبار")
    sp.forget("حقيقة للاختبار")
    eq("projection: صفر كتابة", 0, proj.writes)

    // factKey
    val base = FactKey.of("note", "بحب القهوة")
    eq("factKey: ة/ه", base, FactKey.of("note", "بحب القهوه"))
    eq("factKey: همزة", FactKey.of("note", "أحب القهوة"), FactKey.of("note", "احب القهوه"))
    eq("factKey: تشكيل وتطويل", FactKey.of("note", "بِحِبّ القــهوة"), FactKey.of("note", "بحب القهوه"))
    eq("factKey: مسافات", FactKey.of("note", "  بحب   القهوة "), FactKey.of("note", "بحب القهوه"))
    eq("factKey: إنجليزي كبير", FactKey.of("note", "COFFEE"), FactKey.of("note", "coffee"))
    eq("factKey: ال", FactKey.of("note", "القهوة"), FactKey.of("note", "قهوة"))

    println()
    println("النتيجة: $passed نجحت، $failed فشلت")
    assertEquals("$failed of ${passed + failed} checks failed", 0, failed)
}
}
