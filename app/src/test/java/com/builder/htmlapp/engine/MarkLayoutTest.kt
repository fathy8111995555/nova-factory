package com.builder.htmlapp.engine

import com.builder.htmlapp.engine.MarkLayout
import com.builder.htmlapp.engine.ScreenNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkLayoutTest {

    private fun node(i: Int, left: Int, top: Int, right: Int = left + 100, bottom: Int = top + 40) =
        ScreenNode(i, "زر $i", "android.widget.Button", left, top, right, bottom, true, false, false)

    @Test
    fun `العدد بيتحدد بالسقف`() {
        val nodes = (0 until 200).map { node(it, (it % 10) * 100, (it / 10) * 100) }
        val tags = MarkLayout.place(nodes, 1080, 2400, maxTags = 50)
        assertEquals(50, tags.size)
    }

    @Test
    fun `كل رقم جوه الشاشة`() {
        val nodes = listOf(node(0, -50, -50, 40, 30), node(1, 1050, 2380, 1200, 2500))
        val tags = MarkLayout.place(nodes, 1080, 2400, minGap = 28)
        assertEquals(2, tags.size)
        for (t in tags) {
            assertTrue(t.x in 0..1080)
            assertTrue(t.y in 0..2400)
        }
    }

    @Test
    fun `الأرقام المتزاحمة بتتباعد`() {
        val nodes = (0 until 6).map { node(it, 500, 500) }
        val tags = MarkLayout.place(nodes, 1080, 2400, minGap = 40)
        assertEquals(6, tags.size)
        val distinct = tags.map { it.x to it.y }.toSet()
        assertTrue(distinct.size >= 4)
    }
}
