package com.jcmr5720.mel.ui.components

import com.jcmr5720.mel.R
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wifi
import com.jcmr5720.mel.theme.*
import kotlinx.coroutines.delay

internal data class LocalNetwork(val wifi: Boolean, val internet: Boolean, val address: String?)

internal fun readLocalNetwork(context: Context): LocalNetwork {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val wifiNetwork = manager.allNetworks.firstOrNull {
        manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
    val capabilities = wifiNetwork?.let { manager.getNetworkCapabilities(it) }
    val internet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    val address = wifiNetwork?.let { manager.getLinkProperties(it) }?.linkAddresses
        ?.firstOrNull { it.address is java.net.Inet4Address }?.address?.hostAddress
    return LocalNetwork(wifiNetwork != null, internet, address)
}

@Composable
internal fun rememberLocalNetwork(): LocalNetwork {
    val context = LocalContext.current.applicationContext
    return produceState(readLocalNetwork(context), context) {
        while (true) {
            value = readLocalNetwork(context)
            delay(2000)
        }
    }.value
}

@Composable
internal fun MelConnectionStatus(network: LocalNetwork, detailed: Boolean = false) {
    val text = when {
        !network.wifi -> "Wi-Fi local no disponible"
        detailed && network.internet -> "Wi-Fi local · Con internet"
        detailed -> "Wi-Fi local · Sin internet"
        else -> "Wi-Fi local activa"
    }
    StatusPill(text, melIcon(R.drawable.mel_icon_wifi), if (network.wifi) NeonCyan else Warning)
}
