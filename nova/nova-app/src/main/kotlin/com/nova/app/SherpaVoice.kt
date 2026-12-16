package com.nova.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.nova.ui.Voice
import com.nova.ui.VoiceResult
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * The offline voice: sherpa-onnx with the Piper Arabic voice the old app proved on his phone.
 *
 * It is فصحى, not Egyptian, and the label says so. Two things it does that the old app did not do
 * well enough, both of which are why a voice "fails" without saying so:
 *
 *  1. The size is known before the first byte moves, and every megabyte reports progress, so an
 *     18 MB download on a phone connection is never a dead button.
 *  2. Nothing is assumed about the files: the model and the tokens are checked against a pinned
 *     sha256 before the engine ever maps them, and the phoneme data is only "done" when every file
 *     the engine reads is actually there.
 */
class SherpaVoice(
    private val filesDir: File,
    private val assets: android.content.res.AssetManager,
    private val onProgress: (String, Int?) -> Unit
) : Voice {

    private var tts: OfflineTts? = null
    private val lock = Any()

    private val root: File get() = File(filesDir, "voice").apply { mkdirs() }
    private val espDir: File get() = File(root, "espeak-ng-data")

    override fun isReady(): Boolean = synchronized(lock) { tts != null }

    /** Downloads what is missing, then builds the engine. Reports every step it takes. */
    fun prepare(): VoiceResult {
        return try {
            if (!espReady()) {
                onProgress("بفك بيانات النطق", null)
                unzipEsp()
            }
            if (!modelReady()) {
                onProgress("بنزّل الصوت · ${MODEL_MB} ميجا", 0)
                fetch(MODEL, MODEL_SIZE, MODEL_SHA256) { pct -> onProgress("بنزّل الصوت · ${MODEL_MB} ميجا", pct) }
                fetch(TOKENS, TOKENS_SIZE, TOKENS_SHA256, quiet = true) { }
            }
            build()
        } catch (t: Throwable) {
            VoiceResult.Failed("voice_prepare", t.toString())
        }
    }

    private fun build(): VoiceResult = synchronized(lock) {
        if (tts != null) return VoiceResult.Spoken
        val vits = OfflineTtsVitsModelConfig.builder()
            .setModel(File(root, MODEL).absolutePath)
            .setTokens(File(root, TOKENS).absolutePath)
            .setDataDir(espDir.absolutePath)
            .build()
        val model = OfflineTtsModelConfig.builder()
            .setVits(vits)
            .setNumThreads(2)
            .setDebug(false)
            .setProvider("cpu")
            .build()
        tts = OfflineTts(OfflineTtsConfig.builder().setModel(model).build())
        VoiceResult.Spoken
    }

    override fun speak(text: String, onDone: (VoiceResult) -> Unit) {
        Thread({
            val engine = synchronized(lock) { tts }
            if (engine == null) {
                onDone(VoiceResult.Failed("voice_not_ready", "prepare() was not called or failed"))
                return@Thread
            }
            try {
                val audio = engine.generate(text, 0, 1.0f)
                val samples = audio.samples
                if (samples == null || samples.isEmpty()) {
                    onDone(VoiceResult.Failed("voice_empty", "the engine produced no audio"))
                    return@Thread
                }
                play(samples, audio.sampleRate)
                onDone(VoiceResult.Spoken)
            } catch (t: Throwable) {
                onDone(VoiceResult.Failed("voice_speak", t.toString()))
            }
        }, "nova-voice").start()
    }

    private fun play(samples: FloatArray, sampleRate: Int) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(samples.size * 4)
            .build()
        try {
            track.play()
            track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            /* Let the buffer drain: playbackHeadPosition is the only honest signal, and it is what
               stops the next utterance from cutting this one off. */
            val frames = samples.size
            val deadline = System.currentTimeMillis() + 60_000
            while (track.playbackHeadPosition < frames && System.currentTimeMillis() < deadline) {
                Thread.sleep(50)
            }
        } finally {
            try { track.stop() } catch (t: Throwable) { }
            track.release()
        }
    }

    override fun release() {
        synchronized(lock) {
            try { tts?.release() } catch (t: Throwable) { }
            tts = null
        }
    }

    private fun modelReady(): Boolean = matches(File(root, MODEL), MODEL_SIZE, MODEL_SHA256) &&
        matches(File(root, TOKENS), TOKENS_SIZE, TOKENS_SHA256)

    private fun espReady(): Boolean = ESP_REQUIRED.all { File(espDir, it).isFile() }

    private fun unzipEsp() {
        espDir.mkdirs()
        assets.open(ESP_ZIP).use { raw ->
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.removePrefix("espeak-ng-data/")
                    if (!entry.isDirectory && name.isNotEmpty()) {
                        val out = File(espDir, name)
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        if (!espReady()) throw IllegalStateException("phoneme data incomplete after unpacking")
    }

    private fun matches(f: File, size: Long, sha: String): Boolean {
        if (!f.isFile || f.length() != size) return false
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        return hex == sha
    }

    private fun fetch(name: String, size: Long, sha: String, quiet: Boolean = false, onPct: (Int) -> Unit) {
        val target = File(root, name)
        if (matches(target, size, sha)) return
        val tmp = File(root, "$name.part")
        val c = URL(BASE + name).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        try {
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else size
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = ((done * 100) / total).toInt()
                        if (!quiet && pct != lastPct) { lastPct = pct; onPct(pct) }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        if (!matches(tmp, size, sha)) {
            tmp.delete()
            throw IllegalStateException("$name did not match its pinned sha256")
        }
        if (!tmp.renameTo(target)) throw IllegalStateException("could not move $name into place")
        Log.i("NOVA_VOICE", "voice file ready: $name")
    }

    companion object {
        private const val REVISION = "434bb26dbc9e3d66b8cabaaa41bf82495545f2d4"
        private const val BASE = "https://huggingface.co/csukuangfj/vits-piper-ar_JO-SA_dii-high-int8/resolve/$REVISION/"
        private const val MODEL = "ar_JO-SA_dii-high.onnx"
        private const val MODEL_SIZE = 18_566_251L
        private const val MODEL_SHA256 = "7a046bb15d26051d7001db4381e5092b94f15bba25f27ca9d17c1abde2fa11ca"
        private const val MODEL_MB = "18"
        private const val TOKENS = "tokens.txt"
        private const val TOKENS_SIZE = 970L
        private const val TOKENS_SHA256 = "40e77b7d2c9c95cab233b8645db58a29df3a091ffe485a658a02aab75ec04d5e"
        private const val ESP_ZIP = "nabra-esp.zip"
        private val ESP_REQUIRED = arrayOf("ar_dict", "phondata", "phonindex", "phontab", "intonations")
    }
}
