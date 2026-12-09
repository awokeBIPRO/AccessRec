package com.accessrec.app.data.format

import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.CopyFormat
import com.accessrec.app.data.model.NodeSnapshot
import com.accessrec.app.data.model.RecordingSession
import com.accessrec.app.data.model.WindowSnapshot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FrameFormatter {

    val prettyJson: Json = Json {
        prettyPrint = true
        encodeDefaults = false
        ignoreUnknownKeys = true
    }

    val compactJson: Json = Json {
        prettyPrint = false
        encodeDefaults = false
        ignoreUnknownKeys = true
    }

    fun formatTimestamp(timestampMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return sdf.format(Date(timestampMs))
    }

    fun formatDateTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return sdf.format(Date(timestampMs))
    }

    fun formatRelativeTime(relativeMs: Long): String {
        val totalSeconds = relativeMs / 1000
        val millis = relativeMs % 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return if (minutes > 0) {
            String.format(Locale.US, "%dm %02d.%01ds", minutes, seconds, millis / 100)
        } else {
            String.format(Locale.US, "%d.%01ds", seconds, millis / 100)
        }
    }

    fun formatFrame(frame: CapturedFrame, format: CopyFormat): String = when (format) {
        CopyFormat.TREE -> toCompactTree(frame)
        CopyFormat.JSON -> toJson(frame)
        CopyFormat.XML -> toUiAutomatorXml(frame)
    }

    fun toJson(frame: CapturedFrame): String = prettyJson.encodeToString(frame)

    fun toSessionJson(session: RecordingSession): String = prettyJson.encodeToString(session)

    fun toNodeJson(node: NodeSnapshot): String = prettyJson.encodeToString(node)

    /**
     * Developer-friendly indented tree dump showing class, resource-id, text, contentDesc,
     * interactive flags, bounds, and center coordinates.
     */
    fun toCompactTree(frame: CapturedFrame): String {
        val sb = StringBuilder(2048)
        sb.append("# Frame ").append(frame.frameIndex)
            .append(" | ").append(formatTimestamp(frame.timestampMs))
            .append(" (+").append(formatRelativeTime(frame.relativeMs)).append(')')
            .append(" | ").append(frame.activePackageName ?: "unknown")
            .append(" | ").append(frame.trigger)
            .append(" | nodes=").append(frame.nodeCount)
            .append(" | diff=").append(frame.diff.summary())
            .append('\n')

        if (!frame.activeClassName.isNullOrBlank()) {
            sb.append("# Activity/Class: ").append(frame.activeClassName).append('\n')
        }

        frame.windows.forEachIndexed { idx, window ->
            sb.append("\n--- Window #").append(idx)
                .append(" [").append(window.type).append(']')
            if (!window.title.isNullOrBlank()) {
                sb.append(" title=\"").append(escapeInline(window.title)).append('"')
            }
            if (window.isActive) sb.append(" [ACTIVE]")
            if (window.isFocused) sb.append(" [FOCUSED]")
            sb.append(" bounds=").append(window.bounds.toUiAutomatorString())
                .append(" ---\n")

            window.root?.let { appendNodeTree(sb, it) }
        }
        return sb.toString().trimEnd()
    }

    private fun appendNodeTree(sb: StringBuilder, node: NodeSnapshot) {
        repeat(node.depth) { sb.append("  ") }
        sb.append('[').append(node.nodeIndex).append("] ")
            .append(node.shortClassName())

        if (!node.viewIdResourceName.isNullOrBlank()) {
            sb.append(" id=").append(node.viewIdResourceName)
        }
        if (!node.text.isNullOrBlank()) {
            sb.append(" text=\"").append(escapeInline(node.text)).append('"')
        }
        if (!node.contentDescription.isNullOrBlank()) {
            sb.append(" desc=\"").append(escapeInline(node.contentDescription)).append('"')
        }
        if (!node.hintText.isNullOrBlank()) {
            sb.append(" hint=\"").append(escapeInline(node.hintText)).append('"')
        }
        if (!node.stateDescription.isNullOrBlank()) {
            sb.append(" state=\"").append(escapeInline(node.stateDescription)).append('"')
        }

        val flags = node.activeFlags()
        if (flags.isNotEmpty()) {
            sb.append(" [").append(flags.joinToString(",")).append(']')
        }

        sb.append(" bounds=").append(node.bounds.toUiAutomatorString())
            .append(" center=(").append(node.bounds.centerX).append(',').append(node.bounds.centerY).append(')')
            .append('\n')

        for (child in node.children) {
            appendNodeTree(sb, child)
        }
    }

    /**
     * Generates UIAutomator-compatible XML hierarchy (`<hierarchy><node .../></hierarchy>`),
     * ready for Appium / UIAutomator / XPath inspection.
     */
    fun toUiAutomatorXml(frame: CapturedFrame): String {
        val sb = StringBuilder(4096)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<hierarchy frame=\"").append(frame.frameIndex)
            .append("\" timestamp=\"").append(frame.timestampMs)
            .append("\" package=\"").append(escapeXml(frame.activePackageName.orEmpty()))
            .append("\" trigger=\"").append(escapeXml(frame.trigger))
            .append("\">\n")

        for (window in frame.windows) {
            appendWindowXml(sb, window)
        }

        sb.append("</hierarchy>")
        return sb.toString()
    }

    private fun appendWindowXml(sb: StringBuilder, window: WindowSnapshot) {
        sb.append("  <window id=\"").append(window.windowId)
            .append("\" type=\"").append(escapeXml(window.type))
            .append("\" title=\"").append(escapeXml(window.title.orEmpty()))
            .append("\" active=\"").append(window.isActive)
            .append("\" focused=\"").append(window.isFocused)
            .append("\" bounds=\"").append(window.bounds.toUiAutomatorString())
            .append("\">\n")

        window.root?.let { appendNodeXml(sb, it, indentLevel = 2) }
        sb.append("  </window>\n")
    }

    private fun appendNodeXml(sb: StringBuilder, node: NodeSnapshot, indentLevel: Int) {
        repeat(indentLevel) { sb.append("  ") }
        sb.append("<node index=\"").append(node.nodeIndex)
            .append("\" text=\"").append(escapeXml(node.text.orEmpty()))
            .append("\" resource-id=\"").append(escapeXml(node.viewIdResourceName.orEmpty()))
            .append("\" class=\"").append(escapeXml(node.className.orEmpty()))
            .append("\" package=\"").append(escapeXml(node.packageName.orEmpty()))
            .append("\" content-desc=\"").append(escapeXml(node.contentDescription.orEmpty()))
            .append("\" checkable=\"").append(node.checkable)
            .append("\" checked=\"").append(node.checked)
            .append("\" clickable=\"").append(node.clickable)
            .append("\" enabled=\"").append(node.enabled)
            .append("\" focusable=\"").append(node.focusable)
            .append("\" focused=\"").append(node.focused)
            .append("\" scrollable=\"").append(node.scrollable)
            .append("\" long-clickable=\"").append(node.longClickable)
            .append("\" password=\"").append(node.password)
            .append("\" selected=\"").append(node.selected)
            .append("\" visible-to-user=\"").append(node.visibleToUser)
            .append("\" bounds=\"").append(node.bounds.toUiAutomatorString())
            .append('"')

        if (node.children.isEmpty()) {
            sb.append(" />\n")
        } else {
            sb.append(">\n")
            for (child in node.children) {
                appendNodeXml(sb, child, indentLevel + 1)
            }
            repeat(indentLevel) { sb.append("  ") }
            sb.append("</node>\n")
        }
    }

    /**
     * Generates a best-effort XPath selector for a node.
     */
    fun buildXPath(node: NodeSnapshot): String {
        val cls = node.className ?: "*"
        val predicates = buildList {
            if (!node.viewIdResourceName.isNullOrBlank()) {
                add("@resource-id='${escapeXPath(node.viewIdResourceName)}'")
            }
            if (!node.text.isNullOrBlank()) {
                add("@text='${escapeXPath(node.text)}'")
            }
            if (!node.contentDescription.isNullOrBlank()) {
                add("@content-desc='${escapeXPath(node.contentDescription)}'")
            }
        }
        return if (predicates.isEmpty()) {
            "//$cls[@bounds='${node.bounds.toUiAutomatorString()}']"
        } else {
            "//$cls[${predicates.joinToString(" and ")}]"
        }
    }

    /**
     * Generates a Kotlin/Java UIAutomator `By.*` selector snippet.
     */
    fun buildUiAutomatorSelector(node: NodeSnapshot): String {
        val parts = buildList {
            if (!node.viewIdResourceName.isNullOrBlank()) {
                add("res(\"${escapeKotlinString(node.viewIdResourceName)}\")")
            }
            if (!node.text.isNullOrBlank()) {
                add("text(\"${escapeKotlinString(node.text)}\")")
            }
            if (!node.contentDescription.isNullOrBlank()) {
                add("desc(\"${escapeKotlinString(node.contentDescription)}\")")
            }
            if (!node.className.isNullOrBlank()) {
                add("clazz(\"${escapeKotlinString(node.className)}\")")
            }
        }
        return if (parts.isEmpty()) {
            "By.pkg(\"${escapeKotlinString(node.packageName.orEmpty())}\")"
        } else {
            "By." + parts.joinToString(".")
        }
    }

    private fun escapeInline(value: String): String =
        value.replace("\n", "\\n").replace("\r", "\\r").replace("\"", "\\\"")

    private fun escapeXml(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n' -> append("&#10;")
                '\r' -> append("&#13;")
                else -> append(ch)
            }
        }
    }

    private fun escapeXPath(value: String): String = value.replace("'", "\\'")

    private fun escapeKotlinString(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}
