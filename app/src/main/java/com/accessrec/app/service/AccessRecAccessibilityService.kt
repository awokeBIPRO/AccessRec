package com.accessrec.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.service.quicksettings.TileService
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import com.accessrec.app.AccessRecApp
import com.accessrec.app.R
import com.accessrec.app.data.diff.FrameDiffCalculator
import com.accessrec.app.data.format.FrameFormatter
import com.accessrec.app.data.model.CaptureMode
import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.RecorderConfig
import com.accessrec.app.data.model.RecordingSessionMeta
import com.accessrec.app.data.model.WindowSnapshot
import com.accessrec.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AccessRecAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tickerJob: Job? = null
    private var debounceJob: Job? = null
    private var commandJob: Job? = null

    private var activeMeta: RecordingSessionMeta? = null
    private val recordedPackages = LinkedHashSet<String>()
    private var lastWindows: List<WindowSnapshot>? = null
    private var lastFingerprint: String? = null
    private var lastEventClassName: String? = null
    private var lastEventPackageName: String? = null
    private var frameCounter: Int = 0
    private var skippedDuplicates: Int = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        applyServiceFlags(RecorderCoordinator.config.value)
        RecorderCoordinator.updateState { it.copy(serviceConnected = true) }
        requestTileUpdate()

        commandJob?.cancel()
        commandJob = serviceScope.launch {
            RecorderCoordinator.commands.collect { command ->
                handleCommand(command)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val state = RecorderCoordinator.state.value
        val config = RecorderCoordinator.config.value

        val eventPkg = event.packageName?.toString()
        val eventCls = event.className?.toString()

        if (!eventPkg.isNullOrBlank()) {
            lastEventPackageName = eventPkg
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !eventCls.isNullOrBlank()) {
            lastEventClassName = eventCls
        }

        if (state.status != RecordingStatus.RECORDING) return
        if (config.captureMode == CaptureMode.EVERY_SECOND) return

        val trigger = eventTypeName(event.eventType)
        debounceJob?.cancel()
        debounceJob = serviceScope.launch {
            delay(config.debounceMs.coerceAtLeast(50L))
            captureFrame(trigger = trigger, forceRecord = false)
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        stopRecording()
        RecorderCoordinator.updateState {
            it.copy(serviceConnected = false, status = RecordingStatus.IDLE)
        }
        requestTileUpdate()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleCommand(command: RecorderCommand) {
        when (command) {
            RecorderCommand.Start -> startRecording()
            RecorderCommand.Stop -> stopRecording()
            RecorderCommand.Pause -> pauseRecording()
            RecorderCommand.Resume -> resumeRecording()
            RecorderCommand.ToggleRecording -> {
                when (RecorderCoordinator.state.value.status) {
                    RecordingStatus.IDLE -> startRecording()
                    RecordingStatus.RECORDING, RecordingStatus.PAUSED -> stopRecording()
                }
            }
            RecorderCommand.ManualSnapshot -> {
                if (RecorderCoordinator.state.value.status != RecordingStatus.IDLE) {
                    serviceScope.launch {
                        captureFrame(trigger = "MANUAL", forceRecord = true)
                    }
                }
            }
            is RecorderCommand.UpdateConfig -> {
                applyServiceFlags(command.config)
                if (RecorderCoordinator.state.value.status == RecordingStatus.RECORDING) {
                    restartTickerIfNeeded(command.config)
                }
            }
        }
    }

    private fun applyServiceFlags(config: RecorderConfig) {
        val info = serviceInfo ?: return
        var flags = AccessibilityServiceInfo.DEFAULT or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if (config.includeNotImportantViews) {
            flags = flags or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
        info.flags = flags
        serviceInfo = info
    }

    private fun startRecording() {
        if (RecorderCoordinator.state.value.status != RecordingStatus.IDLE) return

        val now = System.currentTimeMillis()
        val config = RecorderCoordinator.config.value
        val idSlug = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now)) +
            "_" + UUID.randomUUID().toString().take(4)

        val meta = RecordingSessionMeta(
            id = idSlug,
            title = "Session ${FrameFormatter.formatDateTime(now)}",
            startedAtMs = now,
            captureMode = config.captureMode,
            intervalMs = config.intervalMs
        )

        activeMeta = meta
        recordedPackages.clear()
        lastWindows = null
        lastFingerprint = null
        frameCounter = 0
        skippedDuplicates = 0

        RecorderCoordinator.updateState {
            it.copy(
                status = RecordingStatus.RECORDING,
                activeSessionId = meta.id,
                startedAtMs = now,
                frameCount = 0,
                skippedDuplicates = 0,
                lastFrame = null
            )
        }

        serviceScope.launch {
            RecorderCoordinator.repository.createSession(meta)
            RecorderCoordinator.notifySessionsChanged()
            captureFrame(trigger = "SESSION_START", forceRecord = true)
        }

        restartTickerIfNeeded(config)
        updateRecordingNotification()
        requestTileUpdate()
    }

    private fun pauseRecording() {
        if (RecorderCoordinator.state.value.status != RecordingStatus.RECORDING) return
        tickerJob?.cancel()
        debounceJob?.cancel()
        RecorderCoordinator.updateState { it.copy(status = RecordingStatus.PAUSED) }
        updateRecordingNotification()
        requestTileUpdate()
    }

    private fun resumeRecording() {
        if (RecorderCoordinator.state.value.status != RecordingStatus.PAUSED) return
        RecorderCoordinator.updateState { it.copy(status = RecordingStatus.RECORDING) }
        restartTickerIfNeeded(RecorderCoordinator.config.value)
        updateRecordingNotification()
        requestTileUpdate()
    }

    private fun stopRecording() {
        tickerJob?.cancel()
        debounceJob?.cancel()
        tickerJob = null
        debounceJob = null

        val meta = activeMeta
        activeMeta = null

        if (meta != null) {
            val finishedMeta = meta.copy(
                endedAtMs = System.currentTimeMillis(),
                frameCount = frameCounter,
                packages = recordedPackages.toList()
            )
            serviceScope.launch {
                RecorderCoordinator.repository.updateMeta(finishedMeta)
                RecorderCoordinator.notifySessionsChanged()
            }
        }

        RecorderCoordinator.updateState {
            it.copy(
                status = RecordingStatus.IDLE,
                activeSessionId = null
            )
        }
        cancelRecordingNotification()
        requestTileUpdate()
    }

    private fun restartTickerIfNeeded(config: RecorderConfig) {
        tickerJob?.cancel()
        if (config.captureMode == CaptureMode.EVERY_SECOND || config.captureMode == CaptureMode.HYBRID) {
            val interval = config.intervalMs.coerceAtLeast(250L)
            tickerJob = serviceScope.launch {
                while (isActive) {
                    delay(interval)
                    if (RecorderCoordinator.state.value.status == RecordingStatus.RECORDING) {
                        captureFrame(
                            trigger = "INTERVAL_${interval}ms",
                            forceRecord = config.captureMode == CaptureMode.EVERY_SECOND && !config.skipDuplicateFrames
                        )
                    }
                }
            }
        }
    }

    private suspend fun captureFrame(trigger: String, forceRecord: Boolean) {
        val meta = activeMeta ?: return
        val config = RecorderCoordinator.config.value

        // Accessibility tree reads must run on the main thread
        val extractedWindows = AccessibilityNodeExtractor.extractWindows(
            windows = runCatching { windows }.getOrNull(),
            rootInActiveWindow = runCatching { rootInActiveWindow }.getOrNull(),
            config = config
        )

        if (extractedWindows.isEmpty()) return

        val activeWindow = extractedWindows.firstOrNull { it.isActive } ?: extractedWindows.first()
        val detectedPkg = activeWindow.root?.packageName
            ?: lastEventPackageName

        if (config.ignoreSelfPackage && detectedPkg == packageName && !forceRecord) {
            return
        }

        val now = System.currentTimeMillis()
        val previousWindowsSnapshot = lastWindows
        val previousFingerprint = lastFingerprint

        val computed = withContext(Dispatchers.Default) {
            val fingerprint = FrameDiffCalculator.computeFingerprint(extractedWindows)
            val isDuplicate = !forceRecord && config.skipDuplicateFrames && fingerprint == previousFingerprint
            if (isDuplicate) {
                null
            } else {
                val diff = FrameDiffCalculator.computeDiff(previousWindowsSnapshot, extractedWindows)
                val nodeCount = extractedWindows.sumOf { it.nodeCount() }
                Triple(fingerprint, diff, nodeCount)
            }
        }

        if (computed == null) {
            skippedDuplicates++
            RecorderCoordinator.updateState { it.copy(skippedDuplicates = skippedDuplicates) }
            return
        }

        val (fingerprint, diff, nodeCount) = computed
        frameCounter++
        lastWindows = extractedWindows
        lastFingerprint = fingerprint
        if (!detectedPkg.isNullOrBlank()) {
            recordedPackages.add(detectedPkg)
        }

        val frame = CapturedFrame(
            frameIndex = frameCounter,
            timestampMs = now,
            relativeMs = (now - meta.startedAtMs).coerceAtLeast(0L),
            trigger = trigger,
            activePackageName = detectedPkg,
            activeClassName = lastEventClassName,
            windows = extractedWindows,
            nodeCount = nodeCount,
            fingerprint = fingerprint,
            diff = diff
        )

        val updatedMeta = meta.copy(
            frameCount = frameCounter,
            packages = recordedPackages.toList()
        )
        activeMeta = updatedMeta

        RecorderCoordinator.repository.appendFrame(meta.id, frame, updatedMeta)
        RecorderCoordinator.updateState {
            it.copy(
                frameCount = frameCounter,
                lastPackageName = detectedPkg,
                lastFrame = frame
            )
        }
        RecorderCoordinator.notifySessionsChanged()
        updateRecordingNotification()
    }

    private fun updateRecordingNotification() {
        val state = RecorderCoordinator.state.value
        if (state.status == RecordingStatus.IDLE) {
            cancelRecordingNotification()
            return
        }

        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isPaused = state.status == RecordingStatus.PAUSED
        val pauseResumeAction = if (isPaused) {
            NotificationActionReceiver.ACTION_RESUME
        } else {
            NotificationActionReceiver.ACTION_PAUSE
        }
        val pauseResumeLabel = if (isPaused) "Resume" else "Pause"

        val pauseIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, NotificationActionReceiver::class.java).setAction(pauseResumeAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snapshotIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_SNAPSHOT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getBroadcast(
            this,
            3,
            Intent(this, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isPaused) "AccessRec Paused" else "AccessRec Recording"
        val pkgText = state.lastPackageName ?: "Waiting for screen..."
        val text = "${state.frameCount} frames • $pkgText"

        val notification = NotificationCompat.Builder(this, AccessRecApp.RECORDING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_record)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, pauseResumeLabel, pauseIntent)
            .addAction(0, "Snap", snapshotIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        runCatching {
            manager.notify(AccessRecApp.RECORDING_NOTIFICATION_ID, notification)
        }
    }

    private fun cancelRecordingNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(AccessRecApp.RECORDING_NOTIFICATION_ID)
    }

    private fun requestTileUpdate() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, AccessRecTileService::class.java)
            )
        }
    }

    private fun eventTypeName(eventType: Int): String = when (eventType) {
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "WINDOW_STATE"
        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "CONTENT_CHANGED"
        AccessibilityEvent.TYPE_WINDOWS_CHANGED -> "WINDOWS_CHANGED"
        AccessibilityEvent.TYPE_VIEW_SCROLLED -> "SCROLLED"
        AccessibilityEvent.TYPE_VIEW_CLICKED -> "CLICKED"
        AccessibilityEvent.TYPE_VIEW_FOCUSED -> "FOCUSED"
        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "TEXT_CHANGED"
        else -> "EVENT_$eventType"
    }
}
