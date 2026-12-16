package com.nova.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalogue is the only place a voice is named or sized, so these tests are about one rule:
 * a bad row is loud, and a good row is the whole truth about a voice.
 */
class VoiceCatalogTest {

    private val digest = "a".repeat(64)

    private fun row(id: String, label: String, bytes: String = "27285164") =
        listOf(id, label, "${id}_speaker", "model.onnx", bytes, digest, "https://example.invalid/m").joinToString("\t")

    @Test
    fun `two rows become two voices with their own labels and sizes`() {
        val voices = VoiceCatalog.parse(
            """
            # تعليق
            ${row("arz-male", "صوت رجالي")}
            ${row("arz-female", "صوت نسائي", "1000")}
            """.trimIndent()
        )
        assertEquals(2, voices.size)
        assertEquals("صوت رجالي", voices[0].label)
        assertEquals(27_285_164L, voices[0].bytes)
        assertEquals("صوت نسائي", voices[1].label)
        assertEquals(1_000L, voices[1].bytes)
    }

    @Test
    fun `the size label comes from the row, not from a constant`() {
        assertEquals("27.3 ميجا", VoiceCatalog.sizeLabel(27_285_164L))
        assertEquals("1 كيلو", VoiceCatalog.sizeLabel(1_000L))
        assertEquals("697 بايت", VoiceCatalog.sizeLabel(697L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a row with the wrong number of columns stops the read`() {
        VoiceCatalog.parse("arz-male\tصوت رجالي\tmodel.onnx")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a size that is not a number stops the read`() {
        VoiceCatalog.parse(row("arz-male", "صوت رجالي", "كبير"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a digest that is not a sha256 stops the read`() {
        VoiceCatalog.parse(listOf("arz-male", "صوت رجالي", "s", "m.onnx", "10", "abc", "u").joinToString("\t"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `the same id twice stops the read`() {
        VoiceCatalog.parse(row("arz-male", "صوت رجالي") + "\n" + row("arz-male", "تاني"))
    }

    @Test
    fun `the digest of a file matches sha256 of its bytes`() {
        val f: File = Files.createTempFile("nova-asset", ".bin").toFile()
        f.writeText("abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", VoiceCatalog.sha256(f))
        assertTrue(VoiceCatalog.sha256(f).length == 64)
    }

    @Test
    fun `the voice list that ships with the app parses`() {
        /* The file that goes into the APK, read as it is. A row typed by hand is exactly the kind
           of thing that breaks at runtime and nowhere else, so the build checks it here. */
        val shipped = File("../nova-app/src/main/assets/voices.tsv")
        assertTrue("مفيش ملف أصوات في ${shipped.absolutePath}", shipped.isFile)
        val voices = VoiceCatalog.parse(shipped.readText())
        assertTrue("القايمة فاضية", voices.isNotEmpty())
        voices.forEach { v ->
            assertTrue("${v.id}: الحجم مش من السطر", v.bytes > 0)
            assertEquals("${v.id}: sha256 مش 64", 64, v.sha256.length)
        }
    }

    @Test
    fun `the digest of bytes in memory matches the digest of the same file`() {
        val f: java.io.File = java.nio.file.Files.createTempFile("nova-bytes", ".bin").toFile()
        f.writeText("abc")
        assertEquals(VoiceCatalog.sha256(f), VoiceCatalog.sha256(f.readBytes()))
    }
}
