package com.jcmr5720.mel.camera.engine

import org.junit.Assert.*
import org.junit.Test

class OwnerOpticsTest {
    @Test fun zoomIsClampedToLensLimits() {
        assertEquals(.5f, OwnerOptics.validZoom(.1f, .5f..8f)!!, 0f)
        assertEquals(8f, OwnerOptics.validZoom(20f, .5f..8f)!!, 0f)
        assertEquals(2f, OwnerOptics.validZoom(2f, .5f..8f)!!, 0f)
    }

    @Test fun invalidZoomIsRejected() {
        assertNull(OwnerOptics.validZoom(Float.NaN, 1f..5f))
        assertNull(OwnerOptics.validZoom(2f, null))
        assertNull(OwnerOptics.validZoom(2f, 0f..5f))
        assertNull(OwnerOptics.validZoom(2f, 5f..1f))
    }

    @Test fun exposureRespectsLimitsAndUnavailableControls() {
        assertEquals(-2, OwnerOptics.validExposure(-9, -2..3))
        assertEquals(3, OwnerOptics.validExposure(9, -2..3))
        assertEquals(0, OwnerOptics.validExposure(0, -2..3))
        assertNull(OwnerOptics.validExposure(0, null))
        assertNull(OwnerOptics.validExposure(0, 3..-2))
    }
}
