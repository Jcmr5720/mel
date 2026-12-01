package com.jcmr5720.mel

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.jcmr5720.mel.ui.camera.CameraModeScreen
import com.jcmr5720.mel.ui.controller.ControllerModeScreen
import com.jcmr5720.mel.ui.gallery.GalleryScreen
import com.jcmr5720.mel.ui.main.MainScreen
import com.jcmr5720.mel.notification.MelNotifications
import com.jcmr5720.mel.net.controller.ControllerSession

@Composable
fun MainNavigation(initialMode: String? = null) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val backStack = rememberNavBackStack(Main)
  val sharedControllerConnection = remember { ControllerSession.get(context.applicationContext) }

  LaunchedEffect(initialMode) {
    when (initialMode) {
      MelNotifications.MODE_CAMERA -> if (backStack.lastOrNull() != CameraMode) backStack.add(CameraMode)
      MelNotifications.MODE_CONTROLLER -> if (backStack.lastOrNull() != ControllerMode) backStack.add(ControllerMode)
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          MainScreen(
            onItemClick = { navKey -> backStack.add(navKey) },
            modifier = Modifier.fillMaxSize()
          )
        }
        entry<CameraMode> {
          CameraModeScreen(
            onBackClick = { backStack.removeLastOrNull() },
            modifier = Modifier.fillMaxSize()
          )
        }
        entry<ControllerMode> {
          ControllerModeScreen(
            controllerConnection = sharedControllerConnection,
            onGalleryClick = { backStack.add(GalleryMode) },
            onBackClick = { backStack.removeLastOrNull() },
            modifier = Modifier.fillMaxSize()
          )
        }
        entry<GalleryMode> {
          GalleryScreen(
            controllerConnection = sharedControllerConnection,
            onBackClick = { backStack.removeLastOrNull() },
            modifier = Modifier.fillMaxSize()
          )
        }
      },
  )
}
