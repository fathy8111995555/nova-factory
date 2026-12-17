package com.nova.ui.model

import android.content.res.AssetManager
import com.nova.core.DiagLog
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The model ships inside the APK, and this class is how it gets out.
 *
 * First run copies `assets/model.gguf` into the app's own storage, so a phone with no network
 * answers on the first launch and nobody is asked to download half a gigabyte. The download below
 * is the last resort: it only runs for a build that shipped without the asset, and the screen asks
 * before it moves a byte. It resumes from a .part file, and nothing is loaded until the whole file
 * matches the digest pinned here.
 */
class ModelDownloader(private val dir: File) {

    fun installed(): File? = File(dir, NAME).takeIf { it.isFile && it.length() == BYTES }

    /**
     * Copies the model out of the APK. Returns the installed file, or null when this build carries
     * no asset - which is the only case the download is for.
     */
    fun installFromAssets(assets: AssetManager, onProgress: (Long) -> Unit = {}): File? {
        dir.mkdirs()
        val target = File(dir, NAME)
        installed()?.let { return it }
        val part = File(dir, "$NAME.part")
        part.delete()
        var lastReport = 0L
        val copied = runCatching {
            assets.open(ASSET).use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        done += read
                        if (done - lastReport >= 4L * 1024 * 1024) {
                            lastReport = done
                            onProgress(done)
                        }
                    }
                    done
                }
            }
        }.getOrElse { t ->
            DiagLog.error("model", "asset copy failed: " + (t.message ?: t.toString()))
            part.delete()
            return null
        }
        if (copied != BYTES) {
            DiagLog.error("model", "asset copy wrong size: $copied")
            part.delete()
            return null
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            DiagLog.error("model", "cannot move the asset copy into place")
            part.delete()
            return null
        }
        DiagLog.add("model", "installed from assets ${target.length()} bytes")
        return target
    }

    /**
     * Downloads to [NAME]. Returns null on success, or a message to show the user.
     *
     * [onProgress] is called with bytes so far and the expected total.
     */
    fun download(onProgress: (Long, Long) -> Unit): String? {
        dir.mkdirs()
        val target = File(dir, NAME)
        val part = File(dir, "$NAME.part")
        if (target.isFile && target.length() == BYTES && digestOf(target) == SHA256) return null
        if (target.isFile && target.length() == BYTES) target.delete()

        DiagLog.add("model", "download start, ${part.length()} of $BYTES bytes already on disk")
        var attempt = 0
        while (attempt < MAX_ATTEMPTS) {
            attempt++
            DiagLog.add("model", "attempt $attempt of $MAX_ATTEMPTS")
            val outcome = transfer(part, onProgress)
            if (outcome != null) {
                DiagLog.error("model", "download attempt $attempt: $outcome")
                if (outcome == OFFLINE) return outcome
                part.delete()
                continue
            }
            if (part.length() != BYTES) {
                DiagLog.error("model", "download incomplete: ${part.length()} of $BYTES")
                part.delete()
                continue
            }
            val digest = digestOf(part)
            if (digest != SHA256) {
                DiagLog.error("model", "digest mismatch: $digest")
                part.delete()
                continue
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                return "الملف اتنزّل بس مش قادر أحفظه. اتأكد من المساحة."
            }
            DiagLog.add("model", "installed ${target.length()} bytes, sha256 ok")
            return null
        }
        part.delete()
        return "التنزيل مكمّلش صح بعد $MAX_ATTEMPTS محاولات."
    }

    /** One HTTP transfer that appends to [part]. Returns null when the server delivered the rest. */
    private fun transfer(part: File, onProgress: (Long, Long) -> Unit): String? {
        val have = if (part.isFile) part.length() else 0L
        if (have >= BYTES) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(URL_TEXT).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("Accept-Encoding", "identity")
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                if (code in 400..499) return "السيرفر رفض التنزيل ($code)."
                return OFFLINE
            }
            val append = code == 206 && have > 0
            if (!append && have > 0) part.delete()
            val start = if (append) have else 0L
            var done = start
            var lastLogged = start
            onProgress(done, BYTES)
            connection.inputStream.use { input ->
                java.io.FileOutputStream(part, append).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    var lastReport = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        done += read
                        if (done - lastReport >= 1 shl 20) {
                            lastReport = done
                            onProgress(done, BYTES)
                            if (done / (16L * 1024 * 1024) > lastLogged / (16L * 1024 * 1024)) {
                                lastLogged = done
                                DiagLog.add("model", "downloaded $done of $BYTES")
                            }
                        }
                    }
                }
            }
            onProgress(done, BYTES)
            null
        } catch (t: Throwable) {
            DiagLog.error("model", "transfer failed: " + (t.message ?: t.toString()))
            OFFLINE
        } finally {
            connection?.disconnect()
        }
    }

    private fun digestOf(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val NAME = "nova-model.gguf"
        const val ASSET = "model.gguf"
        const val BYTES = 491_400_032L
        const val SHA256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db"
        const val URL_TEXT =
            "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"
        const val OFFLINE = "محتاج نت مرة واحدة عشان أنزّل الموديل"
        private const val MAX_ATTEMPTS = 3
    }
}
