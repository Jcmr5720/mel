package com.jcmr5720.mel.camera.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureProfileTest {
    @Test fun defaultAndUnknownPreferenceKeepExistingQuality() {
        assertEquals(CaptureProfile.MAXIMUM, CaptureProfile.fromStored(null))
        assertEquals(CaptureProfile.MAXIMUM, CaptureProfile.fromStored("invalid"))
    }

    @Test fun storedProfilesRoundTrip() {
        CaptureProfile.entries.forEach { profile ->
            assertEquals(profile, CaptureProfile.fromStored(profile.name))
        }
    }

    @Test fun videoFallbacksAreOrderedAndBounded() {
        assertEquals(listOf(2160, 1080, 720, 480), CaptureProfile.MAXIMUM.videoHeights)
        assertEquals(listOf(1080, 720, 480), CaptureProfile.BALANCED.videoHeights)
        assertEquals(listOf(720, 480), CaptureProfile.LIGHT.videoHeights)
        CaptureProfile.entries.forEach {
            assertTrue(it.videoHeights.zipWithNext().all { (higher, lower) -> higher > lower })
        }
    }

    @Test fun lightModePrioritizesPhotoLatency() {
        assertTrue(CaptureProfile.MAXIMUM.prioritizePhotoQuality)
        assertTrue(CaptureProfile.BALANCED.prioritizePhotoQuality)
        assertFalse(CaptureProfile.LIGHT.prioritizePhotoQuality)
    }
}
