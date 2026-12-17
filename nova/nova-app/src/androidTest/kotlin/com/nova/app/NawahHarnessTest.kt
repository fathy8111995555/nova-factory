package com.nova.app

import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.agent.FrameSource
import com.nova.agent.ListenSession
import com.nova.agent.ListenStop
import com.nova.agent.MicFormat
import com.nova.agent.asr.AsrChunker
import com.nova.agent.asr.AsrFiles
import com.nova.agent.asr.HashCheck
import com.nova.core.VoiceCatalog
import com.nova.ui.TinyVocaVoice
import com.nova.ui.asr.NawahAsr
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The recogniser, on a real Android runtime, through the path the app uses.
 *
 * Everything below the screen is the real thing: the five pinned model files, the ONNX sessions,
 * `NawahAsr`, and the turn rule in `ListenSession` fed 20 ms frames of 16 kHz audio - the same
 * frames the microphone delivers. What is measured here is what the phone pays: decode time per
 * second of audio (RTF) and the process's own peak RSS, read from `/proc/self/status` after the
 * run, which is the number a phone with 2 GB has to survive.
 *
 * The audio comes from one of two places, and the report says which:
 *   - the wav files and `refs.tsv` in `/sdcard/Download/nawah-clips`, if someone staged the MGB-3 clips on the
 *     device (they are licensed, so they are never committed to this repository);
 *   - otherwise the voice that ships in the APK synthesises the sentences, so the run needs no
 *     network beyond the model and no licensed recording. That is real audio and a known
 *     reference, but it is a synthetic voice, so its word error is not comparable to the MGB-3
 *     number measured on a desktop.
 *
 * A clip whose turn ends on the rule's own silence is recorded as cut, because the words after the
 * pause were never handed to the model.
 */
@RunWith(AndroidJUnit4::class)
class NawahHarnessTest {

    private val notes = StringBuilder()

    private fun note(line: String) {
        notes.append(line).append('\n')
        /* NovaInference is the tag the emulator workflow already reads back into its summary, so
           the numbers show up without anyone opening an authenticated log. */
        Log.i("NovaInference", "NAWAH|$line")
    }

    private class Clip(val name: String, val samples: ShortArray, val text: String)

    /** A finished recording delivered as the microphone's own frames. */
    private class FileSource(private val samples: ShortArray) : FrameSource {
        override fun start(onFrame: (ShortArray) -> Unit, onError: (String) -> Unit) {
            var at = 0
            while (at < samples.size) {
                val n = minOf(MicFormat.FRAME_SAMPLES, samples.size - at)
                onFrame(samples.copyOfRange(at, at + n))
                at += n
            }
        }

        override fun stop() {}
    }

    @Test
    fun theRecogniserRunsOnTheDeviceThroughTheListeningPath() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = AsrOnDevice.dir(context)

        val stageError = stageModel(context, dir)
        assertTrue("the model could not be staged on the device: $stageError", stageError == null)

        val recognizer = NawahAsr(dir)
        assertTrue("the recogniser must be ready once its five files are in place", recognizer.isReady())

        val (clips, source) = clips(context)
        assertTrue("no clip could be prepared for the harness", clips.isNotEmpty())

        val peakBefore = peakRssMb()
        var audioSeconds = 0.0
        var decodeMs = 0L
        var refWords = 0
        var wordErrors = 0
        var cut = 0
        var withWords = 0
        var threw = 0

        note("model=${recognizer.modelId()} clips=${clips.size} source=$source")
        for (clip in clips) {
            val session = ListenSession(FileSource(clip.samples))
            session.start()
            val heard = session.captured()
            val keptSeconds = heard.size / MicFormat.SAMPLE_RATE.toDouble()
            val totalSeconds = clip.samples.size / MicFormat.SAMPLE_RATE.toDouble()
            if (session.stop == ListenStop.END_OF_TURN && keptSeconds < totalSeconds - 0.25) cut++

            val started = System.currentTimeMillis()
            val transcript = try {
                recognizer.transcribe(heard, MicFormat.SAMPLE_RATE)
            } catch (t: Throwable) {
                threw++
                note("${clip.name} threw: " + (t.message ?: t.toString()))
                null
            }
            val took = System.currentTimeMillis() - started
            audioSeconds += keptSeconds
            decodeMs += took

            val hyp = transcript?.text.orEmpty().trim()
            if (hyp.isNotBlank()) withWords++
            val ref = normalise(clip.text)
            val got = normalise(hyp)
            val e = editDistance(ref, got)
            refWords += ref.size
            wordErrors += e
            note(
                clip.name +
                    " kept=" + "%.1f/%.1fs".format(java.util.Locale.US, keptSeconds, totalSeconds) +
                    " ms=" + took +
                    (if (hyp.isBlank()) " no words" else " words") +
                    (if (ref.isEmpty()) "" else " wer=" + pct(e, ref.size)),
            )
            note("  hyp: $hyp")
            if (ref.isNotEmpty()) note("  ref: ${clip.text}")
        }

