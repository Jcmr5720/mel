package com.jcmr5720.mel.camera.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerCodecSupportTest {
    @Test fun classifiesDeviceDeclarations() {
        val cases = listOf(
            null to OwnerCodecSupport.UNKNOWN,
            emptyList<Pair<Boolean, Boolean>>() to OwnerCodecSupport.UNAVAILABLE,
            listOf(false to true) to OwnerCodecSupport.SOFTWARE,
            listOf(false to true, true to false) to OwnerCodecSupport.HARDWARE,
            listOf(false to false) to OwnerCodecSupport.UNSPECIFIED,
            listOf(true to true) to OwnerCodecSupport.UNSPECIFIED,
            listOf(false to true, false to false) to OwnerCodecSupport.UNSPECIFIED
        )
        cases.forEach { (input, expected) ->
            assertEquals(expected, OwnerCodecSupport.classify(input))
        }
    }
}
