package com.builder.htmlapp.engine

import org.junit.Assert.*
import org.junit.Test

class ScreenDslBudgetTest {
    private class N(
        override val text: String? = null,
        override val isVisible: Boolean = true,
        private val kids: List<DslNode> = emptyList()
    ) : DslNode {
        var reads = 0
        override val packageName = "com.example"
        override val className = "TextView"
        override val contentDescription: String? = null
        override val hint: String? = null
        override val isPassword = false
        override val clickable = false
        override val editable = false
        override val scrollable = false
        override val checked = false
        override val enabled = true
        override val left = 0
        override val top = 0
        override val right = 100
        override val bottom = 50
        override val childCount get() = kids.size
        override fun child(index: Int): DslNode? { reads++; return kids.getOrNull(index) }
    }
    private fun children() = (1..100).map { N(text = "item$it") }

    @Test fun emptyContainerStopsReadingAfterLineBudget() {
        val root = N(kids = children())
        val r = ScreenDsl.render(root, 1080, 1920, maxLines = 1)
        assertEquals(1, root.reads)
        assertEquals(1, r.nodes.size)
        assertTrue(r.truncated)
    }

    @Test fun invisibleContainerStopsReadingAfterLineBudget() {
        val root = N(isVisible = false, kids = children())
        val r = ScreenDsl.render(root, 1080, 1920, maxLines = 1)
        assertEquals(1, root.reads)
        assertTrue(r.truncated)
    }

    @Test fun emittedParentDoesNotReadChildrenAfterBudget() {
        val root = N(text = "parent", kids = children())
        val r = ScreenDsl.render(root, 1080, 1920, maxLines = 1)
        assertEquals(0, root.reads)
        assertTrue(r.truncated)
    }

    @Test fun exactFitWithoutRemainingChildrenIsNotTruncated() {
        val root = N(kids = listOf(N(text = "only")))
        val r = ScreenDsl.render(root, 1080, 1920, maxLines = 1)
        assertEquals(1, root.reads)
        assertEquals(1, r.nodes.size)
        assertFalse(r.truncated)
    }
}
