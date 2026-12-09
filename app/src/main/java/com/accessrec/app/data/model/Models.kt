package com.accessrec.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class CaptureMode(val label: String, val description: String) {
    ON_CHANGE(
        label = "On Change",
        description = "Records a frame whenever the UI hierarchy changes (debounced & deduplicated)."
    ),
    EVERY_SECOND(
        label = "Every Second",
        description = "Samples the screen at a fixed interval (e.g. every 1s)."
    ),
    HYBRID(
        label = "Hybrid",
        description = "Captures immediately on UI changes and also ticks at the configured interval."
    )
}

@Serializable
enum class CopyFormat(val label: String, val extension: String) {
    TREE("Tree", "txt"),
    JSON("JSON", "json"),
    XML("XML", "xml")
}

@Serializable
data class RecorderConfig(
    val captureMode: CaptureMode = CaptureMode.ON_CHANGE,
    val intervalMs: Long = 1000L,
    val debounceMs: Long = 250L,
    val skipDuplicateFrames: Boolean = true,
    val captureAllWindows: Boolean = true,
    val includeNotImportantViews: Boolean = true,
    val ignoreSelfPackage: Boolean = true,
    val maxDepth: Int = 64,
    val maxNodesPerWindow: Int = 1500
)

@Serializable
data class RectBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2

    fun toUiAutomatorString(): String = "[$left,$top][$right,$bottom]"
}

@Serializable
data class NodeSnapshot(
    val nodeIndex: Int,
    val depth: Int,
    val className: String? = null,
    val packageName: String? = null,
    val viewIdResourceName: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val hintText: String? = null,
    val stateDescription: String? = null,
    val bounds: RectBounds = RectBounds(0, 0, 0, 0),
    val clickable: Boolean = false,
    val longClickable: Boolean = false,
    val scrollable: Boolean = false,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val editable: Boolean = false,
    val enabled: Boolean = true,
    val focusable: Boolean = false,
    val focused: Boolean = false,
    val selected: Boolean = false,
    val visibleToUser: Boolean = true,
    val password: Boolean = false,
    val actions: List<String> = emptyList(),
    val children: List<NodeSnapshot> = emptyList()
) {
    fun shortClassName(): String = className?.substringAfterLast('.') ?: "Node"

    fun activeFlags(): List<String> = buildList {
        if (clickable) add("clickable")
        if (longClickable) add("longClickable")
        if (scrollable) add("scrollable")
        if (checkable) add("checkable")
        if (checked) add("checked")
        if (editable) add("editable")
        if (!enabled) add("disabled")
        if (focusable) add("focusable")
        if (focused) add("focused")
        if (selected) add("selected")
        if (!visibleToUser) add("hidden")
        if (password) add("password")
    }

    fun flatten(): List<NodeSnapshot> {
        val result = ArrayList<NodeSnapshot>()
        fun walk(node: NodeSnapshot) {
            result.add(node)
            for (child in node.children) {
                walk(child)
            }
        }
        walk(this)
        return result
    }
}

@Serializable
data class WindowSnapshot(
    val windowId: Int,
    val title: String? = null,
    val type: String = "APPLICATION",
    val layer: Int = 0,
    val isActive: Boolean = false,
    val isFocused: Boolean = false,
    val bounds: RectBounds = RectBounds(0, 0, 0, 0),
    val root: NodeSnapshot? = null
) {
    fun nodeCount(): Int = root?.flatten()?.size ?: 0
}

@Serializable
data class FrameDiff(
    val isInitial: Boolean = false,
    val addedNodes: Int = 0,
    val removedNodes: Int = 0,
    val changedNodes: Int = 0
) {
    fun summary(): String = when {
        isInitial -> "initial"
        addedNodes == 0 && removedNodes == 0 && changedNodes == 0 -> "no diff"
        else -> buildList {
            if (addedNodes > 0) add("+$addedNodes")
            if (changedNodes > 0) add("~$changedNodes")
            if (removedNodes > 0) add("-$removedNodes")
        }.joinToString(" ")
    }
}

@Serializable
data class CapturedFrame(
    val frameIndex: Int,
    val timestampMs: Long,
    val relativeMs: Long,
    val trigger: String,
    val activePackageName: String? = null,
    val activeClassName: String? = null,
    val windows: List<WindowSnapshot> = emptyList(),
    val nodeCount: Int = 0,
    val fingerprint: String = "",
    val diff: FrameDiff = FrameDiff(isInitial = true)
) {
    fun allNodes(): List<NodeSnapshot> = windows.flatMap { it.root?.flatten().orEmpty() }
}

@Serializable
data class RecordingSessionMeta(
    val id: String,
    val title: String,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val captureMode: CaptureMode = CaptureMode.ON_CHANGE,
    val intervalMs: Long = 1000L,
    val frameCount: Int = 0,
    val packages: List<String> = emptyList()
)

@Serializable
data class RecordingSession(
    val meta: RecordingSessionMeta,
    val frames: List<CapturedFrame> = emptyList()
)
