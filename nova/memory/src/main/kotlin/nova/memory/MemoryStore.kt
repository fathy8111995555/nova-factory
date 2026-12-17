package nova.memory

/**
 * أنواع الذاكرة في `nova/`. المخزن الحقيقي بقى هنا، مش ملف في `app/` — لأن `app/` مش موديول
 * في البناء خالص (`settings.gradle.kts` بيحوّل `:app` لـ`nova-app`)، فأي حاجة جواه مش بتوصل
 * للـAPK.
 */
enum class Kind { PREFERENCE, TASK, LESSON }

/** مين قال الحقيقة: فتحي بنفسه (مؤكدة)، ولا الوكيل خمّنها (غير مؤكدة). */
enum class Source { USER, AGENT }

data class Entry(
    val id: Int,
    val kind: Kind,
    val text: String,
    val ts: Long,
    val confirmed: Boolean,
    val confirmedAt: Long = 0L
)

sealed interface AddResult {
    data class Ok(val id: Int) : AddResult
    data class Refused(val reason: String) : AddResult
}

sealed interface RememberResult {
    data class Ok(val id: Int, val key: String) : RememberResult
    data class Refused(val reason: String) : RememberResult
}

/** المفتاح اللي بيفتح التشفير. لو رجّع null، المخزن بيتقفل وما بيكتبش حاجة. */
/**
 * الاختمال والفتح: الواجهة اللي المخزن بيتعامل بيها مع التشفير.
 *
 * مش `ByteArray` عن قصد: مفتاح Android Keystore **مش قابل للاستخراج** (`getEncoded()` بيرجّع null)،
 * فمزوّد بيرجّع بايتات كان هيعدّي على JVM ويفشل على التليفون ويسكّت الذاكرة كلها. اللي بيتنقل بين
 * الطبقات هو البلوب المشفّر، والمفتاح بيفضل في مكانه.
 */
interface Sealer {
    /** بيختم النص، أو null لو مفيش مفتاح صالح. */
    fun seal(plain: ByteArray): ByteArray?

    /** بيفتح البلوب، أو null لو المفتاح مختلف أو البايتات متلعب فيها. */
    fun open(blob: ByteArray): ByteArray?

    /** هل فيه مفتاح يشتغل؟ الافتراضي أيوه، والمزوّد اللي ممكن يبقى فاضي بيقول لأ. */
    fun ready(): Boolean = true
}


/** إسقاط المزامنة (جدول facts). مش بيتكتب دلوقتي — الحقائق تفضل في المشفّر. */
interface FactProjection {
    fun upsert(key: String, value: String, updatedAt: Long)
    fun delete(key: String)
}

interface MemoryStore {
    fun remember(text: String, kind: Kind = Kind.PREFERENCE, source: Source = Source.USER): RememberResult
    fun recall(query: String, limit: Int = 6): List<Entry>
    fun forget(textOrKey: String): Boolean
    fun confirm(id: Int): Boolean
    fun promptBlock(maxChars: Int = 600): String
    fun all(): List<Entry>
    fun factKey(entry: Entry): String
    /** عدد اللي اتشال من الحقائق غير المؤكدة اللي عدّى عليها الوقت. */
    fun pruneUnconfirmed(now: Long): Int
}
