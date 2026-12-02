package io.github.nianztianp.yurusaka.platform.crash

import io.github.nianztianp.yurusaka.data.netlog.ParamMasker
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The local crash log (design §8): "No analytics or crash-reporting SDKs. A local crash log can be shared manually."
 * An uncaught-exception handler appends the stack trace to one file; Settings shows it and hands it to the share
 * sheet on request. Nothing is ever sent anywhere by the app itself.
 *
 * The file is capped at [maxBytes] (the oldest entries are dropped) and every trace goes through
 * [ParamMasker.scrub], so an exception message that happens to contain a key or a bearer token is masked.
 */
class CrashLog(
    private val file: File,
    private val header: String = "",
    private val maxBytes: Int = DEFAULT_MAX_BYTES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()

    /** Appends one entry. Never throws: a crash handler must not crash. */
    fun record(thread: Thread, error: Throwable) {
        try {
            val entry = format(thread, error)
            synchronized(lock) {
                file.parentFile?.mkdirs()
                var text = (if (file.exists()) file.readText() else "") + entry
                if (text.length > maxBytes) {
                    // Keep whole entries from the end where possible.
                    val cut = text.length - maxBytes
                    val next = text.indexOf(SEPARATOR, cut)
                    text = if (next >= 0) text.substring(next) else text.takeLast(maxBytes)
                }
                file.writeText(text)
            }
        } catch (_: Throwable) {
            // ignore
        }
    }

    internal fun format(thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val time = TIME_FORMAT.format(Instant.ofEpochMilli(clock()))
        return buildString {
            append(SEPARATOR).append(' ').append(time).append('\n')
            if (header.isNotBlank()) append(header).append('\n')
            append("thread: ").append(thread.name).append('\n')
            append(ParamMasker.scrub(trace)).append('\n')
        }
    }

    /** The whole log, or an empty string. */
    fun read(): String = synchronized(lock) { if (file.exists()) runCatching { file.readText() }.getOrDefault("") else "" }

    fun isEmpty(): Boolean = read().isBlank()

    fun clear() {
        synchronized(lock) { runCatching { file.delete() } }
    }

    /** The last [limit] characters, cut at an entry boundary when possible (for the share sheet's text extra). */
    fun tail(limit: Int = SHARE_LIMIT): String {
        val all = read()
        if (all.length <= limit) return all
        val cut = all.length - limit
        val next = all.indexOf(SEPARATOR, cut)
        return if (next >= 0) all.substring(next) else all.takeLast(limit)
    }

    /** Installs the handler, chaining to whatever handler was set before (the system's, which kills the process). */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(thread, error)
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        const val SEPARATOR = "==== CRASH"
        const val DEFAULT_MAX_BYTES = 64 * 1024
        const val SHARE_LIMIT = 48 * 1024
        private val TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'JST'").withZone(ZoneId.of("Asia/Tokyo"))
    }
}
