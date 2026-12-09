package com.accessrec.app

import com.accessrec.app.data.model.CaptureMode
import com.accessrec.app.data.model.CapturedFrame
import com.accessrec.app.data.model.RecordingSessionMeta
import com.accessrec.app.data.storage.SessionRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun createAppendLoadExportAndDeleteSession() = runTest {
        val repo = SessionRepository(tempFolder.newFolder("sessions"))
        val meta = RecordingSessionMeta(
            id = "20261209_120000_abcd",
            title = "Test Session",
            startedAtMs = 1000L,
            captureMode = CaptureMode.HYBRID,
            intervalMs = 1000L
        )

        repo.createSession(meta)

        val frame1 = CapturedFrame(
            frameIndex = 1,
            timestampMs = 1000L,
            relativeMs = 0L,
            trigger = "SESSION_START",
            activePackageName = "com.example.one",
            nodeCount = 5
        )
        val frame2 = CapturedFrame(
            frameIndex = 2,
            timestampMs = 2000L,
            relativeMs = 1000L,
            trigger = "INTERVAL_1000ms",
            activePackageName = "com.example.two",
            nodeCount = 8
        )

        repo.appendFrame(meta.id, frame1, meta.copy(frameCount = 1, packages = listOf("com.example.one")))
        repo.appendFrame(
            meta.id,
            frame2,
            meta.copy(frameCount = 2, packages = listOf("com.example.one", "com.example.two"))
        )

        val listed = repo.listSessions()
        assertEquals(1, listed.size)
        assertEquals(2, listed.first().frameCount)

        val loaded = repo.loadSession(meta.id)
        assertNotNull(loaded)
        assertEquals(2, loaded!!.frames.size)
        assertEquals("com.example.two", loaded.frames[1].activePackageName)

        val singleFrame = repo.loadFrame(meta.id, 2)
        assertNotNull(singleFrame)
        assertEquals(8, singleFrame!!.nodeCount)

        val exported = repo.exportSessionToFile(meta.id, tempFolder.newFolder("exports"))
        assertNotNull(exported)
        assertTrue(exported!!.exists())
        assertTrue(exported.readText().contains("com.example.two"))

        assertTrue(repo.deleteSession(meta.id))
        assertNull(repo.loadSession(meta.id))
    }
}
