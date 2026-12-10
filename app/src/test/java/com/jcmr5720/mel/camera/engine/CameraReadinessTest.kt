package com.jcmr5720.mel.camera.engine

import com.jcmr5720.mel.camera.engine.CameraReadiness.State
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraReadinessTest {
    @Test fun sensorAloneIsNotReady() {
        val readiness = CameraReadiness()
        assertEquals(State.WAITING, readiness.onSensor(true, false))
        assertEquals(State.READY, readiness.onFrame())
    }

    @Test fun frameBeforeSensorIsNotReady() {
        val readiness = CameraReadiness()
        assertEquals(State.WAITING, readiness.onFrame())
        assertEquals(State.READY, readiness.onSensor(true, false))
    }

    @Test fun initialClosedStateIsNotAnInterruption() {
        val readiness = CameraReadiness()
        assertEquals(State.WAITING, readiness.onSensor(false, false))
        assertEquals(State.WAITING, readiness.onSensor(true, false))
    }

    @Test fun sensorLossIsTerminal() {
        val readiness = CameraReadiness()
        readiness.onSensor(true, false)
        readiness.onFrame()
        assertEquals(State.INTERRUPTED, readiness.onSensor(false, false))
        assertEquals(State.INTERRUPTED, readiness.onSensor(true, false))
        assertEquals(State.INTERRUPTED, readiness.onFrame())
    }

    @Test fun cameraErrorIsTerminalEvenBeforeOpening() {
        val readiness = CameraReadiness()
        assertEquals(State.INTERRUPTED, readiness.onSensor(false, true))
        assertEquals(State.INTERRUPTED, readiness.onSensor(true, false))
    }

    @Test fun timeoutRejectsLateFrameAndDoesNotInterruptReadySession() {
        val stalled = CameraReadiness()
        stalled.onSensor(true, false)
        assertEquals(State.INTERRUPTED, stalled.onTimeout())
        assertEquals(State.INTERRUPTED, stalled.onFrame())
        val ready = CameraReadiness()
        ready.onSensor(true, false)
        ready.onFrame()
        assertEquals(State.READY, ready.onTimeout())
    }

    @Test fun newBindingDoesNotInheritPreviousFrame() {
        val previous = CameraReadiness()
        previous.onSensor(true, false)
        previous.onFrame()
        val next = CameraReadiness()
        assertEquals(State.WAITING, next.onSensor(true, false))
        assertEquals(State.READY, next.onFrame())
    }
}
