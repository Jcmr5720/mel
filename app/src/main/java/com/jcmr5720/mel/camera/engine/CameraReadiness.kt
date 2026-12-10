package com.jcmr5720.mel.camera.engine

/** One binding generation. All events are dispatched on the main thread. */
internal class CameraReadiness {
    enum class State { WAITING, READY, INTERRUPTED }

    var state = State.WAITING
        private set
    private var sensorOpen = false
    private var frameReceived = false

    fun onSensor(open: Boolean, hasError: Boolean): State {
        if (state == State.INTERRUPTED) return state
        if (hasError || (sensorOpen && !open)) {
            state = State.INTERRUPTED
            return state
        }
        sensorOpen = open
        return update()
    }

    fun onFrame(): State {
        if (state == State.INTERRUPTED) return state
        frameReceived = true
        return update()
    }

    fun onTimeout(): State {
        if (state == State.WAITING) state = State.INTERRUPTED
        return state
    }

    private fun update(): State {
        state = if (sensorOpen && frameReceived) State.READY else State.WAITING
        return state
    }
}
