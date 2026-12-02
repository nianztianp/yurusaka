package io.github.nianztianp.yurusaka.data.netlog

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Room row for a [RequestLogRecord]. */
@Entity(tableName = "request_log", indices = [Index("timestampMs")])
data class RequestLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val method: String,
    val host: String,
    val endpoint: String,
    val params: String,
    val body: String?,
    val fieldMask: String?,
    val statusCode: Int,
    val responseBytes: Long,
    val durationMs: Long,
    val error: String?,
) {
    fun toRecord() = RequestLogRecord(
        timestampMs, method, host, endpoint, params, body, fieldMask, statusCode, responseBytes, durationMs, error,
    )

    companion object {
        fun from(r: RequestLogRecord) = RequestLogEntity(
            timestampMs = r.timestampMs, method = r.method, host = r.host, endpoint = r.endpoint,
            params = r.params, body = r.body, fieldMask = r.fieldMask, statusCode = r.statusCode,
            responseBytes = r.responseBytes, durationMs = r.durationMs, error = r.error,
        )
    }
}
