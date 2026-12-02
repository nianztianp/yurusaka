package io.github.nianztianp.yurusaka.data.netlog

import okhttp3.HttpUrl

/**
 * Masks secrets before anything is written to the request log (design §8: "parameters (keys masked)").
 * Pure functions, unit tested.
 */
object ParamMasker {
    const val MASK = "***"
    private const val MAX_VALUE_LENGTH = 200
    const val MAX_BODY_LENGTH = 2000

    /** Names (case-insensitive, `-`/`_` ignored) whose values are never logged. */
    private val SENSITIVE_NAMES = setOf(
        "key", "apikey", "xgoogapikey", "xrapidapikey", "rapidapikey", "token", "accesstoken",
        "sessiontoken", "authorization", "password", "secret", "anonkey", "apisecret",
    )

    /** Any name containing one of these is treated as a secret too (`refresh_token`, `Proxy-Authorization`, `client_secret`). */
    private val SENSITIVE_FRAGMENTS = listOf(
        "token", "secret", "password", "passwd", "authorization", "credential", "cookie", "bearer", "jwt", "apikey", "signature",
    )

    private fun normalise(name: String) = name.lowercase().replace("-", "").replace("_", "")

    /**
     * True for names of secret values. Exact names, names containing a secret-ish fragment, and names ending in
     * `key` (`subscription-key`, `x-api-key`) all count; the plain word `keyword` and friends do not.
     */
    fun isSensitive(name: String): Boolean {
        val n = normalise(name)
        return n in SENSITIVE_NAMES || n.endsWith("key") || SENSITIVE_FRAGMENTS.any { it in n }
    }

    /** Masks the value if [name] is sensitive, and caps very long values. Secret-looking values are masked wherever they sit. */
    fun maskValue(name: String, value: String?): String {
        if (value == null) return ""
        if (isSensitive(name)) return MASK
        val clean = scrub(value)
        return if (clean.length > MAX_VALUE_LENGTH) clean.take(MAX_VALUE_LENGTH) + "…" else clean
    }

    // ---- value-based masking: secrets are recognised by their shape, whatever field they hide in -------------------

    private val BEARER = Regex("(?i)\\b(Bearer|Basic)\\s+[A-Za-z0-9._~+/=-]+")
    private val GOOGLE_KEY = Regex("AIza[0-9A-Za-z_-]{20,}")
    private val JWT = Regex("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*")
    private val SUPABASE_KEY = Regex("sb_(?:publishable|secret)_[A-Za-z0-9_-]+")

    /** `name=value` / `name: value` / `"name":"value"` where the name is a well-known secret name. */
    private val NAMED_SECRET = Regex(
        "(?i)(\"?\\b(?:x-goog-api-key|x-rapidapi-key|api[_-]?key|apikey|access[_-]?token|refresh[_-]?token|id[_-]?token|" +
            "session[_-]?token|token|client[_-]?secret|secret|password|authorization|cookie)\"?\\s*[=:]\\s*\"?)([^&\\s\",;]+)",
    )

    /**
     * Masks secrets by shape in free text (endpoint paths, error messages, bodies, stack traces): `Bearer …`,
     * Google API keys (`AIza…`), JWTs, `sb_publishable_…`, and `name=value` for secret names.
     */
    fun scrub(text: String): String {
        if (text.isEmpty()) return text
        var t = text
        t = BEARER.replace(t) { "${it.groupValues[1]} $MASK" }
        t = GOOGLE_KEY.replace(t, MASK)
        t = JWT.replace(t, MASK)
        t = SUPABASE_KEY.replace(t, MASK)
        t = NAMED_SECRET.replace(t) { it.groupValues[1] + MASK }
        return t
    }

    /** Replaces every occurrence of the given exact secret values (the keys currently configured) with [MASK]. */
    fun redactExact(text: String, secrets: Collection<String>): String {
        var t = text
        for (secret in secrets) {
            if (secret.length >= MIN_SECRET_LENGTH) t = t.replace(secret, MASK)
        }
        return t
    }

    private const val MIN_SECRET_LENGTH = 6

    /** `k=v&k=v` for the query of [url], values masked. Empty string when there is no query. */
    fun maskQuery(url: HttpUrl): String =
        (0 until url.querySize).joinToString("&") { i ->
            val name = url.queryParameterName(i)
            "$name=${maskValue(name, url.queryParameterValue(i))}"
        }

    // Possessive quantifiers: a plain `(a|b)*` overflows the stack on long strings.
    private val JSON_STRING_FIELD = Regex("\"([^\"\\\\]++)\"(\\s*:\\s*)\"((?:[^\"\\\\]++|\\\\.)*+)\"")

    /**
     * Masks sensitive string fields of a JSON body (`"sessionToken":"…"` → `"sessionToken":"***"`)
     * and truncates to [MAX_BODY_LENGTH]. Works on text so malformed JSON still gets masked.
     */
    fun maskJsonBody(body: String?): String? {
        if (body == null) return null
        val masked = JSON_STRING_FIELD.replace(body) { m ->
            val name = m.groupValues[1]
            if (isSensitive(name)) "\"$name\"${m.groupValues[2]}\"$MASK\"" else m.value
        }
        val clean = scrub(masked)
        return if (clean.length > MAX_BODY_LENGTH) clean.take(MAX_BODY_LENGTH) + "…" else clean
    }
}
