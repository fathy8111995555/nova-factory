package com.builder.htmlapp.engine

import com.builder.htmlapp.engine.ContextBudget
import com.builder.htmlapp.engine.EdgeGuard
import com.builder.htmlapp.engine.ScreenDigest
import com.builder.htmlapp.engine.ScreenNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenModelTest {

    private fun node(i: Int, label: String, clickable: Boolean = true) = ScreenNode(
        index = i,
        label = label,
        className = "android.widget.Button",
        left = 100,
        top = 200,
        right = 300,
        bottom = 260,
        clickable = clickable,
        editable = false,
        scrollable = false
    )

    @Test
    fun `الشاشة بتترسم بسطر لكل عنصر وإشارة التمرير`() {
        val text = ScreenDigest.render(
            nodes = listOf(node(0, "بحث"), node(1, "إعدادات")),
            packageName = "com.android.settings",
            screenWidth = 1080,
            screenHeight = 2400,
            moreAbove = false,
            moreBelow = true
        )
        assertTrue(text.contains("com.android.settings"))
        assertTrue(text.contains("فيه أكتر تحت"))
        assertTrue(text.contains("[0]"))
        assertTrue(text.contains("(200,230)"))
        assertTrue(text.contains("size=200x60"))
    }

    @Test
    fun `الـ id بيتطبع لو موجود`() {
        val node = ScreenNode(0, "زر", "android.widget.Button", 0, 0, 100, 50, true, false, false, "com.app:id/ok")
        val text = ScreenDigest.render(listOf(node), "pkg", 1080, 2400, false, false)
        assertTrue(text.contains("id=\"ok\""))
    }

    @Test
    fun `السقف بيقصّر عدد العناصر`() {
        val nodes = (0 until 50).map { node(it, "زر $it") }
        val text = ScreenDigest.render(nodes, "pkg", 1080, 2400, false, false, limit = 10)
        assertTrue(text.contains("+40"))
    }

    @Test
    fun `ميزانية السياق بتقصّر القديم`() {
        val history = listOf(
            "خطوة 1: فتح الإعدادات\nتفاصيل طويلة جدا",
            "خطوة 2: ضغط\nتفاصيل",
            "خطوة 3: كتابة",
            "خطوة 4: تم"
        )
        val out = ContextBudget.collapse(history, keepFull = 2)
        assertTrue(out.contains("ملخص الخطوات القديمة"))
        assertTrue(out.contains("خطوة 4: تم"))
    }

    @Test
    fun `حواف النظام بتزق النقطة لجوه`() {
        val (x, y) = EdgeGuard.clamp(2, 2398, 1080, 2400, margin = 32)
        assertEquals(32, x)
        assertEquals(2336, y)
    }
}
