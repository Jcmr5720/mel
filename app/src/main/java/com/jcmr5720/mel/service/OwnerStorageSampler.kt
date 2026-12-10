package com.jcmr5720.mel.service

/** Session-local cache; never shared across lifecycle restarts or remote telemetry. */
internal class OwnerStorageSampler {
    private var lastReadMillis: Long? = null
    private var cachedBytes: Long? = null

    fun read(nowMillis: Long, recording: Boolean, query: () -> Long?): Long? {
        val last = lastReadMillis
        val cached = cachedBytes
        val interval = if (recording || cached == null || cached < 1024L * 1024 * 1024) {
            5_000L
        } else {
            15_000L
        }
        if (last != null && nowMillis >= last && nowMillis - last < interval) return cached
        val fresh = query()?.takeIf { it >= 0L }
        lastReadMillis = nowMillis
        cachedBytes = fresh
        return fresh
    }
}
