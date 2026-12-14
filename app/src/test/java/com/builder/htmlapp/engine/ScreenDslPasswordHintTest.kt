package com.builder.htmlapp.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Password metadata must not bypass the body-text mask. Synthetic markers only. */
class ScreenDslPasswordHintTest {
    private class N(
        override val text: String? = "fixture-body",
        override val hint: String? = "fixture-hint-value",
        override val isPassword: Boolean = true
    ) : DslNode {
        override val packageName = "com.example"
        override val className = "android.widget.EditText"
        override val contentDescription: String? = null
        override val isVisible = true
        override val clickable = true
        override val editable = true
        override val scrollable = false
        override val checked = false
        override val enabled = true
        override val left = 0
        override val top = 0
        override val right = 100
        override val bottom = 50
        override val childCount = 0
        override fun child(index: Int): DslNode? = null
    }

    @Test fun passwordHintCannotLeakBesideMaskedBody() {
        val r = ScreenDsl.render(N(), 1080, 1920)
        assertFalse(r.text.contains("fixture-body"))
        assertFalse(r.text.contains("fixture-hint-value"))
        assertTrue(r.text.contains(ScreenDsl.MASK))
    }

    @Test fun passwordHintCannotLeakWhenBodyIsEmpty() {
        val r = ScreenDsl.render(N(text = ""), 1080, 1920)
        assertFalse(r.text.contains("fixture-hint-value"))
        assertTrue(r.text.contains(ScreenDsl.MASK))
    }

    @Test fun passwordHintCannotLeakWhenTextLimitIsSmall() {
        val r = ScreenDsl.render(N(), 1080, 1920, maxText = 8)
        assertFalse(r.text.contains("fixture-"))
    }

    @Test fun ordinaryFieldStillShowsItsHelpfulHint() {
        val r = ScreenDsl.render(N(isPassword = false), 1080, 1920)
        assertTrue(r.text.contains("fixture-body"))
        assertTrue(r.text.contains("fixture-hint-value"))
    }
}
