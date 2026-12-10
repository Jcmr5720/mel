package com.jcmr5720.mel.service

import org.junit.Assert.*
import org.junit.Test

class OwnerDeviceHealthTest {
    @Test fun invalidBatteryReadingsRemainUnknown() {
        assertNull(OwnerDeviceHealth.batteryPercent(-1, 100))
        assertNull(OwnerDeviceHealth.batteryPercent(10, 0))
        assertNull(OwnerDeviceHealth.batteryPercent(101, 100))
        assertEquals(50, OwnerDeviceHealth.batteryPercent(1, 2))
    }

    @Test fun temperaturesAreConvertedWithoutInventingReadings() {
        assertNull(OwnerDeviceHealth.batteryTemperature(null))
        assertNull(OwnerDeviceHealth.batteryTemperature(Int.MIN_VALUE))
        assertEquals(37.5f, OwnerDeviceHealth.batteryTemperature(375)!!, 0f)
    }

    @Test fun batteryWarningRequiresKnownDischargingStatus() {
        val health = OwnerDeviceHealth(15, false, null, null, null, null)
        assertTrue(health.lowBattery)
        assertFalse(health.copy(charging = true).lowBattery)
        assertFalse(health.copy(charging = null).lowBattery)
        assertFalse(health.copy(batteryPercent = 16).lowBattery)
    }

    @Test fun storageAndThermalWarningsRespectBoundaries() {
        val health = OwnerDeviceHealth(null, null, null, 512L * 1024 * 1024, 2, null)
        assertFalse(health.lowStorage)
        assertFalse(health.thermalWarning)
        assertTrue(health.copy(freeBytes = 0L).lowStorage)
        assertTrue(health.copy(thermalStatus = 3).thermalWarning)
        assertFalse(health.copy(freeBytes = null).lowStorage)
        assertFalse(health.copy(thermalStatus = null).thermalWarning)
    }
}
