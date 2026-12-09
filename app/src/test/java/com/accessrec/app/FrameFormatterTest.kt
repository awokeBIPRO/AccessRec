package com.accessrec.app

import com.accessrec.app.data.format.FrameFormatter
import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.CopyFormat
import com.accessrec.app.data.model.FrameDiff
import com.accessrec.app.data.model.NodeSnapshot
import com.accessrec.app.data.model.RectBounds
import com.accessrec.app.data.model.WindowSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameFormatterTest {

    private fun sampleFrame(): CapturedFrame {
        val button = NodeSnapshot(
            nodeIndex = 1,
            depth = 1,
            className = "android.widget.Button",
            packageName = "com.example.demo",
            viewIdResourceName = "com.example.demo:id/btn_save",
            text = "Save & Close",
            contentDescription = "Save changes",
            bounds = RectBounds(100, 200, 300, 280),
            clickable = true,
            enabled = true
        )
        val root = NodeSnapshot(
            nodeIndex = 0,
            depth = 0,
            className = "android.widget.FrameLayout",
            packageName = "com.example.demo",
            bounds = RectBounds(0, 0, 1080, 2400),
            children = listOf(button)
        )
        return CapturedFrame(
            frameIndex = 3,
            timestampMs = 1700000000000L,
            relativeMs = 2500L,
            trigger = "CONTENT_CHANGED",
            activePackageName = "com.example.demo",
            activeClassName = "com.example.demo.MainActivity",
            windows = listOf(
                WindowSnapshot(
                    windowId = 7,
                    title = "Settings",
                    type = "APPLICATION",
                    isActive = true,
                    isFocused = true,
                    bounds = RectBounds(0, 0, 1080, 2400),
                    root = root
                )
            ),
            nodeCount = 2,
            fingerprint = "abcdef0123456789",
            diff = FrameDiff(isInitial = false, addedNodes = 1, changedNodes = 1, removedNodes = 0)
        )
    }

    @Test
    fun compactTreeContainsKeyAutomationFields() {
        val output = FrameFormatter.formatFrame(sampleFrame(), CopyFormat.TREE)
        assertTrue(output.contains("# Frame 3"))
        assertTrue(output.contains("com.example.demo"))
        assertTrue(output.contains("id=com.example.demo:id/btn_save"))
        assertTrue(output.contains("text=\"Save & Close\""))
        assertTrue(output.contains("desc=\"Save changes\""))
        assertTrue(output.contains("[clickable]"))
        assertTrue(output.contains("bounds=[100,200][300,280]"))
        assertTrue(output.contains("center=(200,240)"))
    }

    @Test
    fun uiAutomatorXmlEscapesSpecialCharacters() {
        val xml = FrameFormatter.formatFrame(sampleFrame(), CopyFormat.XML)
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(xml.contains("resource-id=\"com.example.demo:id/btn_save\""))
        assertTrue(xml.contains("text=\"Save &amp; Close\""))
        assertTrue(xml.contains("bounds=\"[100,200][300,280]\""))
        assertTrue(xml.contains("</hierarchy>"))
    }

    @Test
    fun jsonRoundTripsCleanly() {
        val frame = sampleFrame()
        val json = FrameFormatter.formatFrame(frame, CopyFormat.JSON)
        val decoded = FrameFormatter.prettyJson.decodeFromString<CapturedFrame>(json)
        assertEquals(frame.frameIndex, decoded.frameIndex)
        assertEquals(frame.activePackageName, decoded.activePackageName)
        assertEquals(frame.nodeCount, decoded.nodeCount)
    }

    @Test
    fun selectorGeneratorsProduceValidXPathAndUiAutomator() {
        val btn = sampleFrame().allNodes().last()
        assertEquals(
            "//android.widget.Button[@resource-id='com.example.demo:id/btn_save' and @text='Save & Close' and @content-desc='Save changes']",
            FrameFormatter.buildXPath(btn)
        )
        assertEquals(
            "By.res(\"com.example.demo:id/btn_save\").text(\"Save & Close\").desc(\"Save changes\").clazz(\"android.widget.Button\")",
            FrameFormatter.buildUiAutomatorSelector(btn)
        )
    }
}
