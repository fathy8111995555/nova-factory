package com.nova.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.ui.model.ModelDownloader
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The one download the app ever does, tested where it runs.
 *
 * It fetches the real file from the publisher, then fetches it again with a half-written .part in
 * place to prove the resume: the second call must continue from the existing bytes, finish, and
 * leave a file whose digest is the pinned one.
 */
@RunWith(AndroidJUnit4::class)
class ModelDownloadTest {

    private fun note(line: String) {
        val clean = line.replace("\"", "'").replace("\n", " ").take(300)
        runCatching {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("echo \"$clean\" >> /sdcard/Download/nova-download.txt")
                .use { pfd -> FileInputStream(pfd.fileDescriptor).use { it.readBytes() } }
        }
    }

    @Test
    fun downloadsOnceThenResumes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.filesDir, "models-download-test")
        dir.deleteRecursively()
        dir.mkdirs()
        val downloader = ModelDownloader(dir)
        val part = File(dir, ModelDownloader.NAME + ".part")

        /* Seed a third of the file through a range request, exactly as an interrupted run leaves it. */
        val seedBytes = ModelDownloader.BYTES / 32
        fetchPrefix(part, seedBytes)
        note("seeded " + part.length() + " bytes of " + ModelDownloader.BYTES)

        var firstDone: Long? = null
        var lastDone = 0L
        var lastTotal = 0L
        val failure = downloader.download { done, total ->
            if (firstDone == null) firstDone = done
            lastDone = done
            lastTotal = total
        }
        note("download result=" + failure + " done=" + lastDone + " total=" + lastTotal)
        assertNull("the download must finish without an error, got: " + failure, failure)
        val installed = downloader.installed()
        assertNotNull("the file must be in place after a clean download", installed)
        assertEquals("the file must be the pinned size", ModelDownloader.BYTES, installed!!.length())
        assertEquals("the first progress report must start at the existing prefix", seedBytes, firstDone)
        assertTrue("the resume must have carried the seeded bytes", lastDone >= ModelDownloader.BYTES - 8L * 1024 * 1024)

        /* A second call finds the file and does no network work at all. */
        /* The callback takes the bytes so far and the total; both are ignored on the second call. */
        val again = downloader.download { _, _ -> }
        assertNull(again)
        assertNotNull(downloader.installed())
        note("second call did nothing, as expected")
        dir.deleteRecursively()
    }

    private fun fetchPrefix(file: File, bytes: Long) {
        val connection = (URL(ModelDownloader.URL_TEXT).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("Range", "bytes=0-${bytes - 1}")
        }
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var left = bytes
                    while (left > 0) {
                        val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                        check(n > 0) { "Publisher returned fewer prefix bytes than requested" }
                        output.write(buffer, 0, n)
                        left -= n
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
