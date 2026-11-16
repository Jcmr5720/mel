package com.jcmr5720.mel.camera

import org.junit.Assert.*
import org.junit.Test

class CameraControlsTest {
    @Test fun centeredTapRemainsCentered() {
        for (rotation in listOf(0, 90, 180, 270, 360)) {
            assertEquals(0.5f to 0.5f, CameraControls.sensorPoint(0.5f, 0.5f, rotation))
        }
    }
    @Test fun cornerTapRotatesCorrectly() {
        assertEquals(0.2f to 0.7f, CameraControls.sensorPoint(0.3f, 0.2f, 90))
        assertEquals(0.7f to 0.8f, CameraControls.sensorPoint(0.3f, 0.2f, 180))
        assertEquals(0.8f to 0.3f, CameraControls.sensorPoint(0.3f, 0.2f, 270))
    }
    @Test fun touchIsClamped() {
        assertEquals(0f to 1f, CameraControls.sensorPoint(-10f, 4f, 0))
    }
    @Test fun allowedTimersOnly() {
        assertEquals(3, CameraControls.safeTimer(3))
        assertNull(CameraControls.safeTimer(-1))
        assertNull(CameraControls.safeTimer(60))
    }
    @Test fun exposureCannotExceedHardwareRange() {
        assertEquals(-2, CameraControls.safeExposure(-2, -4, 4))
        assertNull(CameraControls.safeExposure(5, -4, 4))
        assertNull(CameraControls.safeExposure(0, 0, -1))
    }
}
