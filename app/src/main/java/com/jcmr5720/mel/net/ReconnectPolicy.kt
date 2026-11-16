package com.jcmr5720.mel.net

/** Reintentos acotados: evita ciclos de conexión y consumo de batería. */
object ReconnectPolicy {
    private val delays = listOf(0L, 800L, 1_800L, 3_500L)
    const val MAX_AUTOMATIC_ATTEMPTS = 4

    fun nextDelayMillis(attempt: Int): Long? =
        delays.getOrNull(attempt)
}
