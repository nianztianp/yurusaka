package io.github.nianztianp.yurusaka.data.netlog

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException

/**
 * Request tag: the request log keeps the request line and status but not the JSON body. Used where the body carries
 * coordinates that must not be written down.
 */
object RequestLogBodyOptOut

/**
 * OkHttp application interceptor that records every request into a [RequestLogSink] (design §8, G4).
 *
 * Add it **after** interceptors that attach API keys: it never reads credentials from headers and only
 * logs the masked query / JSON body, so keys cannot leak into the log either way. As a second line of defence
 * every text field also goes through [ParamMasker.scrub] (secrets recognised by shape) and
 * [ParamMasker.redactExact] (the configured key values themselves).
 */
class RequestLogInterceptor(
    private val sink: RequestLogSink,
    private val clock: () -> Long = System::currentTimeMillis,
    /** The key values currently configured: any occurrence of one of them is redacted wherever it shows up. */
    private val knownSecrets: () -> Collection<String> = { emptyList() },
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val startedAt = clock()
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            sink.record(buildRecord(request, startedAt, null, clock() - startedAt, e))
            throw e
        }
        sink.record(buildRecord(request, startedAt, response, clock() - startedAt, null))
        return response
    }

    private fun buildRecord(
        request: Request,
        startedAt: Long,
        response: Response?,
        durationMs: Long,
        error: IOException?,
    ): RequestLogRecord {
        val secrets = knownSecrets()
        fun clean(text: String) = ParamMasker.scrub(ParamMasker.redactExact(text, secrets))
        return RequestLogRecord(
            timestampMs = startedAt,
            method = request.method,
            host = request.url.host,
            endpoint = clean(request.url.encodedPath),
            params = clean(ParamMasker.maskQuery(request.url)),
            body = readBody(request)?.let(::clean),
            fieldMask = request.header("X-Goog-FieldMask")?.let(::clean),
            statusCode = response?.code ?: 0,
            responseBytes = response?.let(::responseSize) ?: -1,
            durationMs = durationMs,
            error = error?.let { clean("${it.javaClass.simpleName}: ${it.message}") },
        )
    }

    private fun readBody(request: Request): String? {
        if (request.tag(RequestLogBodyOptOut::class.java) != null) return null
        val body = request.body ?: return null
        val type = body.contentType()
        val textual = type == null || type.subtype.contains("json") || type.type == "text"
        if (!textual || body.isOneShot() || body.isDuplex()) return null
        val length = body.contentLength()
        if (length > MAX_BODY_BYTES) return null
        return try {
            val buffer = Buffer()
            body.writeTo(buffer)
            ParamMasker.maskJsonBody(buffer.readUtf8())
        } catch (_: IOException) {
            null
        }
    }

    /** Size of the response body; peeks (bounded) when the length isn't announced and the body is text. */
    private fun responseSize(response: Response): Long {
        val body = response.body
        val declared = body.contentLength()
        if (declared >= 0) return declared
        val type = body.contentType()
        val textual = type != null && (type.subtype.contains("json") || type.type == "text")
        return if (textual) {
            try {
                response.peekBody(MAX_PEEK_BYTES).contentLength()
            } catch (_: IOException) {
                -1
            }
        } else {
            -1
        }
    }

    private companion object {
        const val MAX_BODY_BYTES = 64 * 1024L
        const val MAX_PEEK_BYTES = 2L * 1024 * 1024
    }
}
