package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterInnovatorTest {

    @Test
    fun `تطبيع الأرقام الهندية والهمزات والتشكيل`() {
        assertEquals("الاعدادات", IntentRouter.normalize("الإِعدادات"))
        assertEquals("نبهني 7:30", IntentRouter.normalize("نبهني ٧:٣٠"))
    }

    @Test
    fun `فتح تطبيق بالهمزة والتطبيق`() {
        val r = IntentRouter.route("افتح تطبيق كروم")
        assertEquals(RouteKind.DIRECT_TOOL, r.kind)
        assertEquals("com.android.chrome", r.arg)
        assertEquals("com.android.settings", IntentRouter.route("افتح الإعدادات").arg)
    }

    @Test
    fun `نداء نوفا قبل الأمر`() {
        val r = IntentRouter.route("يا نوفا افتح واتساب")
        assertEquals("com.whatsapp", r.arg)
    }

    @Test
    fun `شغل أغنية مش فتح تطبيق`() {
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("شغل أغنية هادية").kind)
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("شغل اغنية").kind)
    }

    @Test
    fun `أمر مركّب بعد الفتح يروح للوكيل`() {
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("افتح يوتيوب وشغل اغنية").kind)
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("open chrome and search cats").kind)
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("open the settings app then turn on wifi please").kind)
    }

    @Test
    fun `منبه من غير وقت يروح للوكيل ومع وقت مباشر`() {
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("منبه").kind)
        val r = IntentRouter.route("نبهني ٦:٣٠")
        assertEquals("set_alarm", r.tool)
        assertEquals("6:30", r.arg)
    }

    @Test
    fun `البادئة لازم تكون كلمة كاملة`() {
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("opening hours of the bank").kind)
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("alarmingly slow phone").kind)
    }

    @Test
    fun `اسم تطبيق مجهول بيحافظ على حروفه`() {
        val r = IntentRouter.route("open MyFitnessPal")
        assertEquals("open_app", r.tool)
        assertEquals("MyFitnessPal", r.arg)
        assertTrue(r.kind == RouteKind.DIRECT_TOOL)
    }
}
