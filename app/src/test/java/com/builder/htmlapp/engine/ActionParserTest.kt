package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionParserTest {
    @Test fun parsesTap() {
        val a = ActionParser.parse("do(action=\"Tap\", element=[540,1200])")!!
        assertEquals("Tap", a.name)
        assertEquals(540 to 1200, a.point)
    }

    @Test fun parsesTypeAndLaunch() {
        assertEquals("hello", ActionParser.parse("do(action=\"Type\", text=\"hello\")")!!.args["text"])
        assertEquals("Settings", ActionParser.parse("do(action=\"Launch\", app=\"Settings\")")!!.args["app"])
    }

    @Test fun rejectsUnknownOrGarbage() {
        assertNull(ActionParser.parse("do(action=\"FormatDisk\")"))
        assertNull(ActionParser.parse("hello"))
    }
}
