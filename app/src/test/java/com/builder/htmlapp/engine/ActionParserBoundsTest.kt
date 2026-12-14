package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionParserBoundsTest {
    @Test fun rejectsOverflowingXWithoutThrowing() {
        assertNull(ActionParser.parse("do(action=\"Tap\", element=[2147483648,1])"))
    }

    @Test fun rejectsOverflowingYWithoutThrowing() {
        assertNull(ActionParser.parse("do(action=\"Tap\", element=[1,2147483648])"))
    }

    @Test fun rejectsNegativeOverflowWithoutThrowing() {
        assertNull(ActionParser.parse("do(action=\"Tap\", element=[-2147483649,1])"))
    }

    @Test fun rejectsVeryLongCoordinateWithoutThrowing() {
        assertNull(ActionParser.parse("do(action=\"Tap\", element=[" + "9".repeat(200) + ",1])"))
    }

    @Test fun integerBoundsRemainParseable() {
        assertEquals(Int.MAX_VALUE to Int.MIN_VALUE,
            ActionParser.parse("do(action=\"Tap\", element=[2147483647,-2147483648])")!!.point)
    }

    @Test fun ordinaryAndPointlessActionsStillParse() {
        assertEquals(42 to 100, ActionParser.parse("do(action=\"Tap\", element=[42,100])")!!.point)
        assertEquals("hello", ActionParser.parse("do(action=\"Type\", text=\"hello\")")!!.args["text"])
        assertEquals(null, ActionParser.parse("do(action=\"Back\")")!!.point)
    }
}
