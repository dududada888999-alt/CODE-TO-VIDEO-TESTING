package com.example

import com.example.engine.HtmlComposer
import com.example.model.AspectRatioOption
import com.example.model.CodeMode
import com.example.model.VideoQuality
import com.example.model.resolveVideoDimensions
import com.example.network.NodeServerClientFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioLogicTest {

    @Test
    fun `resolveVideoDimensions aligns all presets to multiples of 16`() {
        for (ratio in AspectRatioOption.entries) {
            for (quality in VideoQuality.entries) {
                val dims = resolveVideoDimensions(ratio, quality, alignTo16 = true)
                assertEquals("Width not multiple of 16 for $ratio/$quality", 0, dims.width % 16)
                assertEquals("Height not multiple of 16 for $ratio/$quality", 0, dims.height % 16)
                assertTrue(dims.width >= 480)
                assertTrue(dims.height >= 480)
            }
        }
    }

    @Test
    fun `HtmlComposer injects html css js and virtual clock hook`() {
        val doc = HtmlComposer.buildDocument(
            html = "<div id='hero'>Hello</div>",
            css = "#hero { color: red; }",
            js = "console.log('tick');",
            singleFileCode = "",
            codeMode = CodeMode.SPLIT_WEB,
            width = 1280,
            height = 720,
            virtualClockMode = true
        )
        assertTrue(doc.contains("<div id='hero'>Hello</div>"))
        assertTrue(doc.contains("#hero { color: red; }"))
        assertTrue(doc.contains("console.log('tick');"))
        assertTrue(doc.contains("window.__stepToTime"))
    }

    @Test
    fun `HtmlComposer wraps single file snippet cleanly`() {
        val doc = HtmlComposer.buildDocument(
            html = "",
            css = "",
            js = "",
            singleFileCode = "const x = 42;",
            codeMode = CodeMode.SINGLE_FILE,
            width = 720,
            height = 720,
            virtualClockMode = false
        )
        assertTrue(doc.contains("const x = 42;"))
        assertTrue(doc.contains("window.__isVirtualClock = false"))
    }

    @Test
    fun `NodeServerClientFactory normalizes URLs`() {
        assertEquals("http://10.0.2.2:3000/", NodeServerClientFactory.normalizeUrl("10.0.2.2:3000"))
        assertEquals("http://192.168.1.5:3000/", NodeServerClientFactory.normalizeUrl("http://192.168.1.5:3000"))
        assertEquals("https://render.example.com/", NodeServerClientFactory.normalizeUrl("https://render.example.com/"))
    }
}
