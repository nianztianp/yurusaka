package io.github.nianztianp.yurusaka.data.netlog

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What the request-log screen shows. Rows are masked when written, and masked **again** here: entries stored by
 * an older build (with narrower masking rules) therefore can't leak a key either.
 */
object RequestLogDisplay {
    private val TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.JAPAN).withZone(ZoneId.of("Asia/Tokyo"))
    private val SHORT_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("M/d HH:mm:ss", Locale.JAPAN).withZone(ZoneId.of("Asia/Tokyo"))

    /** [record] with every text field run through [ParamMasker.scrub] (and sensitive `k=v` params re-masked). */
    fun safe(record: RequestLogRecord): RequestLogRecord = record.copy(
        endpoint = ParamMasker.scrub(record.endpoint),
        params = maskParams(record.params),
        body = record.body?.let(ParamMasker::maskJsonBody),
        fieldMask = record.fieldMask?.let(ParamMasker::scrub),
        error = record.error?.let(ParamMasker::scrub),
    )

    /** Re-masks a stored `k=v&k=v` string by parameter name. */
    fun maskParams(params: String): String {
        if (params.isEmpty()) return params
        return ParamMasker.scrub(
            params.split('&').joinToString("&") { pair ->
                val name = pair.substringBefore('=')
                if (pair.contains('=') && ParamMasker.isSensitive(name)) "$name=${ParamMasker.MASK}" else pair
            },
        )
    }

    fun time(ms: Long): String = TIME.format(Instant.ofEpochMilli(ms))

    fun shortTime(ms: Long): String = SHORT_TIME.format(Instant.ofEpochMilli(ms))

    /** `-1` (unknown) is null; otherwise `512 B`, `1.5 KB`, `2.3 MB`. */
    fun size(bytes: Long): String? = when {
        bytes < 0 -> null
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.JAPAN, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.JAPAN, "%.1f MB", bytes / 1024.0 / 1024.0)
    }

    /** Hosts present in [records], most recent first, without duplicates. */
    fun hosts(records: List<RequestLogRecord>): List<String> = records.map { it.host }.distinct()

    fun filter(records: List<RequestLogRecord>, host: String?): List<RequestLogRecord> =
        if (host == null) records else records.filter { it.host == host }
}
