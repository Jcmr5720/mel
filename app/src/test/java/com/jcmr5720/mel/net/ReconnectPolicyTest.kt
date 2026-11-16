package com.jcmr5720.mel.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReconnectPolicyTest {
    @Test fun attemptsUseBoundedBackoff() {
        assertEquals(0L, ReconnectPolicy.nextDelayMillis(0))
        assertEquals(800L, ReconnectPolicy.nextDelayMillis(1))
        assertEquals(1_800L, ReconnectPolicy.nextDelayMillis(2))
        assertEquals(3_500L, ReconnectPolicy.nextDelayMillis(3))
        assertNull(ReconnectPolicy.nextDelayMillis(4))
        assertNull(ReconnectPolicy.nextDelayMillis(-1))
        assertEquals(4, ReconnectPolicy.MAX_AUTOMATIC_ATTEMPTS)
    }
}
