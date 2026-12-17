package com.nova.ui

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.nova.core.TinyVocaText
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * The Egyptian voice, running the model itself in this process.
 *
 * The model is not downloaded and nothing here touches the network: the ONNX lives in the APK as an
 * asset, and its digest is checked against the row in voices.tsv before it is used. Speaking is
 * three steps, and every one of them can fail out loud: phonemes, ids, audio.
 */
class TinyVocaVoice(
    private val assets: AssetManager,
    private val entry: VoiceEntry,
    private val phonemizer: Phonemizer,
    private val speaker: Int
) : Voice {

    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null

    override fun isReady(): Boolean = session != null

    /**
     * Loads the model from the APK and checks it is the file the catalogue names. A model that is
     * not the one we verified is a failure, never a guess: the wrong bytes sound like noise.
     */
    fun prepare(): VoiceResult {
        if (session != null) return VoiceResult.Spoken
        return try {
            val bytes = assets.open(entry.asset).use { it.readBytes() }
            val digest = VoiceCatalog.sha256(bytes)
            if (digest != entry.sha256) {
                return VoiceResult.Failed("voice_digest", "${entry.asset}: sha256 مختلف عن اللي في القايمة")
            }
            val e = OrtEnvironment.getEnvironment()
            env = e
            session = OrtSession.SessionOptions().use { e.createSession(bytes, it) }
            VoiceResult.Spoken
        } catch (t: Throwable) {
            VoiceResult.Failed("voice_load", "مش قادر أفتح موديل الصوت.")
        }
    }

    override fun speak(text: String, onDone: (VoiceResult) -> Unit) {
        Thread {
            val ready = prepare()
            if (ready is VoiceResult.Failed) {
                onDone(ready)
                return@Thread
            }
            val s = session
            val e = env
            if (s == null || e == null) {
                onDone(VoiceResult.Failed("voice_load", "الموديل مش محمّل"))
                return@Thread
            }
            val result = try {
                val ipa = phonemizer.phonemes(text)
                if (ipa.isBlank()) {
                    VoiceResult.Failed("voice_phonemes", "أداة النطق مرجّعتش أي أصوات.")
                } else {
                    val table = TinyVocaText.parseTable(assets.open(SYMBOLS).use { it.reader().readText() })
                    val tokens = try {
                        TinyVocaText.sentence(ipa, table)
                    } catch (bad: IllegalArgumentException) {
                        throw PhonemizeFailed(bad.message ?: "رمز نطق مش مدعوم.", bad)
                    }
                    if (tokens.size > 512) throw PhonemizeFailed("الكلام طويل. جرّب جزء أقصر.")
                    val audio = run(e, s, tokens.ids, tokens.stress)
                    play(audio)
                    VoiceResult.Spoken
                }
            } catch (p: PhonemizeFailed) {
                VoiceResult.Failed("voice_phonemes", p.why)
            } catch (t: Throwable) {
                VoiceResult.Failed("voice_run", "مش قادر أطلع الصوت أو أشغّله.")
            }
            onDone(result)
        }.start()
    }

    /**
     * The same audio [speak] would play, handed back as 24 kHz mono PCM instead of played.
     *
     * The device harness needs a sentence it knows the words of, from a voice that ships in the APK,
     * so it can measure the recogniser on the phone without shipping a licensed recording. Nothing
     * about speaking changes: the phonemes, the ids and the inference are the same three steps.
     * Null means this sentence could not be synthesised, never a guess at the audio.
     */
    fun synthesize(text: String): ShortArray? = try {
        if (prepare() is VoiceResult.Failed) {
            null
        } else {
            val s = session
            val e = env
            val ipa = phonemizer.phonemes(text)
            if (s == null || e == null || ipa.isBlank()) {
                null
            } else {
                val table = TinyVocaText.parseTable(assets.open(SYMBOLS).use { it.reader().readText() })
                val tokens = TinyVocaText.sentence(ipa, table)
                if (tokens.size > 512) {
                    null
                } else {
                    val audio = run(e, s, tokens.ids, tokens.stress)
                    ShortArray(audio.size) { i ->
                        (audio[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                }
            }
        }
    } catch (t: Throwable) {
        null
    }

    /** One inference. The interface is the model's own: tokens, stress, voice, speed in; audio out. */
    private fun run(e: OrtEnvironment, s: OrtSession, ids: IntArray, stress: IntArray): FloatArray {
        val n = ids.size.toLong()
        val longIds = LongArray(ids.size) { ids[it].toLong() }
        val longStress = LongArray(stress.size) { stress[it].toLong() }
        val voice = longArrayOf(speaker.toLong())
        val speed = floatArrayOf(1.0f)
        val inputs = HashMap<String, OnnxTensor>()
        try {
            inputs["tokens"] = OnnxTensor.createTensor(e, LongBuffer.wrap(longIds), longArrayOf(1, n))
            inputs["stress"] = OnnxTensor.createTensor(e, LongBuffer.wrap(longStress), longArrayOf(1, n))
            inputs["voice"] = OnnxTensor.createTensor(e, LongBuffer.wrap(voice), longArrayOf(1))
            inputs["speed"] = OnnxTensor.createTensor(e, FloatBuffer.wrap(speed), longArrayOf(1))
            s.run(inputs).use { out ->
                @Suppress("UNCHECKED_CAST")
                val batch = out.get(0).value as Array<FloatArray>
                return batch[0]
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
    }

    /** 24 kHz mono, the rate the model was trained at. A short buffer would clip the sentence. */
    private fun play(audio: FloatArray) {
        check(audio.isNotEmpty() && audio.all { it.isFinite() } && audio.any { kotlin.math.abs(it) > 0.0001f })
        val pcm = ShortArray(audio.size) { i ->
            val v = (audio[i] * 32767f).toInt()
            v.coerceIn(-32768, 32767).toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            check(track.write(pcm, 0, pcm.size) == pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / SAMPLE_RATE) + 250)
        } finally {
            track.release()
        }
    }

    override fun release() {
        try {
            session?.close()
        } catch (_: Throwable) {
        }
        session = null
    }

    companion object {
        const val SAMPLE_RATE = 24_000
        const val SYMBOLS = "tiny-voca-symbols.tsv"
    }
}
