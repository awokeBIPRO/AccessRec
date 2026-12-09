package com.accessrec.app

import com.accessrec.app.data.diff.FrameDiffCalculator
import com.accessrec.app.data.model.NodeSnapshot
import com.accessrec.app.data.model.RectBounds
import com.accessrec.app.data.model.WindowSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameDiffCalculatorTest {

    private fun makeWindow(vararg children: NodeSnapshot): List<WindowSnapshot> = listOf(
        WindowSnapshot(
            windowId = 1,
            title = "App",
            type = "APPLICATION",
            isActive = true,
            bounds = RectBounds(0, 0, 1080, 2400),
            root = NodeSnapshot(
                nodeIndex = 0,
                depth = 0,
                className = "android.widget.LinearLayout",
                bounds = RectBounds(0, 0, 1080, 2400),
                children = children.toList()
            )
        )
    )

    @Test
    fun identicalWindowsProduceIdenticalFingerprints() {
        val n1 = NodeSnapshot(1, 1, className = "android.widget.TextView", text = "Hello")
        val w1 = makeWindow(n1)
        val w2 = makeWindow(n1.copy())
        assertEquals(
            FrameDiffCalculator.computeFingerprint(w1),
            FrameDiffCalculator.computeFingerprint(w2)
        )
    }

    @Test
    fun changedTextProducesDifferentFingerprintAndChangedDiff() {
        val w1 = makeWindow(
            NodeSnapshot(1, 1, className = "android.widget.TextView", viewIdResourceName = "app:id/title", text = "Old")
        )
        val w2 = makeWindow(
            NodeSnapshot(1, 1, className = "android.widget.TextView", viewIdResourceName = "app:id/title", text = "New")
        )

        assertNotEquals(
            FrameDiffCalculator.computeFingerprint(w1),
            FrameDiffCalculator.computeFingerprint(w2)
        )

        val diff = FrameDiffCalculator.computeDiff(w1, w2)
        assertEquals(0, diff.addedNodes)
        assertEquals(0, diff.removedNodes)
        assertEquals(1, diff.changedNodes)
        assertEquals("~1", diff.summary())
    }

    @Test
    fun addedAndRemovedNodesAreCountedAccurately() {
        val w1 = makeWindow(
            NodeSnapshot(1, 1, className = "android.widget.Button", viewIdResourceName = "app:id/a", text = "A")
        )
        val w2 = makeWindow(
            NodeSnapshot(1, 1, className = "android.widget.Button", viewIdResourceName = "app:id/a", text = "A"),
            NodeSnapshot(2, 1, className = "android.widget.Button", viewIdResourceName = "app:id/b", text = "B")
        )

        val initialDiff = FrameDiffCalculator.computeDiff(null, w1)
        assertTrue(initialDiff.isInitial)
        assertEquals("initial", initialDiff.summary())

        val addDiff = FrameDiffCalculator.computeDiff(w1, w2)
        assertEquals(1, addDiff.addedNodes)
        assertEquals(0, addDiff.removedNodes)
        assertEquals("+1", addDiff.summary())

        val removeDiff = FrameDiffCalculator.computeDiff(w2, w1)
        assertEquals(0, removeDiff.addedNodes)
        assertEquals(1, removeDiff.removedNodes)
        assertEquals("-1", removeDiff.summary())
    }
}
