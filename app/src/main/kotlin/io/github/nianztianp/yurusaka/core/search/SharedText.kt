package io.github.nianztianp.yurusaka.core.search

/**
 * Turns text that another app shares with us (share sheet, or selected text → ゆる坂マップ) into a search query.
 *
 * Shares usually carry a title and a link ("店名\nhttps://…"), or a place name followed by its address. The first
 * line without links is the best query: it is what the user copied the name from. Pure; no Android imports.
 */
object SharedText {
    /** A query longer than this is not a place name; the Places search would not use it anyway. */
    const val MAX_LENGTH = 100

    private val link = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    // \s alone misses the ideographic space (U+3000) and the no-break space that Japanese text often contains.
    private val whitespace = Regex("""[\s\u3000\u00A0]+""")

    // "店名 | 食べログ", "店名 - Google マップ": a trailing site name that the sharing app appended to the title.
    private val siteSuffix = Regex(
        """\s*(?:[|｜]\s*(?:食べログ|Google\s*マップ|Google\s*Maps|Yahoo!?\s*マップ).*|[-–—]\s*(?:Google\s*マップ|Google\s*Maps))\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /** The search text in [raw], or null when there is none (empty, or nothing but links). */
    fun toQuery(raw: CharSequence?): String? =
        raw?.toString().orEmpty().lineSequence()
            .map { link.replace(it, " ") }
            .map { siteSuffix.replace(it, "") }
            .map { whitespace.replace(it, " ").trim() }
            .firstOrNull { it.isNotEmpty() }
            ?.take(MAX_LENGTH)
}
