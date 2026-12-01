package com.jcmr5720.mel.ui.controller

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.jcmr5720.mel.net.controller.ControllerConnection
import com.jcmr5720.mel.ui.controller.discovery.CameraPicker
import com.jcmr5720.mel.ui.controller.viewfinder.ConnectedViewfinder

/** Navigation only: the discovery screen and the active viewfinder own their respective UI state. */
@Composable
fun ControllerModeScreen(
    controllerConnection: ControllerConnection,
    onGalleryClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connection by controllerConnection.connectionStatus.collectAsState()
    val leave = {
        controllerConnection.disconnect()
        onBackClick()
    }

    BackHandler(onBack = leave)
    DisposableEffect(controllerConnection) { controllerConnection.enableAutoReconnect(); onDispose {} }

    if (connection == ControllerConnection.ConnectionState.Connected) {
        ConnectedViewfinder(controllerConnection, onGalleryClick, leave, modifier)
    } else {
        CameraPicker(controllerConnection, connection, leave, modifier)
    }
}
