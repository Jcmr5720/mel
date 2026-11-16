package com.jcmr5720.mel.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessProtocolTest {
    private val client = "c2c9d1a8-07c2-4bfe-a91f-a76854df11a0"
    private val token = "a".repeat(43)

    @Test fun parsesValidPin() {
        assertEquals(
            AccessProtocol.Attempt.Pin(client, "001234"),
            AccessProtocol.parse("AUTH_PIN:$client:001234")
        )
    }

    @Test fun parsesPairedDeviceToken() {
        assertEquals(
            AccessProtocol.Attempt.Token(client, token),
            AccessProtocol.parse("AUTH_TOKEN:$client:$token")
        )
    }

    @Test fun rejectsMalformedAuthorization() {
        assertNull(AccessProtocol.parse("AUTH:123456"))
        assertNull(AccessProtocol.parse("AUTH_TOKEN:$client:invalid"))
        assertNull(AccessProtocol.parse("AUTH_PIN:$client:12345"))
        assertNull(AccessProtocol.parse("AUTH_PIN:forged:123456"))
        assertNull(AccessProtocol.parse("AUTH_PIN:$client:123456:extra"))
        assertNull(AccessProtocol.parse("x".repeat(129)))
    }

    @Test fun limiterBlocksAcrossConnectionsAndExpires() {
        val limiter = AuthRateLimiter(maxFailures = 3, windowMs = 60_000)
        assertFalse(limiter.isBlocked("192.168.0.2", 1_000))
        assertFalse(limiter.recordFailure("192.168.0.2", 1_000))
        assertFalse(limiter.recordFailure("192.168.0.2", 1_100))
        assertTrue(limiter.recordFailure("192.168.0.2", 1_200))
        assertTrue(limiter.isBlocked("192.168.0.2", 30_000))
        assertFalse(limiter.isBlocked("192.168.0.3", 30_000))
        assertFalse(limiter.isBlocked("192.168.0.2", 61_001))
    }

    @Test fun limiterCanResetAfterAuthorizedSession() {
        val limiter = AuthRateLimiter(maxFailures = 2)
        limiter.recordFailure("10.0.0.2", 100)
        limiter.clear("10.0.0.2")
        assertFalse(limiter.isBlocked("10.0.0.2", 100))
    }
}
