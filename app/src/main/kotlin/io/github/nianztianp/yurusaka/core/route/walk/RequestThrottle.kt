package io.github.nianztianp.yurusaka.core.route.walk

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps at least [minIntervalMs] between the starts of the calls that go through [acquire] (the public Valhalla server
 * allows one request per second, `docs/HILLS.md` "0.4.0"). Callers queue up in order; the clock and the sleep are
 * injectable for tests.
 */
class RequestThrottle(
    private val minIntervalMs: Long,
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()
    private var lastMs: Long? = null

    /** Returns when a request may start now. */
    suspend fun acquire() = mutex.withLock {
        val last = lastMs
        if (last != null) {
            val wait = last + minIntervalMs - now()
            if (wait > 0) sleep(wait)
        }
        lastMs = now()
    }
}
