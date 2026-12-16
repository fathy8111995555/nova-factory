package com.nova.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.concurrent.Executors

/**
 * The microphone is exercised for real, not described: a short clip is recorded, the file is
 * measured, and the recorder is released at once. The permission is asked for at this moment,
 * never at first open.
 */
class MicProbe(private val context: Context) {

    private val worker = Executors.newSingleThreadExecutor()

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun record(seconds: Int, done: (Int) -> Unit, failed: (String) -> Unit) {
        worker.execute {
            val out = File(context.cacheDir, "nova-mic-probe.m4a")
            var recorder: MediaRecorder? = null
            try {
                recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setOutputFile(out.absolutePath)
                recorder.prepare()
                recorder.start()
                Thread.sleep(seconds * 1000L)
                recorder.stop()
                val size = out.length()
                if (size <= 0L) failed("المايك سجّل ملف فاضي.") else done(seconds)
            } catch (t: Throwable) {
                failed("التسجيل فشل: ${t.javaClass.simpleName}")
            } finally {
                runCatching { recorder?.release() }
                runCatching { out.delete() }
            }
        }
    }

    fun close() {
        worker.shutdown()
    }
}
