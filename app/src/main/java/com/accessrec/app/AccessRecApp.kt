package com.accessrec.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.accessrec.app.data.storage.SessionRepository
import com.accessrec.app.service.RecorderCoordinator
import java.io.File

class AccessRecApp : Application() {

    lateinit var sessionRepository: SessionRepository
        private set

    override fun onCreate() {
        super.onCreate()
        sessionRepository = SessionRepository(File(filesDir, "sessions"))
        RecorderCoordinator.init(this, sessionRepository)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            RECORDING_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val RECORDING_CHANNEL_ID = "accessrec_recording"
        const val RECORDING_NOTIFICATION_ID = 1001
    }
}
