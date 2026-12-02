package io.github.nianztianp.yurusaka.platform.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashLogTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun log(max: Int = CrashLog.DEFAULT_MAX_BYTES) =
        CrashLog(File(tmp.root, "sub/crash.log"), header = "app 0.1.0 (1)", maxBytes = max, clock = { 1_760_000_000_000 })

    @Test
    fun recordsTraceWithTimeThreadAndHeader() {
        val l = log()
        assertTrue(l.isEmpty())
        l.record(Thread.currentThread(), IllegalStateException("boom"))
        val text = l.read()
        assertTrue(text, text.startsWith("==== CRASH 2025-10-09"))
        assertTrue(text, text.contains("JST"))
        assertTrue(text, text.contains("app 0.1.0 (1)"))
        assertTrue(text, text.contains("thread: " + Thread.currentThread().name))
        assertTrue(text, text.contains("java.lang.IllegalStateException: boom"))
        assertTrue(text, text.contains("CrashLogTest"))
    }

    @Test
    fun secretsInExceptionMessagesAreMasked() {
        val l = log()
        l.record(Thread.currentThread(), RuntimeException("GET failed key=AIza${"z".repeat(35)} Authorization: Bearer abc.def.ghi"))
        val text = l.read()
        assertFalse(text, text.contains("AIzaz"))
        assertFalse(text, text.contains("abc.def.ghi"))
    }

    @Test
    fun logIsCappedKeepingTheNewestWholeEntries() {
        val l = log(max = 6000)
        repeat(20) { i -> l.record(Thread.currentThread(), RuntimeException("crash number $i")) }
        val text = l.read()
        assertTrue(text.length <= 6000)
        assertTrue(text.startsWith(CrashLog.SEPARATOR))
        assertTrue(text, text.contains("crash number 19"))
        assertFalse(text, text.contains("crash number 0\n"))
    }

    @Test
    fun clearAndTail() {
        val l = log()
        repeat(5) { l.record(Thread.currentThread(), RuntimeException("c$it")) }
        val entry = l.format(Thread.currentThread(), RuntimeException("c0")).length
        val limit = entry * 2 + 50
        val tail = l.tail(limit = limit)
        assertTrue(tail.length <= limit)
        assertTrue(tail.startsWith(CrashLog.SEPARATOR))
        assertTrue(tail.contains("c4"))
        l.clear()
        assertEquals("", l.read())
        assertTrue(l.isEmpty())
    }

    @Test
    fun installedHandlerRecordsAndChains() {
        val l = log()
        val original = Thread.getDefaultUncaughtExceptionHandler()
        var chained: Throwable? = null
        try {
            Thread.setDefaultUncaughtExceptionHandler { _, e -> chained = e }
            l.install()
            val failure = IllegalArgumentException("uncaught")
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), failure)
            assertTrue(l.read().contains("uncaught"))
            assertEquals(failure, chained)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }
}
