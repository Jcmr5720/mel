package com.jcmr5720.mel.ui.controller.discovery

import org.junit.Assert.*
import org.junit.Test

class ManualConnectionTest {
    @Test fun checksAllFourOctets() {
        assertTrue(validIpv4("192.168.1.20"))
        assertTrue(validIpv4("10.0.0.1"))
        for (bad in listOf("256.1.1.1", "192.168.1", "192.168..1", "-1.0.0.1", "1.1.1.1.1", "a.1.1.1")) {
            assertFalse(bad, validIpv4(bad))
        }
    }
}
