package com.jcmr5720.mel.service

import org.junit.Assert.*
import org.junit.Test

class OwnerStorageSamplerTest {
    private val gib = 1024L * 1024 * 1024

    @Test fun healthyStorageUsesLongerInterval() {
        val s = OwnerStorageSampler()
        var calls = 0
        fun query(): Long { calls++; return 2 * gib }
        assertEquals(2 * gib, s.read(0, false, ::query))
        s.read(5000, false, ::query)
        s.read(10000, false, ::query)
        assertEquals(1, calls)
        s.read(15000, false, ::query)
        assertEquals(2, calls)
    }

    @Test fun recordingUsesFiveSeconds() {
        val s = OwnerStorageSampler()
        s.read(0, false) { 2 * gib }
        assertEquals(gib, s.read(5000, true) { gib })
    }

    @Test fun nearThresholdRefreshesQuickly() {
        val s = OwnerStorageSampler()
        s.read(0, false) { gib - 1 }
        assertEquals(0L, s.read(5000, false) { 0L })
    }

    @Test fun missingDataIsRetried() {
        val s = OwnerStorageSampler()
        s.read(0, false) { null }
        assertEquals(gib, s.read(5000, false) { gib })
    }

    @Test fun failedRefreshDoesNotKeepStaleValue() {
        val s = OwnerStorageSampler()
        s.read(0, false) { 2 * gib }
        assertNull(s.read(15000, false) { null })
    }

    @Test fun negativeValuesAreUnknown() {
        assertNull(OwnerStorageSampler().read(0, false) { -1L })
    }

    @Test fun backwardClockForcesRefresh() {
        val s = OwnerStorageSampler()
        s.read(10000, false) { 2 * gib }
        assertEquals(gib, s.read(0, false) { gib })
    }

    @Test fun newLifecycleStartsWithFreshReading() {
        OwnerStorageSampler().read(0, false) { 2 * gib }
        assertEquals(0L, OwnerStorageSampler().read(1000, false) { 0L })
    }
}
