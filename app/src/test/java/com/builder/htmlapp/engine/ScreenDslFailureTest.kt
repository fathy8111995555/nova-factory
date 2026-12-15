package com.builder.htmlapp.engine

import org.junit.Assert.*
import org.junit.Test

class ScreenDslFailureTest {
    private open class N(
        override val text: String? = null,
        override val contentDescription: String? = null,
        override val hint: String? = null,
        override val isPassword: Boolean = false,
        override val right: Int = 100,
        override val bottom: Int = 50,
        private val kids: List<DslNode?> = emptyList()
    ) : DslNode {
        override val packageName = "com.example"
        override val className = "android.widget.EditText"
        override val isVisible = true
        override val clickable = false
        override val editable = false
        override val scrollable = false
        override val checked = false
        override val enabled = true
        override val left = 0
        override val top = 0
        override val childCount: Int get() = kids.size
        override fun child(index: Int): DslNode? = kids.getOrNull(index)
    }

    @Test fun staleChildAccessDoesNotLoseLaterSibling() {
        val root = object : N(kids = listOf(null, N(text = "survivor"))) {
            override fun child(index: Int): DslNode? {
                if (index == 0) throw IllegalStateException("synthetic-stale-marker")
                return super.child(index)
            }
        }
        val r = ScreenDsl.render(root, 1080, 1920)
        assertTrue(r.text.contains("survivor"))
        assertFalse(r.text.contains("synthetic-stale-marker"))
        assertEquals(1, r.nodes.size)
    }

    @Test fun nullChildrenDoNotLoseLaterSibling() {
        val r = ScreenDsl.render(N(kids = listOf(null, N(text = "survivor"))), 1080, 1920)
        assertTrue(r.text.contains("survivor"))
        assertEquals(1, r.nodes.size)
    }

    @Test fun invalidBoundsDoNotHideVisibleDescendants() {
        val r = ScreenDsl.render(N(right = 0, bottom = 0, kids = listOf(N(text = "survivor"))), 1080, 1920)
        assertTrue(r.text.contains("survivor"))
        assertEquals(1, r.nodes.size)
    }

    @Test fun passwordTextDescriptionAndHintNeverEnterRenderedText() {
        val r = ScreenDsl.render(N(text = "synthetic-body", contentDescription = "synthetic-description",
            hint = "synthetic-hint", isPassword = true), 1080, 1920)
        assertFalse(r.text.contains("synthetic-"))
        assertTrue(r.text.contains(ScreenDsl.MASK))
    }

    @Test fun passwordDescriptionFallbackNeverEntersRenderedText() {
        val r = ScreenDsl.render(N(contentDescription = "synthetic-description", hint = "synthetic-hint",
            isPassword = true), 1080, 1920)
        assertFalse(r.text.contains("synthetic-"))
        assertTrue(r.text.contains(ScreenDsl.MASK))
    }

    @Test fun zeroLineBudgetDoesNotReadChildren() {
        val root = object : N() {
            override val childCount: Int get() = throw IllegalStateException("must not read")
        }
        val r = ScreenDsl.render(root, 1080, 1920, maxLines = 0)
        assertTrue(r.truncated)
        assertTrue(r.nodes.isEmpty())
    }
}
