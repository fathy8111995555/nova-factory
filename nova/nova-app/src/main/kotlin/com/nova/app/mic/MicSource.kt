package com.nova.app.mic

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.nova.agent.FrameSource
import com.nova.agent.MicFormat
import kotlin.concurrent.thread

/**
 * The phone's microphone, as 20 ms frames of 16 kHz mono 16-bit.
 *
 * The raw source is used, not the voice-recognition one: the turn rule measures energy, and the
 * processed source has already been through noise suppression and gain, which is exactly the signal
 * the rule would then be measuring instead of the room.
 *
 * Every frame handed on is a whole frame. A short read is dropped rather than padded, because a
 * padded frame is a frame of silence the person did not make.
 */
class MicSource(private val context: Context) : FrameSource {

    @Volatile
    private var running = false
    private var worker: Thread? = null
    private var record: AudioRecord? = null

    @SuppressLint("MissingPermission")
    override fun start(onFrame: (ShortArray) -> Unit, onError: (String) -> Unit) {
        if (running) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onError("محتاج إذن الميكروفون عشان أسمعك.")
            return
        }
        val minimum = AudioRecord.getMinBufferSize(
            MicFormat.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimum <= 0) {
            onError("الميكروفون مش متاح على الجهاز ده.")
            return
        }
        val opened = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                MicFormat.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, MicFormat.FRAME_SAMPLES * 2 * 8),
            )
        } catch (t: Throwable) {
            onError("مش قادر أفتح الميكروفون. يمكن حد تاني شغّاله.")
            return
        }
        if (opened.state != AudioRecord.STATE_INITIALIZED) {
            opened.release()
            onError("الميكروفون مش مستعد. جرّب تاني.")
            return
        }
        record = opened
        running = true
        try {
            opened.startRecording()
        } catch (t: Throwable) {
            running = false
            opened.release()
            record = null
            onError("مش قادر أبدأ التسجيل من الميكروفون.")
            return
        }
        worker = thread(name = "nova-mic", isDaemon = true) {
            val frame = ShortArray(MicFormat.FRAME_SAMPLES)
            var filled = 0
            while (running) {
                val read = try {
                    opened.read(frame, filled, frame.size - filled)
                } catch (t: Throwable) {
                    -1
                }
                if (read < 0) {
                    onError("الميكروفون وقف في النص.")
                    break
                }
                filled += read
                if (filled == frame.size) {
                    onFrame(frame.copyOf())
                    filled = 0
                }
            }
            runCatching { opened.stop() }
            opened.release()
            record = null
        }
    }

    override fun stop() {
        running = false
        /* A read that is waiting for audio does not return just because a flag changed: stopping the
           record is what lets the loop finish and release the microphone. */
        runCatching { record?.stop() }
        worker?.let { runCatching { it.join(500) } }
        worker = null
    }
}
