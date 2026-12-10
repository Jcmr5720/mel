package com.jcmr5720.mel.camera.engine

import android.media.MediaCodecList
import android.media.MediaFormat

/** Read-only local inventory: no camera, microphone or encoder is opened. */
internal object OwnerCodecDiagnostics {
    fun read(): Map<String, OwnerCodecSupport> {
        val codecs = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        }.getOrNull()
        return listOf("H.264" to MediaFormat.MIMETYPE_VIDEO_AVC,
            "H.265" to MediaFormat.MIMETYPE_VIDEO_HEVC).associate { (label, mime) ->
            val encoders = runCatching {
                codecs?.filter { codec ->
                    codec.isEncoder && !codec.isAlias &&
                        codec.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }?.map { it.isHardwareAccelerated to it.isSoftwareOnly }
            }.getOrNull()
            label to OwnerCodecSupport.classify(encoders)
        }
    }
}
