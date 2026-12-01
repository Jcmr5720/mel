package com.jcmr5720.mel.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jcmr5720.mel.net.controller.ControllerSession
import com.jcmr5720.mel.service.CameraService

/** Los PendingIntent explícitos son las únicas acciones admitidas. */
class MelActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            MelNotifications.ACTION_STOP_CAMERA -> CameraService.stop(context)
            MelNotifications.ACTION_DISCONNECT_CONTROLLER -> {
                ControllerSession.disconnect()
                MelNotifications.showController(context, false)
            }
        }
    }
}
