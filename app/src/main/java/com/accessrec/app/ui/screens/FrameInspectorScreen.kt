package com.accessrec.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.accessrec.app.data.format.FrameFormatter
import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.CopyFormat
import com.accessrec.app.data.model.NodeSnapshot
import com.accessrec.app.service.RecorderCoordinator
import com.accessrec.app.ui.util.ClipboardAndShare

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameInspectorScreen(
    sessionId: String,
    frameIndex: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var frame by remember { mutableStateOf<CapturedFrame?>(null) }
    var loading by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var actionableOnly by remember { mutableStateOf(false) }
    var selectedNode by remember { mutableStateOf<NodeSnapshot?>(null) }

    val tabs = listOf("Nodes", "Tree", "JSON", "XML")

    LaunchedEffect(sessionId, frameIndex) {
        frame = RecorderCoordinator.repository.loadFrame(sessionId, frameIndex)
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Frame #$frameIndex",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        frame?.let { f ->
                            Text(
                                text = "${FrameFormatter.formatTimestamp(f.timestampMs)} • ${f.activePackageName ?: "unknown"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    frame?.let { f ->
                        val fmt = when (selectedTab) {
                            2 -> CopyFormat.JSON
                            3 -> CopyFormat.XML
                            else -> CopyFormat.TREE
                        }
                        IconButton(
                            onClick = {
                                ClipboardAndShare.copyText(
                                    context = context,
                                    label = "Frame #$frameIndex",
                                    text = FrameFormatter.formatFrame(f, fmt),
                                    toastMessage = "Copied Frame #$frameIndex (${fmt.label})"
                                )
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Frame")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val currentFrame = frame
        if (currentFrame == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Frame not found")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> InteractiveNodesView(
                    frame = currentFrame,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    actionableOnly = actionableOnly,
                    onToggleActionable = { actionableOnly = !actionableOnly },
                    onNodeClick = { selectedNode = it }
                )
                1 -> RawFormattedView(
                    text = remember(currentFrame) { FrameFormatter.toCompactTree(currentFrame) }
                )
                2 -> RawFormattedView(
                    text = remember(currentFrame) { FrameFormatter.toJson(currentFrame) }
                )
                3 -> RawFormattedView(
                    text = remember(currentFrame) { FrameFormatter.toUiAutomatorXml(currentFrame) }
                )
            }
        }
    }

    selectedNode?.let { node ->
        ModalBottomSheet(onDismissRequest = { selectedNode = null }) {
            NodeDetailSheetContent(
                node = node,
                onCopy = { label, value ->
                    ClipboardAndShare.copyText(context, label, value)
                }
            )
        }
    }
}

@Composable
private fun InteractiveNodesView(
    frame: CapturedFrame,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    actionableOnly: Boolean,
    onToggleActionable: () -> Unit,
    onNodeClick: (NodeSnapshot) -> Unit
) {
    val nodes = remember(frame, searchQuery, actionableOnly) {
        val q = searchQuery.trim().lowercase()
        frame.allNodes().filter { node ->
            if (actionableOnly) {
                val useful = node.clickable ||
                    node.editable ||
                    node.scrollable ||
                    !node.viewIdResourceName.isNullOrBlank() ||
                    !node.text.isNullOrBlank() ||
                    !node.contentDescription.isNullOrBlank()
                if (!useful) return@filter false
            }
            if (q.isEmpty()) return@filter true
            node.viewIdResourceName?.lowercase()?.contains(q) == true ||
                node.text?.lowercase()?.contains(q) == true ||
                node.contentDescription?.lowercase()?.contains(q) == true ||
                node.className?.lowercase()?.contains(q) == true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Filter nodes...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp)
            )
            FilterChip(
                selected = actionableOnly,
                onClick = onToggleActionable,
                label = { Text("Targets") }
            )
        }

        Text(
            text = "${nodes.size} nodes • Tap any node to copy selectors",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(nodes) { node ->
                val indentDp = (node.depth.coerceAtMost(10) * 10).dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = indentDp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onNodeClick(node) }
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "[${node.nodeIndex}] ${node.shortClassName()}",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = node.bounds.toUiAutomatorString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!node.viewIdResourceName.isNullOrBlank()) {
                        Text(
                            text = "id: ${node.viewIdResourceName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    if (!node.text.isNullOrBlank()) {
                        Text(
                            text = "text: \"${node.text}\"",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!node.contentDescription.isNullOrBlank()) {
                        Text(
                            text = "desc: \"${node.contentDescription}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val flags = node.activeFlags()
                    if (flags.isNotEmpty()) {
                        Text(
                            text = flags.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RawFormattedView(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun NodeDetailSheetContent(
    node: NodeSnapshot,
    onCopy: (label: String, value: String) -> Unit
) {
    val xpath = remember(node) { FrameFormatter.buildXPath(node) }
    val uiAutomator = remember(node) { FrameFormatter.buildUiAutomatorSelector(node) }
    val nodeJson = remember(node) { FrameFormatter.toNodeJson(node) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = node.className ?: "Node #${node.nodeIndex}",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )

        if (!node.viewIdResourceName.isNullOrBlank()) {
            CopyableAttributeRow("resource-id", node.viewIdResourceName, onCopy)
        }
        if (!node.text.isNullOrBlank()) {
            CopyableAttributeRow("text", node.text, onCopy)
        }
        if (!node.contentDescription.isNullOrBlank()) {
            CopyableAttributeRow("content-desc", node.contentDescription, onCopy)
        }
        if (!node.hintText.isNullOrBlank()) {
            CopyableAttributeRow("hint", node.hintText, onCopy)
        }
        CopyableAttributeRow(
            "bounds",
            "${node.bounds.toUiAutomatorString()}  center=(${node.bounds.centerX}, ${node.bounds.centerY})",
            onCopy,
            copyValue = node.bounds.toUiAutomatorString()
        )
        CopyableAttributeRow("XPath", xpath, onCopy)
        CopyableAttributeRow("UIAutomator", uiAutomator, onCopy)

        if (node.actions.isNotEmpty()) {
            Text(
                text = "Actions: ${node.actions.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onCopy("Center Tap", "${node.bounds.centerX} ${node.bounds.centerY}") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy Center XY")
            }
            OutlinedButton(
                onClick = { onCopy("Node JSON", nodeJson) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy JSON")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun CopyableAttributeRow(
    label: String,
    displayValue: String,
    onCopy: (String, String) -> Unit,
    copyValue: String = displayValue
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onCopy(label, copyValue) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = displayValue,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
        }
        Icon(
            Icons.Default.ContentCopy,
            contentDescription = "Copy $label",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
