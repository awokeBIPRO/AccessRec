package com.accessrec.app.service

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.accessrec.app.data.model.NodeSnapshot
import com.accessrec.app.data.model.RectBounds
import com.accessrec.app.data.model.RecorderConfig
import com.accessrec.app.data.model.WindowSnapshot

object AccessibilityNodeExtractor {

    fun extractWindows(
        windows: List<AccessibilityWindowInfo>?,
        rootInActiveWindow: AccessibilityNodeInfo?,
        config: RecorderConfig
    ): List<WindowSnapshot> {
        val result = ArrayList<WindowSnapshot>()

        if (config.captureAllWindows && !windows.isNullOrEmpty()) {
            for (win in windows) {
                val root = runCatching { win.root }.getOrNull() ?: continue
                try {
                    val rect = Rect()
                    win.getBoundsInScreen(rect)
                    val counter = IntArray(1)
                    val rootSnapshot = extractNode(
                        node = root,
                        depth = 0,
                        config = config,
                        counter = counter
                    )
                    if (rootSnapshot != null) {
                        result.add(
                            WindowSnapshot(
                                windowId = win.id,
                                title = win.title?.toString(),
                                type = windowTypeName(win.type),
                                layer = win.layer,
                                isActive = win.isActive,
                                isFocused = win.isFocused,
                                bounds = RectBounds(rect.left, rect.top, rect.right, rect.bottom),
                                root = rootSnapshot
                            )
                        )
                    }
                } finally {
                    safeRecycle(root)
                }
            }
        }

        if (result.isEmpty() && rootInActiveWindow != null) {
            try {
                val counter = IntArray(1)
                val rootSnapshot = extractNode(
                    node = rootInActiveWindow,
                    depth = 0,
                    config = config,
                    counter = counter
                )
                if (rootSnapshot != null) {
                    result.add(
                        WindowSnapshot(
                            windowId = rootInActiveWindow.windowId,
                            title = null,
                            type = "ACTIVE_WINDOW",
                            layer = 0,
                            isActive = true,
                            isFocused = true,
                            bounds = rootSnapshot.bounds,
                            root = rootSnapshot
                        )
                    )
                }
            } finally {
                safeRecycle(rootInActiveWindow)
            }
        }

        return result
    }

    private fun extractNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        config: RecorderConfig,
        counter: IntArray
    ): NodeSnapshot? {
        if (depth > config.maxDepth || counter[0] >= config.maxNodesPerWindow) {
            return null
        }

        val currentIndex = counter[0]++
        val rect = Rect()
        node.getBoundsInScreen(rect)

        val children = ArrayList<NodeSnapshot>()
        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (counter[0] >= config.maxNodesPerWindow) break
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            try {
                extractNode(child, depth + 1, config, counter)?.let { children.add(it) }
            } finally {
                safeRecycle(child)
            }
        }

        val stateDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            node.stateDescription?.toString()
        } else {
            null
        }

        val actions = node.actionList
            ?.mapNotNull { action -> actionName(action.id, action.label?.toString()) }
            ?.distinct()
            .orEmpty()

        return NodeSnapshot(
            nodeIndex = currentIndex,
            depth = depth,
            className = node.className?.toString(),
            packageName = node.packageName?.toString(),
            viewIdResourceName = node.viewIdResourceName,
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            hintText = node.hintText?.toString(),
            stateDescription = stateDesc,
            bounds = RectBounds(rect.left, rect.top, rect.right, rect.bottom),
            clickable = node.isClickable,
            longClickable = node.isLongClickable,
            scrollable = node.isScrollable,
            checkable = node.isCheckable,
            checked = node.isChecked,
            editable = node.isEditable,
            enabled = node.isEnabled,
            focusable = node.isFocusable,
            focused = node.isFocused,
            selected = node.isSelected,
            visibleToUser = node.isVisibleToUser,
            password = node.isPassword,
            actions = actions,
            children = children
        )
    }

    private fun windowTypeName(type: Int): String = when (type) {
        AccessibilityWindowInfo.TYPE_APPLICATION -> "APPLICATION"
        AccessibilityWindowInfo.TYPE_INPUT_METHOD -> "IME"
        AccessibilityWindowInfo.TYPE_SYSTEM -> "SYSTEM"
        AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY -> "ACCESSIBILITY_OVERLAY"
        AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER -> "SPLIT_SCREEN_DIVIDER"
        else -> "TYPE_$type"
    }

    private fun actionName(actionId: Int, label: String?): String? {
        val base = when (actionId) {
            AccessibilityNodeInfo.ACTION_CLICK -> "CLICK"
            AccessibilityNodeInfo.ACTION_LONG_CLICK -> "LONG_CLICK"
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> "SCROLL_FORWARD"
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> "SCROLL_BACKWARD"
            AccessibilityNodeInfo.ACTION_SET_TEXT -> "SET_TEXT"
            AccessibilityNodeInfo.ACTION_FOCUS -> "FOCUS"
            AccessibilityNodeInfo.ACTION_CLEAR_FOCUS -> "CLEAR_FOCUS"
            AccessibilityNodeInfo.ACTION_SELECT -> "SELECT"
            AccessibilityNodeInfo.ACTION_COPY -> "COPY"
            AccessibilityNodeInfo.ACTION_PASTE -> "PASTE"
            AccessibilityNodeInfo.ACTION_CUT -> "CUT"
            AccessibilityNodeInfo.ACTION_EXPAND -> "EXPAND"
            AccessibilityNodeInfo.ACTION_COLLAPSE -> "COLLAPSE"
            AccessibilityNodeInfo.ACTION_DISMISS -> "DISMISS"
            else -> return label?.takeIf { it.isNotBlank() }
        }
        return if (!label.isNullOrBlank()) "$base($label)" else base
    }

    @Suppress("DEPRECATION")
    private fun safeRecycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { node.recycle() }
        }
    }
}
