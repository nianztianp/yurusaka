package io.github.nianztianp.yurusaka.data.google

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Adds the credentials Google expects from an Android-restricted API key (design §9, §10.5):
 * `X-Goog-Api-Key`, `X-Android-Package` and `X-Android-Cert` (SHA-1 of the signing certificate, upper-case hex).
 *
 * Only requests to Google API hosts get the headers, so the key is never sent anywhere else.
 * Suppliers are called per request so a key changed in Settings takes effect immediately.
 */
class GoogleApiHeadersInterceptor(
    private val apiKey: () -> String,
    private val packageName: String,
    private val certSha1: () -> String?,
    private val appliesTo: (Request) -> Boolean = { it.url.host in GOOGLE_API_HOSTS },
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!appliesTo(request)) return chain.proceed(request)
        val builder = request.newBuilder()
        try {
            builder.header("X-Goog-Api-Key", apiKey())
                .header("X-Android-Package", packageName)
            certSha1()?.let { builder.header("X-Android-Cert", it) }
        } catch (e: IllegalArgumentException) {
            // A pasted key with an invisible character is not a legal header value. OkHttp would let this
            // IllegalArgumentException escape from the dispatcher thread and end the process; report it as I/O failure.
            throw IOException("The Google API key contains characters that can't be sent")
        }
        return chain.proceed(builder.build())
    }

    companion object {
        val GOOGLE_API_HOSTS = setOf("places.googleapis.com", "routes.googleapis.com")
    }
}

/**
 * Network interceptor that removes the API credentials from any request whose host isn't theirs.
 *
 * [GoogleApiHeadersInterceptor] is an application
 * interceptor, so OkHttp copies their headers onto every redirect hop. A place photo
 * (`places.googleapis.com/v1/places/…/media`) answers with a 302 to `lh3.googleusercontent.com`; without this the
 * Google API key and the app's package / certificate would be sent to that CDN host as well (design §8, G4).
 * OkHttp itself only drops `Authorization` on a cross-host redirect.
 */
class ForeignHostCredentialStripper(
    private val googleHosts: Set<String> = GoogleApiHeadersInterceptor.GOOGLE_API_HOSTS,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host
        val builder = request.newBuilder()
        if (host !in googleHosts) GOOGLE_HEADERS.forEach { builder.removeHeader(it) }
        return chain.proceed(builder.build())
    }

    private companion object {
        val GOOGLE_HEADERS = listOf("X-Goog-Api-Key", "X-Android-Package", "X-Android-Cert")
    }
}
