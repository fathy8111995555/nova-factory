package com.builder.htmlapp.engine

import com.builder.htmlapp.engine.parseActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionBatchTest {

    @Test
    fun `كائن واحد بيرجع فعل واحد`() {
        val actions = parseActions("""{"action":"tap","index":2}""")
        assertEquals(1, actions.size)
        assertEquals("tap", actions[0].type)
    }

    @Test
    fun `مصفوفة أفعال بترجع كل الأفعال بالترتيب`() {
        val reply = """[{"action":"open_app","text":"com.android.settings"},{"action":"tap","index":4},{"action":"done","why":"خلصنا"}]"""
        val actions = parseActions(reply)
        assertEquals(3, actions.size)
        assertEquals("open_app", actions[0].type)
        assertEquals("com.android.settings", actions[0].text)
        assertEquals("tap", actions[1].type)
        assertEquals("done", actions[2].type)
    }

    @Test
    fun `رد فاضي بيرجع قايمة فاضية`() {
        assertTrue(parseActions("مش فاهم").isEmpty())
    }
}
