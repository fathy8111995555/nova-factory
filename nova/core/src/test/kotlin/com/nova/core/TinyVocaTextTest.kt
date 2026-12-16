package com.nova.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The table and the id rule are the only things between a phoneme string and the model, so they are
 * tested against the file that actually ships, not against a copy written in the test.
 */
class TinyVocaTextTest {

    private val shipped = File("../nova-app/src/main/assets/tiny-voca-symbols.tsv")
    private val table: SymbolTable by lazy { TinyVocaText.parseTable(shipped.readText()) }

    @Test
    fun `the shipped table has the 84 symbols the model declares`() {
        assertTrue("مفيش ملف رموز في ${shipped.absolutePath}", shipped.isFile)
        assertEquals(84, table.ids.size)
        assertEquals(0, table.ids["<pad>"] ?: -1)
        assertEquals(1, table.ids["<bos>"] ?: -1)
        assertEquals(2, table.ids["<eos>"] ?: -1)
        assertEquals(3, table.ids["<sp>"] ?: -1)
        assertEquals(4, table.ids["<unk>"] ?: -1)
        assertEquals(12, table.ids["b"] ?: -1)
        assertEquals(44, table.ids["a"] ?: -1)
        assertEquals(45, table.ids["aː"] ?: -1)
        assertEquals(83, table.ids["n̩"] ?: -1)
    }

    @Test
    fun `a word becomes one id per phoneme with stress riding on the vowel`() {
        /* ˈ stands before the syllable, not before the vowel: كَلْب comes out kˈalb, so the mark has
           to be carried to the a and not left on the k. */
        val t = TinyVocaText.tokenize("ˈk a l b".replace(" ", ""), table)
        assertEquals(4, t.size)
        assertEquals(listOf(15, 44, 33, 12), t.ids.toList())
        assertEquals(listOf(0, 1, 0, 0), t.stress.toList())
    }

    @Test
    fun `a long vowel and an affricate stay single tokens`() {
        assertEquals(listOf(45), TinyVocaText.tokenize("aː", table).ids.toList())
        assertEquals(listOf(41), TinyVocaText.tokenize("tʃ", table).ids.toList())
        assertEquals(listOf(68), TinyVocaText.tokenize("eɪ", table).ids.toList())
    }

    @Test
    fun `a space between words is one sp token`() {
        val t = TinyVocaText.tokenize("b a", table)
        assertEquals(listOf(12, 3, 44), t.ids.toList())
    }

    @Test
    fun `the sentence form is bos, the words, eos`() {
        val t = TinyVocaText.sentence("b a", table)
        assertEquals(listOf(1, 12, 3, 44, 2), t.ids.toList())
        assertEquals(5, t.stress.size)
    }

    @Test
    fun `explicit phone boundaries do not collapse two sounds into one`() {
        val t = TinyVocaText.sentence("ˈt|ʃ|aː tʃ|ˌeɪ", table)
        assertEquals(listOf(1, 13, 24, 45, 3, 41, 68, 2), t.ids.toList())
        assertEquals(listOf(0, 0, 0, 1, 0, 0, 2, 0), t.stress.toList())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a symbol outside the table stops the sentence`() {
        TinyVocaText.tokenize("b ʁ", table).ids.toList()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a stress mark with nothing after it stops the sentence`() {
        TinyVocaText.tokenize("kalbˈ", table)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a table row that is not three cells stops the read`() {
        TinyVocaText.parseTable("0\t<pad>")
    }
}
