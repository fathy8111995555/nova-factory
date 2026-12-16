package com.nova.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.nova.ui.access.MicFailure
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
    fun record(seconds: Int, done: (Int) -> Unit, failed: (MicFailure) -> Unit) {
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
                if (size <= 0L) failed(MicFailure.EMPTY) else done(seconds)
            } catch (t: Throwable) {
                /* The class name belongs in the log, never on the page. */
                Log.e(TAG, "mic probe failed", t)
                failed(MicFailure.UNKNOWN)
            } finally {
                runCatching { recorder?.release() }
                runCatching { out.delete() }
            }
        }
    }

    fun close() {
        worker.shutdown()
    }

    private companion object {
        const val TAG = "NovaMic"
    }
}
