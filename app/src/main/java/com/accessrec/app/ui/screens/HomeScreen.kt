package com.accessrec.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.accessrec.app.data.format.FrameFormatter
import com.accessrec.app.data.model.CaptureMode
import com.accessrec.app.data.model.RecorderConfig
import com.accessrec.app.data.model.RecordingSessionMeta
import com.accessrec.app.service.RecorderCommand
import com.accessrec.app.service.RecorderCoordinator
import com.accessrec.app.service.RecorderState
import com.accessrec.app.service.RecordingStatus
import com.accessrec.app.ui.util.ClipboardAndShare
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSession: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val recorderState by RecorderCoordinator.state.collectAsStateWithLifecycle()
    val config by RecorderCoordinator.config.collectAsStateWithLifecycle()
    val sessionsVersion by RecorderCoordinator.sessionsVersion.collectAsStateWithLifecycle()

    var sessions by remember { mutableStateOf<List<RecordingSessionMeta>>(emptyList()) }
    var settingsExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(sessionsVersion) {
        sessions = RecorderCoordinator.repository.listSessions()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "AccessRec",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Accessibility UI Hierarchy Recorder",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ServiceStatusBanner(
                    connected = recorderState.serviceConnected,
                    onOpenSettings = { ClipboardAndShare.openAccessibilitySettings(context) }
                )
            }

            item {
                RecorderControlCard(
                    state = recorderState,
                    config = config,
                    onStart = { RecorderCoordinator.sendCommand(RecorderCommand.Start) },
                    onStop = { RecorderCoordinator.sendCommand(RecorderCommand.Stop) },
                    onPause = { RecorderCoordinator.sendCommand(RecorderCommand.Pause) },
                    onResume = { RecorderCoordinator.sendCommand(RecorderCommand.Resume) },
                    onSnapshot = { RecorderCoordinator.sendCommand(RecorderCommand.ManualSnapshot) },
                    onCopyLatest = {
                        recorderState.lastFrame?.let { frame ->
                            ClipboardAndShare.copyText(
                                context = context,
                                label = "Frame #${frame.frameIndex}",
                                text = FrameFormatter.toCompactTree(frame),
                                toastMessage = "Copied Frame #${frame.frameIndex} (Tree)"
                            )
                        }
                    },
                    onOpenActiveSession = {
                        recorderState.activeSessionId?.let(onOpenSession)
                    }
                )
            }

            item {
                CaptureConfigCard(
                    config = config,
                    expanded = settingsExpanded,
                    onToggleExpanded = { settingsExpanded = !settingsExpanded },
                    onUpdateConfig = { RecorderCoordinator.updateConfig(it) }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recorded Sessions (${sessions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (sessions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No recordings yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Enable the Accessibility Service, hit Start Recording, switch to any app you want to automate, and every captured screen frame will appear here ready to copy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                    SessionCard(
                        meta = session,
                        isActive = session.id == recorderState.activeSessionId,
                        onClick = { onOpenSession(session.id) },
                        onDelete = {
                            scope.launch {
                                RecorderCoordinator.repository.deleteSession(session.id)
                                sessions = RecorderCoordinator.repository.listSessions()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceStatusBanner(
    connected: Boolean,
    onOpenSettings: () -> Unit
) {
    val bgColor = if (connected) {
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
    }
    val accent = if (connected) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AccessibilityNew,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (connected) "Accessibility Service Active" else "Accessibility Service Disabled",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    Text(
                        text = if (connected) {
                            "Ready to capture UI trees from any app."
                        } else {
                            "Enable AccessRec in Android Accessibility Settings to record."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!connected) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onOpenSettings) {
                    Text("Enable")
                }
            }
        }
    }
}

@Composable
private fun RecorderControlCard(
    state: RecorderState,
    config: RecorderConfig,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSnapshot: () -> Unit,
    onCopyLatest: () -> Unit,
    onOpenActiveSession: () -> Unit
) {
    val isRecording = state.status == RecordingStatus.RECORDING
    val isPaused = state.status == RecordingStatus.PAUSED
    val isActive = isRecording || isPaused

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when (state.status) {
                                    RecordingStatus.RECORDING -> Color(0xFFEF4444)
                                    RecordingStatus.PAUSED -> Color(0xFFF59E0B)
                                    RecordingStatus.IDLE -> MaterialTheme.colorScheme.outline
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (state.status) {
                            RecordingStatus.RECORDING -> "Recording (${config.captureMode.label})"
                            RecordingStatus.PAUSED -> "Paused"
                            RecordingStatus.IDLE -> "Idle • ${config.captureMode.label}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isActive) {
                    Text(
                        text = "${state.frameCount} frames",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (isActive) {
                Text(
                    text = "Active pkg: ${state.lastPackageName ?: "—"} • skipped dupes: ${state.skippedDuplicates}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isActive) {
                    Button(
                        onClick = onStart,
                        enabled = state.serviceConnected,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.FiberManualRecord, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Recording")
                    }
                } else {
                    Button(
                        onClick = onStop,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop")
                    }

                    OutlinedButton(
                        onClick = if (isPaused) onResume else onPause,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isPaused) "Resume" else "Pause")
                    }

                    OutlinedButton(onClick = onSnapshot) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Snapshot", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (state.lastFrame != null) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Latest: Frame #${state.lastFrame.frameIndex} (${state.lastFrame.nodeCount} nodes)",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenActiveSession() }
                    )
                    OutlinedButton(
                        onClick = onCopyLatest,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptureConfigCard(
    config: RecorderConfig,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateConfig: (RecorderConfig) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Capture Mode & Options",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CaptureMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.captureMode == mode,
                        onClick = { onUpdateConfig(config.copy(captureMode = mode)) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Text(
                text = config.captureMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (config.captureMode != CaptureMode.ON_CHANGE) {
                val intervals = listOf(500L to "0.5s", 1000L to "1s", 2000L to "2s", 5000L to "5s")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Interval:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    intervals.forEach { (ms, label) ->
                        FilterChip(
                            selected = config.intervalMs == ms,
                            onClick = { onUpdateConfig(config.copy(intervalMs = ms)) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ConfigToggleRow(
                        title = "Skip duplicate frames",
                        subtitle = "Ignore consecutive frames with identical UI fingerprint",
                        checked = config.skipDuplicateFrames,
                        onCheckedChange = { onUpdateConfig(config.copy(skipDuplicateFrames = it)) }
                    )
                    ConfigToggleRow(
                        title = "Capture all interactive windows",
                        subtitle = "Include overlays, dialogs, keyboard & system bars",
                        checked = config.captureAllWindows,
                        onCheckedChange = { onUpdateConfig(config.copy(captureAllWindows = it)) }
                    )
                    ConfigToggleRow(
                        title = "Include unimportant views",
                        subtitle = "Expose layout containers marked not-important-for-accessibility",
                        checked = config.includeNotImportantViews,
                        onCheckedChange = { onUpdateConfig(config.copy(includeNotImportantViews = it)) }
                    )
                    ConfigToggleRow(
                        title = "Ignore AccessRec itself",
                        subtitle = "Do not record frames while you are inside AccessRec",
                        checked = config.ignoreSelfPackage,
                        onCheckedChange = { onUpdateConfig(config.copy(ignoreSelfPackage = it)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SessionCard(
    meta: RecordingSessionMeta,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = meta.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isActive) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${meta.frameCount} frames • ${meta.captureMode.label}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                if (meta.packages.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = meta.packages.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isActive) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete Session",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