        val peakAfter = peakRssMb()
        val rtf = decodeMs / 1000.0 / audioSeconds.coerceAtLeast(0.001)
        note("---- summary ----")
        note("clips=${clips.size} source=$source audio_seconds=%.1f".format(java.util.Locale.US, audioSeconds))
        note("decode_seconds=%.2f rtf=%.3f".format(java.util.Locale.US, decodeMs / 1000.0, rtf))
        note("clips_with_words=$withWords cut_by_turn_rule=$cut threw=$threw")
        note("words=$refWords wer=${pct(wordErrors, refWords)}")
        note("peak_rss_mb=$peakAfter (was $peakBefore) sdk=${android.os.Build.VERSION.SDK_INT} abi=${android.os.Build.SUPPORTED_ABIS.joinToString(",")}")
        writeNotes(context)

        assertTrue("the decode must not throw on every clip (threw=$threw of ${clips.size})", threw < clips.size)
        assertTrue("rtf must stay sane, was $rtf", rtf < 30.0)
    }

    /* ---------- the model, staged from the device or from the publisher ---------- */

    private fun stageModel(context: Context, dir: File): String? {
        if (AsrOnDevice.missing(context).isEmpty()) return null
        val staged = File("/data/local/tmp/nawah")
        for (pin in AsrFiles.files) {
            val target = File(dir, pin.name)
            if (target.isFile && HashCheck.matches(target, pin)) continue
            val local = File(staged, pin.name)
            if (local.isFile && HashCheck.matches(local, pin)) {
                local.copyTo(target, overwrite = true)
                continue
            }
            val error = download(AsrFiles.url(pin), target)
            if (error != null) return "${pin.name}: $error"
            if (!HashCheck.matches(target, pin)) return "${pin.name}: digest mismatch after download"
        }
        return null
    }

    private fun download(url: String, target: File): String? {
        val part = File(target.parentFile, target.name + ".part")
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 30_000
                readTimeout = 120_000
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = connection.responseCode
            if (code !in 200..299) return "http $code"
            connection.inputStream.use { input ->
                FileOutputStream(part, false).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                return "could not rename the downloaded file"
            }
            null
        } catch (t: Throwable) {
            part.delete()
            "download failed: " + (t.message ?: t.toString())
        } finally {
            connection?.disconnect()
        }
    }

    /* ---------- the audio ---------- */

    private fun clips(context: Context): Pair<List<Clip>, String> {
        val dir = File("/sdcard/Download/nawah-clips")
        val wavs = dir.listFiles { f -> f.isFile && f.name.endsWith(".wav", ignoreCase = true) }
            ?.sortedBy { it.name }
            .orEmpty()
        if (wavs.isNotEmpty()) {
            val refs = refs(dir)
            val out = ArrayList<Clip>()
            for (wav in wavs) {
                val read = readWav(wav) ?: continue
                val at16 = if (read.second == MicFormat.SAMPLE_RATE) {
                    read.first
                } else {
                    AsrChunker.resample(read.first, read.second, MicFormat.SAMPLE_RATE)
                }
                val key = wav.nameWithoutExtension
                out.add(Clip(key, at16, refs[key] ?: refs[wav.name].orEmpty()))
            }
            if (out.isNotEmpty()) return out to "mgb3-on-device"
        }

        /* No staged clips: the voice in the APK says the sentences, and the harness listens to the
           result. Six is enough to exercise the path; each sentence is short so the run stays inside
           the gate's time. */
        val entries = context.assets.open("voices.tsv").bufferedReader().use {
            VoiceCatalog.parse(it.readText())
        }
        val entry = entries.firstOrNull { it.speaker == "arzcs_male" } ?: entries.first()
        val voice = TinyVocaVoice(context.assets, entry, ArzProcessPhonemizer(context), 0)
        val sentences = listOf(
            "النهاردة الجو حلو والدنيا صافية",
            "أنا رايح المكتبة بعد الشغل عشان أراجع الورق",
            "فنجان قهوة الصبح بيفرق في اليوم كله",
            "المشروع محتاج وقت أكتر من اللي اتوقعناه",
            "الأرقام دي محتاجة مراجعة قبل ما نبعتها",
            "يلا نأجل الاجتماع لبكرة الصبح",
        )
        val out = ArrayList<Clip>()
        for ((i, sentence) in sentences.withIndex()) {
            val pcm = voice.synthesize(sentence) ?: continue
            val at16 = AsrChunker.resample(pcm, TinyVocaVoice.SAMPLE_RATE, MicFormat.SAMPLE_RATE)
            out.add(Clip("tts-%02d".format(java.util.Locale.US, i), at16, sentence))
        }
        voice.release()
        return out to "synthesised-tinyvoca"
    }

    /** `refs.tsv`: one clip per line, the name first and the reference text in the last column. */
    private fun refs(dir: File): Map<String, String> {
        val file = File(dir, "refs.tsv")
        if (!file.isFile) return emptyMap()
        val out = HashMap<String, String>()
        file.readLines(Charsets.UTF_8).forEach { line ->
            val fields = line.split('\t').filter { it.isNotBlank() }
            if (fields.size < 2) return@forEach
            val name = File(fields.first().trim()).nameWithoutExtension
            out[name] = fields.last().trim()
        }
        return out
    }

    /** 16-bit mono PCM out of a RIFF file: the rate from `fmt `, the samples from `data`. */
    private fun readWav(file: File): Pair<ShortArray, Int>? {
        val bytes = file.readBytes()
        if (bytes.size < 44) return null
        var at = 12
        var rate = MicFormat.SAMPLE_RATE
        while (at + 8 <= bytes.size) {
            val id = String(bytes, at, 4, Charsets.US_ASCII)
            val length = le32(bytes, at + 4)
            if (id == "fmt " && at + 16 <= bytes.size) {
                rate = le16(bytes, at + 8 + 4)
            }
            if (id == "data") {
                val start = at + 8
                val count = minOf(length, bytes.size - start).coerceAtLeast(0) / 2
                if (count <= 0) return null
                val samples = ShortArray(count) { i ->
                    val lo = bytes[start + 2 * i].toInt() and 0xFF
                    val hi = bytes[start + 2 * i + 1].toInt()
                    ((hi shl 8) or lo).toShort()
                }
                return samples to rate
            }
            at += 8 + length + (length and 1)
        }
        return null
    }

    private fun le16(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)

    /* ---------- the numbers ---------- */

    /** The process's own peak resident set, in MB: what the phone had to hold at once. */
    private fun peakRssMb(): Long {
        val status = File("/proc/self/status")
        if (!status.isFile) return -1
        val line = status.readLines().firstOrNull { it.startsWith("VmHWM:") } ?: return -1
        val kb = line.filter { it.isDigit() }.toLongOrNull() ?: return -1
        return kb / 1024
    }

    /** Lower case, no diacritics, no punctuation: what a person would compare by ear. */
    private fun normalise(text: String): List<String> = text
        .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        .replace(Regex("[^\\p{L}\\p{Nd}]+"), " ")
        .lowercase(java.util.Locale.ROOT)
        .split(' ')
        .filter { it.isNotBlank() }

    private fun editDistance(ref: List<String>, hyp: List<String>): Int {
        val prev = IntArray(hyp.size + 1) { it }
        val cur = IntArray(hyp.size + 1)
        for (i in 1..ref.size) {
            cur[0] = i
            for (j in 1..hyp.size) {
                val cost = if (ref[i - 1] == hyp[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        return prev[hyp.size]
    }

    private fun pct(errors: Int, words: Int): String =
        if (words == 0) "n/a" else "%.1f%%".format(java.util.Locale.US, 100.0 * errors / words)

    /** The same lines in the app's notes folder, where the workflow pulls them into the artifact. */
    private fun writeNotes(context: Context) {
        runCatching {
            val dir = File(context.getExternalFilesDir(null), "notes")
            dir.mkdirs()
            File(dir, "nawah-harness.txt").writeText(notes.toString())
        }
        runCatching {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("echo nawah-harness >> /sdcard/Download/nawah-harness.txt")
                .use { pfd -> FileInputStream(pfd.fileDescriptor).use { it.readBytes() } }
        }
    }
}
