package com.jcmr5720.mel.net

/** Protocolo pequeño y validable sin dependencias Android. */
object AccessProtocol {
    private val clientIdPattern = Regex(
        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    )
    private val tokenPattern = Regex("[A-Za-z0-9_-]{43}")
    private val pinPattern = Regex("[0-9]{6}")

    sealed interface Attempt {
        val clientId: String
        data class Pin(override val clientId: String, val pin: String) : Attempt
        data class Token(override val clientId: String, val token: String) : Attempt
    }

    fun validClientId(id: String): Boolean = clientIdPattern.matches(id)
    fun validToken(token: String): Boolean = tokenPattern.matches(token)

    fun parse(line: String): Attempt? {
        if (line.length > 128) return null
        val parts = line.split(':')
        if (parts.size != 3 || !validClientId(parts[1])) return null
        return when {
            parts[0] == "AUTH_PIN" && pinPattern.matches(parts[2]) ->
                Attempt.Pin(parts[1], parts[2])
            parts[0] == "AUTH_TOKEN" && validToken(parts[2]) ->
                Attempt.Token(parts[1], parts[2])
            else -> null
        }
    }
}

/** Impide adivinar el PIN creando miles de sockets sucesivos. */
class AuthRateLimiter(
    private val maxFailures: Int = 5,
    private val windowMs: Long = 60_000L
) {
    private data class FailureState(val firstAt: Long, val count: Int)
    private val entries = mutableMapOf<String, FailureState>()

    @Synchronized
    fun isBlocked(address: String, nowMs: Long): Boolean {
        val value = entries[address] ?: return false
        if (nowMs - value.firstAt >= windowMs) {
            entries.remove(address)
            return false
        }
        return value.count >= maxFailures
    }

    @Synchronized
    fun recordFailure(address: String, nowMs: Long): Boolean {
        entries.entries.removeAll { nowMs - it.value.firstAt >= windowMs }
        if (isBlocked(address, nowMs)) return true
        val value = entries[address]
        val next = if (value == null) FailureState(nowMs, 1)
                   else value.copy(count = value.count + 1)
        entries[address] = next
        return next.count >= maxFailures
    }

    @Synchronized
    fun clear(address: String) { entries.remove(address) }
}
