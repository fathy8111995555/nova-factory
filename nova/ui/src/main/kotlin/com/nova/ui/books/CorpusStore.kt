package com.nova.ui.books

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.nova.core.CorpusFacts
import com.nova.core.DiagLog
import com.nova.core.Passage
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * The books that ship with the app, as one database.
 *
 * The archive is inside the APK; the database is unpacked into the app's own storage on first use,
 * so a query is a SQLite read and never a network call. Search runs through the corpus's own full
 * text index, and falls back to a substring scan on a device whose SQLite has no FTS5 - slower, but
 * it still answers instead of failing.
 */
class CorpusStore(private val context: Context) {

    private val dbFile = File(context.filesDir, DB_NAME)
    private var db: SQLiteDatabase? = null

    fun installed(): Boolean = dbFile.isFile && dbFile.length() > MIN_BYTES

    /** Unpacks the corpus once. Returns true when the database is ready to open. */
    fun installIfNeeded(): Boolean {
        if (installed()) return true
        val temp = File(context.filesDir, "$DB_NAME.part")
        return try {
            context.assets.open(ASSET).use { raw ->
                GZIPInputStream(raw, 1 shl 16).use { gz ->
                    temp.outputStream().use { out -> gz.copyTo(out, 1 shl 16) }
                }
            }
            if (dbFile.exists()) dbFile.delete()
            val moved = temp.renameTo(dbFile)
            if (!moved) throw IllegalStateException("cannot move the corpus into place")
            DiagLog.add("corpus", "installed ${dbFile.length()} bytes")
            true
        } catch (t: Throwable) {
            DiagLog.error("corpus", "install failed: $t")
            false
        } finally {
            temp.delete()
        }
    }

    private fun open(): SQLiteDatabase? {
        db?.let { if (it.isOpen) return it }
        if (!installed() && !installIfNeeded()) return null
        return try {
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
        } catch (t: Throwable) {
            DiagLog.error("corpus", "open failed: $t")
            null
        }
    }

    fun facts(): CorpusFacts {
        val d = open() ?: return CorpusFacts(0, 0)
        val books = count(d, "books")
        val passages = count(d, "passages")
        return CorpusFacts(books, passages)
    }

    private fun count(d: SQLiteDatabase, table: String): Int =
        try {
            d.rawQuery("SELECT count(*) FROM $table", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        } catch (t: Throwable) {
            0
        }

    /** Titles in the order the corpus stores them, for the books screen. */
    fun titles(): List<String> {
        val d = open() ?: return emptyList()
        return try {
            d.rawQuery("SELECT title FROM books ORDER BY id", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
        } catch (t: Throwable) {
            DiagLog.error("corpus", "titles failed: $t")
            emptyList()
        }
    }

    fun search(query: String, limit: Int = 6): List<Passage> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val d = open() ?: return emptyList()
        fullText(d, q, limit)?.let { return it }
        return scan(d, q, limit)
    }

    private fun fullText(d: SQLiteDatabase, q: String, limit: Int): List<Passage>? {
        val match = q.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" OR ") { "\"${it.replace("\"", "")}\"" }
        if (match.isBlank()) return null
        return try {
            d.rawQuery(
                "SELECT p.book_id, b.title, p.heading, p.text FROM passages_fts f " +
                    "JOIN passages p ON p.id = f.rowid JOIN books b ON b.id = p.book_id " +
                    "WHERE passages_fts MATCH ? ORDER BY rank LIMIT ?",
                arrayOf(match, limit.toString()),
            ).use { c -> rows(c) }
        } catch (e: SQLiteException) {
            DiagLog.add("corpus", "fts5 unavailable, scanning instead")
            null
        }
    }

    private fun scan(d: SQLiteDatabase, q: String, limit: Int): List<Passage> = try {
        d.rawQuery(
            "SELECT p.book_id, b.title, p.heading, p.text FROM passages p JOIN books b ON b.id = p.book_id " +
                "WHERE p.body_norm LIKE '%' || ? || '%' LIMIT ?",
            arrayOf(q, limit.toString()),
        ).use { c -> rows(c) }
    } catch (t: Throwable) {
        DiagLog.error("corpus", "scan failed: $t")
        emptyList()
    }

    private fun rows(c: android.database.Cursor): List<Passage> = buildList {
        while (c.moveToNext()) {
            add(Passage(c.getInt(0), c.getString(1), if (c.isNull(2)) null else c.getString(2), c.getString(3)))
        }
    }

    fun close() {
        db?.close()
        db = null
    }

    private companion object {
        const val ASSET = "sufi_corpus.db.gz"
        const val DB_NAME = "corpus.db"
        const val MIN_BYTES = 10_000_000L
    }
}
