package io.github.nianztianp.yurusaka.core.route.walk

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RequestThrottleTest {
    @Test fun firstCallIsImmediateAndLaterOnesWaitForTheInterval() = runBlocking {
        var now = 10_000L
        val sleeps = ArrayList<Long>()
        val throttle = RequestThrottle(1_000, now = { now }, sleep = { sleeps += it; now += it })
        throttle.acquire()
        assertEquals(emptyList<Long>(), sleeps)
        now += 300
        throttle.acquire()
        assertEquals(listOf(700L), sleeps) // 300 ms passed, 700 ms to wait
        now += 5_000
        throttle.acquire()
        assertEquals(listOf(700L), sleeps) // long enough ago: no wait
    }

    @Test fun concurrentCallersStartOneSecondApart() = runBlocking {
        var now = 0L
        val starts = ArrayList<Long>()
        val throttle = RequestThrottle(1_000, now = { now }, sleep = { now += it })
        List(3) { async { throttle.acquire(); synchronized(starts) { starts += now } } }.awaitAll()
        assertEquals(listOf(0L, 1_000L, 2_000L), starts.sorted())
    }
}
