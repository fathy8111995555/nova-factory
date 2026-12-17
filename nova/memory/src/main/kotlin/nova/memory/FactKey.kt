package nova.memory

import java.security.MessageDigest
import java.util.Locale

/**
 * اشتقاق مفتاح ثابت للحقيقة.
 *
 * نفس الحقيقة لازم تطلع نفس المفتاح مهما كتبها فتحي: بتشكيل، بتطويل، بهمزة على
 * ألف أو تحتها أو مدّة، بتاء مربوطة أو هاء، بمسافات زيادة، أو بحروف إنجليزي كبيرة.
 * عشان كده المفتاح = sha256(kind + "|" + النص المطبّع).
 */
object FactKey {

    private val DIACRITICS = Regex("[\\u0610-\\u061a\\u064b-\\u065f\\u0670\\u06d6-\\u06ed]")
    private val TATWEEL = "\u0640"
    private val SPACES = Regex("\\s+")

    /** تطبيع النص: نفس ترتيب القواعد اللي اتعملت في الشغل القديم ونجح. */
    fun normalize(text: String): String {
        var s = text.trim()
        if (s.isEmpty()) return ""
        s = s.replace(TATWEEL, "")
        s = DIACRITICS.replace(s, "")
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
        s = s.replace('ى', 'ي')
        s = s.replace('ة', 'ه')
        s = s.lowercase(Locale.ROOT)
        s = SPACES.replace(s, " ").trim()
        // شيل «ال» من أول كل كلمة، عشان «القهوة» و«قهوة» يبقوا نفس الحقيقة.
        s = s.split(' ').joinToString(" ") { tok ->
            if (tok.length > 3 && tok.startsWith("ال")) tok.substring(2) else tok
        }
        return s
    }

    /** المفتاح المشتق. ثابت، سداسي، ٦٤ حرف. */
    fun of(entry: Entry): String = of(entry.kind, entry.text)

    fun of(kind: Kind, text: String): String = of(kind.name, text)

    fun of(kind: String, text: String): String {
        val payload = kind.trim().lowercase(Locale.ROOT) + "|" + normalize(text)
        val d = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    /** توكنز البحث: تطبيع + تقسيم + شيل الأقصر من حرفين. */
    fun tokens(text: String): List<String> {
        val n = normalize(text)
        if (n.isEmpty()) return emptyList()
        return n.split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.length >= 2 }
            .distinct()
    }
}
