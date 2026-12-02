package io.github.nianztianp.yurusaka.data.netlog

/** How many entries the request log keeps (design §8). */
const val REQUEST_LOG_MAX_ENTRIES = 500

/**
 * One outgoing HTTP request as shown on the request-log screen (design §8): time, host, endpoint,
 * parameters (keys masked) and response size. Secrets never end up in here — see [ParamMasker].
 */
data class RequestLogRecord(
    val timestampMs: Long,
    val method: String,
    val host: String,
    /** URL path without query, e.g. `/v1/places:searchText`. */
    val endpoint: String,
    /** Query parameters, masked, as `k=v&k=v`. Empty when there are none. */
    val params: String,
    /** Request body (JSON etc.) masked and truncated; null when there is none or it isn't textual. */
    val body: String?,
    /** Value of `X-Goog-FieldMask` if present: shows what we asked Google to return. */
    val fieldMask: String?,
    /** HTTP status; 0 when the request failed before a response arrived. */
    val statusCode: Int,
    /** Response body size in bytes, -1 when unknown. */
    val responseBytes: Long,
    val durationMs: Long,
    /** Exception summary when the call failed. */
    val error: String?,
)

/** Receives finished records. Implementations must not block the network thread for long. */
fun interface RequestLogSink {
    fun record(record: RequestLogRecord)
}
