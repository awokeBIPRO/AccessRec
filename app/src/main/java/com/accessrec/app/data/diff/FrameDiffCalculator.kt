package com.accessrec.app.data.diff

import com.accessrec.app.data.model.FrameDiff
import com.accessrec.app.data.model.NodeSnapshot
import com.accessrec.app.data.model.WindowSnapshot
import java.security.MessageDigest

object FrameDiffCalculator {

    /**
     * Computes a deterministic SHA-256 fingerprint of all windows and nodes so we can
     * detect identical consecutive frames reliably.
     */
    fun computeFingerprint(windows: List<WindowSnapshot>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val sb = StringBuilder(2048)
        for (window in windows) {
            sb.append("W|")
                .append(window.type).append('|')
                .append(window.title.orEmpty()).append('|')
                .append(window.isActive).append('|')
                .append(window.bounds.toUiAutomatorString()).append('\n')
            window.root?.let { appendNodeFingerprint(sb, it) }
        }
        val hashBytes = digest.digest(sb.toString().toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun appendNodeFingerprint(sb: StringBuilder, node: NodeSnapshot) {
        sb.append(node.depth).append('|')
            .append(node.className.orEmpty()).append('|')
            .append(node.viewIdResourceName.orEmpty()).append('|')
            .append(node.text.orEmpty()).append('|')
            .append(node.contentDescription.orEmpty()).append('|')
            .append(node.stateDescription.orEmpty()).append('|')
            .append(node.bounds.toUiAutomatorString()).append('|')
            .append(node.clickable).append(',')
            .append(node.checked).append(',')
            .append(node.enabled).append(',')
            .append(node.focused).append(',')
            .append(node.selected).append(',')
            .append(node.visibleToUser).append('\n')
        for (child in node.children) {
            appendNodeFingerprint(sb, child)
        }
    }

    /**
     * Computes a lightweight node-level diff between the previous frame's windows and the current
     * frame's windows by keying nodes by structural path + resource-id + className.
     */
    fun computeDiff(
        previousWindows: List<WindowSnapshot>?,
        currentWindows: List<WindowSnapshot>
    ): FrameDiff {
        if (previousWindows == null) {
            return FrameDiff(isInitial = true)
        }

        val prevMap = buildNodeSignatureMap(previousWindows)
        val currMap = buildNodeSignatureMap(currentWindows)

        var added = 0
        var removed = 0
        var changed = 0

        for ((key, currVal) in currMap) {
            val prevVal = prevMap[key]
            if (prevVal == null) {
                added++
            } else if (prevVal != currVal) {
                changed++
            }
        }
        for (key in prevMap.keys) {
            if (key !in currMap) {
                removed++
            }
        }

        return FrameDiff(
            isInitial = false,
            addedNodes = added,
            removedNodes = removed,
            changedNodes = changed
        )
    }

    private fun buildNodeSignatureMap(windows: List<WindowSnapshot>): Map<String, String> {
        val result = HashMap<String, String>(256)
        windows.forEachIndexed { wIdx, window ->
            window.root?.let { root ->
                walkForMap(result, "w$wIdx", root)
            }
        }
        return result
    }

    private fun walkForMap(map: MutableMap<String, String>, path: String, node: NodeSnapshot) {
        val key = "$path/${node.className.orEmpty()}#${node.viewIdResourceName.orEmpty()}"
        val value = "${node.text.orEmpty()}|${node.contentDescription.orEmpty()}|" +
            "${node.stateDescription.orEmpty()}|${node.bounds.toUiAutomatorString()}|" +
            "${node.checked}|${node.enabled}|${node.focused}|${node.selected}|${node.visibleToUser}"
        map[key] = value
        node.children.forEachIndexed { index, child ->
            walkForMap(map, "$path/$index", child)
        }
    }
}
