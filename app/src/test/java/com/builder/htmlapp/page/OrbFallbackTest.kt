package com.builder.htmlapp.page

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shape in settings is drawn with WebGL. On a WebView that cannot give a WebGL context - or where
 * the shader fails to compile - every caller used to get an empty box, with nothing on the screen to
 * say why: the settings preview, the small orb over the composer, and the box the avatar falls back
 * to. That is the difference between "the shape is missing" and "the shape is missing on this phone".
 *
 * These tests hold the fallback: the same ball, drawn with a 2D canvas, so something always moves,
 * and a way for the diagnostics to say which of the two is drawing.
 */
class OrbFallbackTest {

    private fun repoRoot(): File {
        var d: File? = File(System.getProperty("nova.root") ?: System.getProperty("user.dir")).absoluteFile
        while (d != null) {
            if (File(d, "app/src/main/java").isDirectory && File(d, "settings.gradle").isFile) return d
            d = d.parentFile
        }
        throw IllegalStateException("no repo root above " + System.getProperty("user.dir"))
    }

    private val page: String by lazy { File(repoRoot(), "ai-agent/index.html").readText() }

    @Test
    fun thereIsASecondWayToDrawTheOrb() {
        val at = page.indexOf("function orb2d(")
        assertTrue("the 2D orb is gone", at >= 0)
        val body = page.substring(at, minOf(page.length, at + 2400))
        assertTrue("it must use a 2D canvas", body.contains("getContext('2d')"))
        assertTrue("it must draw a filled circle", body.contains("createRadialGradient") && body.contains("arc("))
        assertTrue("it must use the same palette as the 3D one", body.contains("palette(state)"))
    }

    /** frame() must never answer "nothing" while a 2D canvas can still draw. */
    @Test
    fun frameFallsThroughToItInsteadOfGivingUp() {
        val at = page.indexOf("frame:function(id,t,state,lvl)")
        assertTrue("frame() is gone", at >= 0)
        val body = page.substring(at, minOf(page.length, at + 400))
        assertTrue("frame must try the 2D orb: " + body, body.contains("orb2d(id,t,state,lvl)"))
        assertFalse("frame must not return early just because the 3D path failed", body.contains("if(bad[id]){return false;}"))
    }

    /** The settings preview must keep animating on the fallback. */
    @Test
    fun theSettingsPreviewUsesTheSameDoor() {
        val at = page.indexOf("function previewLoop()")
        assertTrue("the preview loop is gone", at >= 0)
        val body = page.substring(at, minOf(page.length, at + 500))
        assertTrue("the preview must go through NovaOrb3D.frame: " + body, body.contains("NovaOrb3D.frame('nvOrb'"))
        assertFalse("the preview must not stop when only the 3D path failed", body.contains("if(!ok&&bad.nvOrb)"))
        val pre = page.substring(page.indexOf("function preview(on)"), page.indexOf("function preview(on)") + 400)
        assertFalse("starting the preview must not be refused because the 3D path failed", pre.contains("!bad.nvOrb"))
    }

    /** So the next diagnostic report can say which one is live on his phone. */
    @Test
    fun theDiagnosticsCanSayWhichOrbIsLive() {
        assertTrue("mode() is gone", page.contains("mode:function(id)"))
        val at = page.indexOf("mode:function(id)")
        val body = page.substring(at, minOf(page.length, at + 220))
        assertTrue("it must report webgl", body.contains("'webgl'"))
        assertTrue("it must report the fallback", body.contains("'2d'"))
    }

    /** The shape Fa asked for is still the WebGL one: the fallback must not have replaced it. */
    @Test
    fun theWebglShapeIsStillFirst() {
        val at = page.indexOf("function build(id)")
        assertTrue("build() is gone", at >= 0)
        assertTrue("the WebGL context must still be requested", page.substring(at, at + 900).contains("getContext('webgl'"))
    }
}
