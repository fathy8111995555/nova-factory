package com.nova.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import nova.memory.Sealer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The memory's key, held by the Android Keystore: the key itself never leaves it.
 *
 * This is why the store takes a [Sealer] and not key bytes. A Keystore key cannot be exported
 * (`getEncoded()` returns null by design), so a provider that handed bytes back would pass every
 * JVM test, return null on the phone, and the store (which fails closed) would refuse every write:
 * a memory that is off, silently.
 *
 * Fail closed: no key, a key that will not generate, a blob from another key, a tampered blob - all
 * of them are null, and the store then refuses to write instead of falling back to plain text.
 */
class KeystoreSealer(private val alias: String = DEFAULT_ALIAS) : Sealer {

    override fun ready(): Boolean = secret() != null

    override fun seal(plain: ByteArray): ByteArray? = try {
        val key = secret() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv ?: return null
        val body = cipher.doFinal(plain)
        ByteArray(MAGIC.size + 1 + iv.size + body.size).also { out ->
            MAGIC.copyInto(out, 0)
            out[MAGIC.size] = iv.size.toByte()
            iv.copyInto(out, MAGIC.size + 1)
            body.copyInto(out, MAGIC.size + 1 + iv.size)
        }
    } catch (t: Throwable) {
        null
    }

    override fun open(blob: ByteArray): ByteArray? = try {
        val key = secret() ?: return null
        if (blob.size <= MAGIC.size + 1) return null
        if (!blob.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return null
        val ivLength = blob[MAGIC.size].toInt() and 0xFF
        if (ivLength <= 0 || blob.size <= MAGIC.size + 1 + ivLength) return null
        val iv = blob.copyOfRange(MAGIC.size + 1, MAGIC.size + 1 + ivLength)
        val body = blob.copyOfRange(MAGIC.size + 1 + ivLength, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(body)
    } catch (t: Throwable) {
        null
    }

    /** The key, created on first use. Null means there is no key and none could be made. */
    private fun secret(): SecretKey? = try {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey) ?: create()
    } catch (t: Throwable) {
        null
    }

    private fun create(): SecretKey? = try {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        generator.generateKey()
    } catch (t: Throwable) {
        null
    }

    companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DEFAULT_ALIAS = "nova-memory"
        private const val TAG_BITS = 128
        private val MAGIC = "NKM1".toByteArray(Charsets.US_ASCII)
    }
}
