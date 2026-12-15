package com.builder.htmlapp.engine

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

/** Boundary checks before streaming must use the downloader's Failed result too. */
class ModelDownloadBoundaryTest {
    private val hash = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"

    @Test fun freeSpaceProbeFailureReturnsFailedWithoutOpeningSource() {
        val dir = Files.createTempDirectory("nova-boundary-test").toFile()
        try {
            val dest = File(dir, "model").apply { writeText("old") }
            var opened = false
            val result = ModelDownloader.download(
                confirmed = true, dest = dest,
                open = { opened = true; ByteArrayInputStream("hello".toByteArray()) },
                freeBytes = { throw IOException("synthetic-space-marker") },
                size = 5L, sha256 = hash
            )
            assertTrue(result is ModelDownloader.Result.Failed)
            assertFalse(opened)
            assertEquals("old", dest.readText())
            assertFalse(File(dir, "model.part").exists())
            assertFalse((result as ModelDownloader.Result.Failed).reason.contains("synthetic-space-marker"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun existingDestinationProbeFailureReturnsFailedWithoutOpeningSource() {
        val dir = Files.createTempDirectory("nova-boundary-test").toFile()
        try {
            val real = File(dir, "model").apply { writeText("old") }
            // Deterministic access-denied simulation, without relying on OS permissions.
            val dest = object : File(real.absolutePath) {
                override fun isFile(): Boolean = throw SecurityException("synthetic-file-marker")
            }
            var opened = false
            val result = ModelDownloader.download(
                confirmed = true, dest = dest,
                open = { opened = true; ByteArrayInputStream("hello".toByteArray()) },
                freeBytes = { 100L }, size = 5L, sha256 = hash
            )
            assertTrue(result is ModelDownloader.Result.Failed)
            assertFalse(opened)
            assertEquals("old", real.readText())
            assertFalse(File(dir, "model.part").exists())
            assertFalse((result as ModelDownloader.Result.Failed).reason.contains("synthetic-file-marker"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun declinedDownloadNeverTouchesSpaceDestinationOrSource() {
        val dest = object : File("unused-model-fixture") {
            override fun isFile(): Boolean = throw AssertionError("destination must not be checked")
        }
        val result = ModelDownloader.download(
            confirmed = false, dest = dest,
            open = { throw AssertionError("source must not be opened") },
            freeBytes = { throw AssertionError("space must not be checked") },
            size = 5L, sha256 = hash
        )
        assertTrue(result is ModelDownloader.Result.Refused)
    }
}
