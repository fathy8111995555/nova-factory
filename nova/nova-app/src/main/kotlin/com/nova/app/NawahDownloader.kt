package com.nova.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.nova.agent.asr.AsrFiles
import com.nova.ui.asr.AsrInstall
import com.nova.ui.asr.NawahDownload
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The only part of the install that talks to the network.
 *
 * [fetcher] streams one pinned file into the `.part` path the install verifies, so a dropped
 * connection leaves nothing that looks installed. [start] runs the whole plan on a daemon thread
 * and reports through the caller's UI thread, and the lambda it returns stops the download between
 * progress reports.
 */
object NawahDownloader {

    /** True when the phone is on mobile data right now, or on no network at all. */
    fun metered(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** One pinned file, straight from the Hub at the pinned revision. */
    fun fetcher(): AsrInstall.AsrFetcher = AsrInstall.AsrFetcher { pin, target, onProgress ->
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(AsrFiles.url(pin)).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = conn.responseCode
            if (code !in 200..299) return@AsrFetcher "السيرفر رد بـ$code على ${pin.name}."
            val length = conn.contentLengthLong
            var soFar = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        soFar += n
                        onProgress(soFar, if (length > 0L) length else pin.bytes)
                    }
                }
            }
            if (target.length() != pin.bytes) {
                target.delete()
                return@AsrFetcher "حجم ${pin.name} ناقص: ${target.length()} من ${pin.bytes} بايت."
            }
            null
        } catch (e: Exception) {
            target.delete()
            "التنزيل وقف على ${pin.name}: ${e.message ?: e::class.java.simpleName}"
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Runs [AsrInstall.install] off the main thread. [post] is called on the UI thread through
     * [onUi]. Returns the cancel: it stops the file in flight, keeps what already matched, and the
     * next start resumes.
     */
    fun start(
        context: Context,
        post: (NawahDownload) -> Unit,
        onUi: (Runnable) -> Unit,
    ): () -> Unit {
        val app = context.applicationContext
        val cancel = AtomicBoolean(false)
        Thread {
            val dir = AsrOnDevice.dir(app)
            val plan = AsrInstall.plan(dir)
            if (plan.ready) {
                onUi(Runnable { post(NawahDownload.Done) })
                return@Thread
            }
            onUi(Runnable { post(NawahDownload.Running(0L, plan.bytes)) })
            val error = AsrInstall.install(
                plan = plan,
                dir = dir,
                fetcher = fetcher(),
                onProgress = { done, total -> onUi(Runnable { post(NawahDownload.Running(done, total)) }) },
                cancelled = { cancel.get() },
            )
            onUi(Runnable {
                post(
                    when {
                        error == null -> NawahDownload.Done
                        error == AsrInstall.CANCELLED -> NawahDownload.Idle
                        else -> NawahDownload.Failed(error)
                    },
                )
            })
        }.apply {
            isDaemon = true
            name = "nawah-download"
        }.start()
        return { cancel.set(true) }
    }
}
