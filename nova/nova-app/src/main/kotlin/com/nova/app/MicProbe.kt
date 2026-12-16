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
 *
 * The three failures are different things and are reported as different things: the recorder not
 * starting (busy microphone, missing device), a file with nothing in it, and the recording stopping
 * halfway. Only the log sees the exception's class name; the page shows Arabic.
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
                val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
                recorder = rec
                try {
                    rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                    rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    rec.setOutputFile(out.absolutePath)
                    rec.prepare()
                    rec.start()
                } catch (t: Throwable) {
                    /* Nothing was recorded: the microphone is busy, absent, or refused at the moment
                       it was opened. This is a different answer from a recording that stopped. */
                    Log.e(TAG, "mic probe could not start", t)
                    failed(MicFailure.START)
                    return@execute
                }
                Thread.sleep(seconds * 1000L)
                rec.stop()
                val size = out.length()
                if (size <= 0L) failed(MicFailure.EMPTY) else done(seconds)
            } catch (t: Throwable) {
                /* The class name belongs in the log, never on the page. */
                Log.e(TAG, "mic probe failed while recording", t)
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
