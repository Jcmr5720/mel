package com.jcmr5720.mel.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jcmr5720.mel.MainActivity

/** Acciones visibles en el panel de notificaciones. No inicia una cámara a escondidas. */
object MelNotifications {
    const val EXTRA_OPEN_MODE = "mel_open_mode"
    const val MODE_CAMERA = "camera"
    const val MODE_CONTROLLER = "controller"
    const val ACTION_STOP_CAMERA = "com.jcmr5720.mel.STOP_CAMERA"
    const val ACTION_DISCONNECT_CONTROLLER = "com.jcmr5720.mel.DISCONNECT_CONTROLLER"
    const val CAMERA_FOREGROUND_ID = 2001
    const val CAMERA_IDLE_ID = 2002
    const val CONTROLLER_ID = 2003
    const val CHANNEL = "mel_controls"

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager(context).createNotificationChannel(
                NotificationChannel(CHANNEL, "Controles de Mel", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Conectar y desconectar la cámara desde las notificaciones"
                }
            )
        }
    }

    private fun openApp(context: Context, mode: String, id: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_MODE, mode)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun action(context: Context, name: String, id: Int): PendingIntent {
        val intent = Intent(context, MelActionReceiver::class.java).setAction(name)
        return PendingIntent.getBroadcast(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cameraForeground(context: Context, connected: Boolean): Notification {
        createChannel(context)
        return NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle("Mel · Cámara encendida")
            .setContentText(if (connected) "Control conectado" else "Esperando controlador")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(openApp(context, MODE_CAMERA, 31))
            .addAction(0, "Desconectar", action(context, ACTION_STOP_CAMERA, 32))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    fun markCameraStarted(context: Context) {
        context.getSharedPreferences("mel_ui", Context.MODE_PRIVATE)
            .edit().putBoolean("used_camera", true).apply()
        manager(context).cancel(CAMERA_IDLE_ID)
        manager(context).cancel(CONTROLLER_ID)
    }

    fun showCameraIdle(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return
        createChannel(context)
        manager(context).notify(
            CAMERA_IDLE_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Mel · Cámara desconectada")
                .setContentText("Conecta cuando quieras usar el trípode")
                .setContentIntent(openApp(context, MODE_CAMERA, 33))
                .addAction(0, "Conectar", openApp(context, MODE_CAMERA, 34))
                .setOnlyAlertOnce(true)
                .setAutoCancel(false)
                .build()
        )
    }

    fun showCameraIdleIfUsed(context: Context) {
        if (context.getSharedPreferences("mel_ui", Context.MODE_PRIVATE)
                .getBoolean("used_camera", false)) showCameraIdle(context)
    }

    fun showController(context: Context, connected: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return
        createChannel(context)
        manager(context).cancel(CAMERA_IDLE_ID)
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(if (connected) "Mel · Control conectado" else "Mel · Control desconectado")
            .setContentText(if (connected) "Controlando la cámara" else "Pulsa conectar para buscar tu cámara")
            .setContentIntent(openApp(context, MODE_CONTROLLER, 35))
            .setOnlyAlertOnce(true)
            .setOngoing(connected)
        if (connected) {
            builder.addAction(0, "Desconectar", action(context, ACTION_DISCONNECT_CONTROLLER, 36))
        } else {
            builder.addAction(0, "Conectar", openApp(context, MODE_CONTROLLER, 37))
        }
        manager(context).notify(CONTROLLER_ID, builder.build())
    }

    fun clearController(context: Context) {
        manager(context).cancel(CONTROLLER_ID)
    }
}
