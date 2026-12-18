package com.nova.ui.asr

import com.nova.agent.asr.AsrFile
import com.nova.agent.asr.HashAlgo
import com.nova.agent.asr.HashCheck
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The install's rules, on the JVM with a fake fetcher: what is missing, what a wrong digest does,
 * and what cancel leaves behind. The network is a lambda here, so every case is reachable.
 */
class AsrInstallTest {

    private fun tmp(): File = File.createTempFile("asr-install", "").let { it.delete(); it.mkdirs(); it }

    /** A pin for real bytes, so the digest checks are the production ones. */
    private fun pinFor(name: String, bytes: ByteArray): AsrFile =
        AsrFile(name, bytes.size.toLong(), HashCheck.sha256Of(bytes), HashAlgo.SHA256)

    private fun fetcherOf(vararg pairs: Pair<String, ByteArray>): AsrInstall.AsrFetcher {
        val byName = pairs.associate { it.first to it.second }
        return AsrInstall.AsrFetcher { pin, target, onProgress ->
            val bytes = byName[pin.name] ?: return@AsrFetcher "مفيش مصدر لـ${pin.name}"
            target.writeBytes(bytes)
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            null
        }
    }

    @Test
    fun anEmptyDirectoryMissesEverythingAndSaysHowMuch() {
        val plan = AsrInstall.plan(tmp(), listOf(pinFor("a.onnx", ByteArray(1024) { 1 })))
        assertFalse(plan.ready)
        assertEquals(1, plan.missing.size)
        assertEquals(1024L, plan.bytes)
        assertTrue(plan.sizeLine().contains("ميجا") || plan.sizeLine().contains("كيلو"))
    }

    @Test
    fun aFileWithThePinnedBytesIsNotMissing() {
        val dir = tmp()
        val bytes = ByteArray(64) { 7 }
        val pin = pinFor("a.onnx", bytes)
        File(dir, "a.onnx").writeBytes(bytes)
        assertTrue(AsrInstall.plan(dir, listOf(pin)).ready)
    }

    @Test
    fun aFileWithTheRightSizeAndWrongBytesIsStillMissing() {
        val dir = tmp()
        val pin = pinFor("a.onnx", ByteArray(64) { 7 })
        File(dir, "a.onnx").writeBytes(ByteArray(64) { 9 })
        assertEquals(1, AsrInstall.plan(dir, listOf(pin)).missing.size)
    }

    @Test
    fun anInstallWritesEveryFileAndEndsReady() {
        val dir = tmp()
        val a = ByteArray(32) { 1 }
        val b = ByteArray(48) { 2 }
        val pins = listOf(pinFor("a.onnx", a), pinFor("b.onnx", b))
        val plan = AsrInstall.plan(dir, pins)
        val progress = ArrayList<Pair<Long, Long>>()
        val error = AsrInstall.install(
            plan,
            dir,
            fetcherOf("a.onnx" to a, "b.onnx" to b),
            onProgress = { d, t -> progress.add(d to t) },
        )
        assertNull(error)
        assertTrue(AsrInstall.plan(dir, pins).ready)
        assertEquals(80L, progress.last().first)
        assertEquals(80L, progress.last().second)
    }

    @Test
    fun aWrongDigestIsRefusedAndNothingIsLeftLookingInstalled() {
        val dir = tmp()
        val wanted = ByteArray(32) { 1 }
        val wrong = ByteArray(32) { 5 }
        val pins = listOf(pinFor("a.onnx", wanted))
        val error = AsrInstall.install(AsrInstall.plan(dir, pins), dir, fetcherOf("a.onnx" to wrong))
        /* «للبصمة» does not contain «البصمة»: the stem is what the check can rely on. */
        assertTrue(error != null && error!!.contains("مطابق"))
        assertFalse(File(dir, "a.onnx").exists())
        assertFalse(File(dir, "a.onnx.part").exists())
        assertFalse(AsrInstall.plan(dir, pins).ready)
    }

    @Test
    fun aFetcherThatFailsLeavesTheFilesBeforeItAndNothingAfter() {
        val dir = tmp()
        val a = ByteArray(16) { 1 }
        val pins = listOf(pinFor("a.onnx", a), pinFor("b.onnx", ByteArray(16) { 2 }))
        val error = AsrInstall.install(AsrInstall.plan(dir, pins), dir, fetcherOf("a.onnx" to a))
        assertTrue(error != null)
        assertTrue("the file that finished must stay", File(dir, "a.onnx").exists())
        assertFalse(File(dir, "b.onnx").exists())
    }

    @Test
    fun cancelStopsBeforeTheNextFile() {
        val dir = tmp()
        val a = ByteArray(16) { 1 }
        val b = ByteArray(16) { 2 }
        val pins = listOf(pinFor("a.onnx", a), pinFor("b.onnx", b))
        var calls = 0
        val error = AsrInstall.install(
            AsrInstall.plan(dir, pins),
            dir,
            fetcherOf("a.onnx" to a, "b.onnx" to b),
            cancelled = { calls++ > 0 },
        )
        assertEquals(AsrInstall.CANCELLED, error)
        assertTrue(File(dir, "a.onnx").exists())
        assertFalse(File(dir, "b.onnx").exists())
    }

    @Test
    fun aReadyPlanDoesNothingAtAll() {
        val dir = tmp()
        val a = ByteArray(8) { 1 }
        val pins = listOf(pinFor("a.onnx", a))
        File(dir, "a.onnx").writeBytes(a)
        var touched = false
        val error = AsrInstall.install(AsrInstall.plan(dir, pins), dir, { _, _, _ ->
            touched = true
            null
        })
        assertNull(error)
        assertFalse(touched)
    }

    @Test
    fun theSizeLineReadsLikeASize() {
        assertEquals("71.8 ميجا", AsrInstall.human(75_293_000))
        assertEquals("٠ ميجا", AsrInstall.human(0))
    }
}
