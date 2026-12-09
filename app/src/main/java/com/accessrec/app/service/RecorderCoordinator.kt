package com.accessrec.app.service

import android.content.Context
import android.content.SharedPreferences
import com.accessrec.app.data.format.FrameFormatter
import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.RecorderConfig
import com.accessrec.app.data.storage.SessionRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString

enum class RecordingStatus {
    IDLE,
    RECORDING,
    PAUSED
}

data class RecorderState(
    val serviceConnected: Boolean = false,
    val status: RecordingStatus = RecordingStatus.IDLE,
    val activeSessionId: String? = null,
    val startedAtMs: Long = 0L,
    val frameCount: Int = 0,
    val skippedDuplicates: Int = 0,
    val lastPackageName: String? = null,
    val lastFrame: CapturedFrame? = null
)

sealed interface RecorderCommand {
    data object Start : RecorderCommand
    data object Stop : RecorderCommand
    data object Pause : RecorderCommand
    data object Resume : RecorderCommand
    data object ToggleRecording : RecorderCommand
    data object ManualSnapshot : RecorderCommand
    data class UpdateConfig(val config: RecorderConfig) : RecorderCommand
}

object RecorderCoordinator {

    private const val PREFS_NAME = "accessrec_prefs"
    private const val KEY_CONFIG = "recorder_config"

    private lateinit var prefs: SharedPreferences
    lateinit var repository: SessionRepository
        private set

    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private val _config = MutableStateFlow(RecorderConfig())
    val config: StateFlow<RecorderConfig> = _config.asStateFlow()

    private val _commands = MutableSharedFlow<RecorderCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<RecorderCommand> = _commands.asSharedFlow()

    private val _sessionsVersion = MutableStateFlow(0L)
    val sessionsVersion: StateFlow<Long> = _sessionsVersion.asStateFlow()

    fun init(context: Context, sessionRepository: SessionRepository) {
        repository = sessionRepository
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedJson = prefs.getString(KEY_CONFIG, null)
        if (!savedJson.isNullOrBlank()) {
            runCatching {
                FrameFormatter.compactJson.decodeFromString<RecorderConfig>(savedJson)
            }.getOrNull()?.let { _config.value = it }
        }
    }

    fun updateConfig(newConfig: RecorderConfig) {
        _config.value = newConfig
        if (::prefs.isInitialized) {
            prefs.edit()
                .putString(KEY_CONFIG, FrameFormatter.compactJson.encodeToString(newConfig))
                .apply()
        }
        _commands.tryEmit(RecorderCommand.UpdateConfig(newConfig))
    }

    fun sendCommand(command: RecorderCommand) {
        _commands.tryEmit(command)
    }

    internal fun updateState(transform: (RecorderState) -> RecorderState) {
        _state.value = transform(_state.value)
    }

    internal fun notifySessionsChanged() {
        _sessionsVersion.value = System.currentTimeMillis()
    }
}
