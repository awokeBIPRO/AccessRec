package com.accessrec.app.data.storage

import com.accessrec.app.data.format.FrameFormatter
import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.RecordingSession
import com.accessrec.app.data.model.RecordingSessionMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * File-backed repository storing each recording session in its own folder:
 * - `sessions/<id>/meta.json`
 * - `sessions/<id>/frames.jsonl` (one JSON object per line for fast append during recording)
 */
class SessionRepository(private val sessionsRootDir: File) {

    private val json = FrameFormatter.compactJson

    init {
        if (!sessionsRootDir.exists()) {
            sessionsRootDir.mkdirs()
        }
    }

    private fun sessionDir(sessionId: String): File = File(sessionsRootDir, sessionId)
    private fun metaFile(sessionId: String): File = File(sessionDir(sessionId), "meta.json")
    private fun framesFile(sessionId: String): File = File(sessionDir(sessionId), "frames.jsonl")

    suspend fun createSession(meta: RecordingSessionMeta) = withContext(Dispatchers.IO) {
        val dir = sessionDir(meta.id)
        if (!dir.exists()) dir.mkdirs()
        metaFile(meta.id).writeText(json.encodeToString(meta))
        framesFile(meta.id).writeText("")
    }

    suspend fun appendFrame(sessionId: String, frame: CapturedFrame, updatedMeta: RecordingSessionMeta) =
        withContext(Dispatchers.IO) {
            val dir = sessionDir(sessionId)
            if (!dir.exists()) dir.mkdirs()
            val line = json.encodeToString(frame) + "\n"
            framesFile(sessionId).appendText(line)
            metaFile(sessionId).writeText(json.encodeToString(updatedMeta))
        }

    suspend fun updateMeta(meta: RecordingSessionMeta) = withContext(Dispatchers.IO) {
        val dir = sessionDir(meta.id)
        if (!dir.exists()) dir.mkdirs()
        metaFile(meta.id).writeText(json.encodeToString(meta))
    }

    suspend fun listSessions(): List<RecordingSessionMeta> = withContext(Dispatchers.IO) {
        val dirs = sessionsRootDir.listFiles { f -> f.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir ->
            val mf = File(dir, "meta.json")
            if (!mf.exists()) return@mapNotNull null
            runCatching { json.decodeFromString<RecordingSessionMeta>(mf.readText()) }.getOrNull()
        }.sortedByDescending { it.startedAtMs }
    }

    suspend fun loadSession(sessionId: String): RecordingSession? = withContext(Dispatchers.IO) {
        val mf = metaFile(sessionId)
        if (!mf.exists()) return@withContext null
        val meta = runCatching { json.decodeFromString<RecordingSessionMeta>(mf.readText()) }
            .getOrNull() ?: return@withContext null

        val ff = framesFile(sessionId)
        val frames = if (ff.exists()) {
            ff.useLines { lines ->
                lines.filter { it.isNotBlank() }
                    .mapNotNull { line ->
                        runCatching { json.decodeFromString<CapturedFrame>(line) }.getOrNull()
                    }
                    .toList()
            }
        } else {
            emptyList()
        }
        RecordingSession(meta = meta, frames = frames)
    }

    suspend fun loadFrame(sessionId: String, frameIndex: Int): CapturedFrame? =
        withContext(Dispatchers.IO) {
            val ff = framesFile(sessionId)
            if (!ff.exists()) return@withContext null
            ff.useLines { lines ->
                lines.filter { it.isNotBlank() }
                    .mapNotNull { line ->
                        runCatching { json.decodeFromString<CapturedFrame>(line) }.getOrNull()
                    }
                    .firstOrNull { it.frameIndex == frameIndex }
            }
        }

    suspend fun deleteSession(sessionId: String): Boolean = withContext(Dispatchers.IO) {
        sessionDir(sessionId).deleteRecursively()
    }

    suspend fun exportSessionToFile(sessionId: String, exportDir: File): File? =
        withContext(Dispatchers.IO) {
            val session = loadSession(sessionId) ?: return@withContext null
            if (!exportDir.exists()) exportDir.mkdirs()
            val outFile = File(exportDir, "AccessRec_${session.meta.id}.json")
            outFile.writeText(FrameFormatter.toSessionJson(session))
            outFile
        }
}
