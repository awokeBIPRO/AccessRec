package com.accessrec.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_PAUSE -> RecorderCoordinator.sendCommand(RecorderCommand.Pause)
            ACTION_RESUME -> RecorderCoordinator.sendCommand(RecorderCommand.Resume)
            ACTION_SNAPSHOT -> RecorderCoordinator.sendCommand(RecorderCommand.ManualSnapshot)
            ACTION_STOP -> RecorderCoordinator.sendCommand(RecorderCommand.Stop)
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.accessrec.app.ACTION_PAUSE"
        const val ACTION_RESUME = "com.accessrec.app.ACTION_RESUME"
        const val ACTION_SNAPSHOT = "com.accessrec.app.ACTION_SNAPSHOT"
        const val ACTION_STOP = "com.accessrec.app.ACTION_STOP"
    }
}
