package com.nova.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Where the provider keys live: encrypted with a key the Android Keystore holds.
 *
 * A plain preferences file is readable by anything that gets the app's data - a backup, a rooted
 * phone, a debug build - so an API key does not belong there. The encryption key itself never leaves
 * the Keystore.
 *
 * Builds before this one wrote the keys into the plain file. [open] moves them once and deletes the
 * originals, so an upgrade keeps working and does not leave a copy behind.
 */
internal object Secrets {

    private const val FILE = "nova_secrets"

    fun open(context: Context, plain: SharedPreferences): SharedPreferences {
        val master = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val secure = EncryptedSharedPreferences.create(
            context,
            FILE,
            master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        migrate(plain, secure)
        return secure
    }

    /** One-time move of anything key-shaped out of the plain file, then remove it there. */
    private fun migrate(plain: SharedPreferences, secure: SharedPreferences) {
        val moved = plain.all.filterKeys { it.startsWith("key_") || it == "api_key" }
        if (moved.isEmpty()) return
        val editor = secure.edit()
        moved.forEach { (name, value) ->
            val target = if (name == "api_key") "key_gemini" else name
            if (value is String && secure.getString(target, null).isNullOrEmpty()) editor.putString(target, value)
        }
        editor.apply()
        val cleaner = plain.edit()
        moved.keys.forEach { cleaner.remove(it) }
        cleaner.apply()
    }
}
