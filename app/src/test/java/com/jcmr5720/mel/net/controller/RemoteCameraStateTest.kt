package com.jcmr5720.mel.net.controller

import org.junit.Assert.*
import org.junit.Test

class RemoteCameraStateTest {
    @Test fun invalidZoomAndExposureCannotCorruptState() {
        val state = RemoteCameraState()
        state.applyStatus("ZOOM_LIMITS:0.5:5.0")
        state.applyStatus("ZOOM_VAL:2.0")
        state.applyStatus("ZOOM_LIMITS:NaN:Infinity")
        state.applyStatus("ZOOM_VAL:NaN")
        assertEquals(0.5f to 5f, state.zoomLimits.value)
        assertEquals(2f, state.currentZoom.value, 0f)
        state.applyStatus("EXPOSURE_RANGE:-3:3:9")
        state.applyStatus("EXPOSURE_RANGE:4:-4:0")
        assertEquals(-3 to 3, state.exposureRange.value)
        assertEquals(3, state.exposureValue.value)
        state.applyStatus("EXPOSURE_RANGE:0:0:0")
        assertEquals(0 to 0, state.exposureRange.value)
    }

    @Test fun recordStateAndSessionResetAreExplicit() {
        val state = RemoteCameraState()
        state.applyStatus("RECORD_STARTED")
        assertTrue(state.isRecording.value)
        state.applyStatus("RECORD_IDLE")
        assertFalse(state.isRecording.value)
        state.applyStatus("RECORD_STARTED")
        state.applyStatus("TORCH_STATE:true")
        state.applyStatus("TIMER:5")
        state.reset()
        assertFalse(state.isRecording.value)
        assertFalse(state.isTorchOn.value)
        assertEquals(0, state.timerRemaining.value)
    }

    @Test fun invalidAndDuplicateGalleryEntriesAreIgnored() {
        val state = RemoteCameraState()
        state.applyStatus("GALLERY_LIST:a.jpg|10|image/jpeg,a.jpg|10|image/jpeg,../x.mp4|6|video/mp4,b.mp4|-1|video/mp4")
        assertEquals(listOf("a.jpg"), state.galleryFiles.value.map { it.name })
    }

    @Test fun onlyActiveTransfersBlockAnotherDownload() {
        assertEquals("a.jpg", DownloadState.Pending("a.jpg").activeName)
        assertEquals("a.jpg", DownloadState.Receiving("a.jpg", 0.5f).activeName)
        assertNull(DownloadState.Succeeded("a.jpg").activeName)
        assertNull(DownloadState.Failed("a.jpg", "network").activeName)
    }
    @Test fun additiveMetadataKeepsLegacyProtocolAndValidatesNames() {
        val state = RemoteCameraState()
        state.applyStatus("GALLERY_LIST:a.jpg|10|image/jpeg,b.mp4|20|video/mp4")
        state.applyStatus("GALLERY_META:b.mp4|1796660000000|18000,../x.mp4|1|6")
        assertEquals(18000L, state.galleryFiles.value.last().durationMillis!!)
        assertNull(state.galleryFiles.value.first().durationMillis)
        state.applyStatus("GALLERY_ERROR")
        assertTrue(state.galleryError.value)
        state.applyStatus("GALLERY_LIST:")
        assertFalse(state.galleryError.value)
    }

    @Test fun remoteAspectAndRecordingDurationResetWithSession() {
        val state = RemoteCameraState()
        state.applyStatus("ASPECT:16:9")
        state.applyStatus("RECORD_STARTED")
        state.applyStatus("RECORD_SECONDS:27")
        assertEquals("16:9", state.aspect.value)
        assertEquals(27L, state.recordingSeconds.value)
        state.reset()
        assertNull(state.aspect.value)
        assertEquals(0L, state.recordingSeconds.value)
        assertEquals(-1, state.batteryLevel.value)
    }
}
