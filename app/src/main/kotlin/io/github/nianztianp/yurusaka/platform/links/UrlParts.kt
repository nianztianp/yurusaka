package io.github.nianztianp.yurusaka.platform.links

import java.net.URLEncoder

/**
 * Tiny URL helpers shared by all handoff builders. Pure JVM (no android.net.Uri) so the builders
 * can be unit tested without Robolectric.
 */
internal object UrlParts {
    /** Percent-encodes [value] as UTF-8; spaces become `%20` (not `+`) so every consumer agrees. */
    fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    /** Joins non-null params into `k=v&k=v` (values encoded, nulls skipped). */
    fun query(vararg params: Pair<String, String?>): String =
        params.filter { it.second != null }
            .joinToString("&") { (k, v) -> "$k=${encode(v!!)}" }
}
