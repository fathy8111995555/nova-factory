package nova.memory

import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * تشفير المخزن: AES-256-GCM بمفتاح من برّه (على الجهاز بييجي من Keystore).
 *
 * الفشل مقفول: أي حاجة غلط — مفتاح مختلف، بايتات متلعب فيها، صيغة مش معروفة — بترجع null،
 * والملف ما بيتمسحش ولا بيتبدّل.
 */
object MemoryCrypto {

    private const val MAGIC = "NVM1"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    fun encrypt(plain: ByteArray, key: ByteArray): ByteArray {
        require(key.size == 32) { "المفتاح لازم ٣٢ بايت" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val iv = c.iv
        val ct = c.doFinal(plain)
        val out = ByteArray(MAGIC.length + IV_LEN + ct.size)
        System.arraycopy(MAGIC.toByteArray(Charsets.US_ASCII), 0, out, 0, MAGIC.length)
        System.arraycopy(iv, 0, out, MAGIC.length, IV_LEN)
        System.arraycopy(ct, 0, out, MAGIC.length + IV_LEN, ct.size)
        return out
    }

    /** بيرجّع النص، أو null لو أي حاجة غلط. ما بيرميش استثناء. */
    fun decrypt(blob: ByteArray, key: ByteArray): ByteArray? {
        if (key.size != 32) return null
        if (blob.size <= MAGIC.length + IV_LEN) return null
        val magic = String(blob, 0, MAGIC.length, Charsets.US_ASCII)
        if (magic != MAGIC) return null
        return try {
            val iv = blob.copyOfRange(MAGIC.length, MAGIC.length + IV_LEN)
            val ct = blob.copyOfRange(MAGIC.length + IV_LEN, blob.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            c.doFinal(ct)
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * ختم بمفتاح خام ٣٢ بايت. ده اللي بيتستخدم في الاختبارات وعلى أي سطح مفيش فيه Keystore،
 * ونفس مسار [MemoryCrypto] بالحرف — مفيش خوارزمية تانية.
 */
class RawKeySealer(private val key: ByteArray?) : Sealer {

    override fun ready(): Boolean = key != null && key.size == 32

    override fun seal(plain: ByteArray): ByteArray? {
        val k = key ?: return null
        return if (k.size == 32) runCatching { MemoryCrypto.encrypt(plain, k) }.getOrNull() else null
    }

    override fun open(blob: ByteArray): ByteArray? {
        val k = key ?: return null
        return MemoryCrypto.decrypt(blob, k)
    }
}

/**
 * ملف المخزن. الكتابة بتبدأ في ملف مؤقت وبتتنقل في الآخر، عشان انقطاع في النص ما يسيبه
 * ملف نص-نص. القراءة بترجّع null لو الملف مش موجود.
 */
class MemoryFile(private val path: File) {

    fun exists(): Boolean = path.exists()

    fun read(): ByteArray? = try {
        if (path.exists()) path.readBytes() else null
    } catch (e: Exception) {
        null
    }

    fun write(bytes: ByteArray): Boolean {
        val dir = path.parentFile
        return try {
            if (dir != null && !dir.exists()) dir.mkdirs()
            val tmp = File(dir, path.name + ".tmp")
            tmp.writeBytes(bytes)
            if (path.exists() && !path.delete()) return false
            tmp.renameTo(path)
        } catch (e: Exception) {
            false
        }
    }

    fun delete(): Boolean = try { !path.exists() || path.delete() } catch (e: Exception) { false }
}
