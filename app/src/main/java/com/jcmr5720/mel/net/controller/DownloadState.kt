package com.jcmr5720.mel.net.controller

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Pending(val name: String) : DownloadState
    data class Receiving(val name: String, val progress: Float) : DownloadState
    data class Succeeded(val name: String, val uri: android.net.Uri? = null) : DownloadState
    data class Failed(val name: String, val reason: String) : DownloadState

    val activeName: String?
        get() = when (this) {
            is Pending -> name
            is Receiving -> name
            else -> null
        }
}
