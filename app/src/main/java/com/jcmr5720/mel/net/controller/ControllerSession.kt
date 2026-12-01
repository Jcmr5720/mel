package com.jcmr5720.mel.net.controller

import android.content.Context

/** Conexión compartida por la interfaz y el botón de la notificación. */
object ControllerSession {
    @Volatile private var instance: ControllerConnection? = null

    fun get(context: Context): ControllerConnection =
        instance ?: synchronized(this) {
            instance ?: ControllerConnection(context.applicationContext).also { instance = it }
        }

    fun disconnect() {
        instance?.disconnect()
    }
}
