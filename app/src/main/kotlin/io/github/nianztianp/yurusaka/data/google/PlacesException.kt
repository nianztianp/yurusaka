package io.github.nianztianp.yurusaka.data.google

import java.io.IOException

/** A failed Google API call: HTTP [code] with Google's error [status] / message when available. */
class GoogleApiException(
    val code: Int,
    val status: String?,
    message: String,
) : IOException("Google API $code${status?.let { " $it" } ?: ""}: $message")
