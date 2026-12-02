package io.github.nianztianp.yurusaka.core.route.along

object KeywordSet {
    const val MAX_KEYWORDS = 4

    /** Quick choices of the panel (コンビニ first: the usual errand). */
    val DEFAULT_CHIPS: List<String> = listOf("コンビニ", "スーパー", "ドラッグストア", "カフェ", "トイレ")

    /** Free text to a keyword list: split on commas, 、 and spaces, trimmed, no duplicates, at most [MAX_KEYWORDS]. */
    fun normalize(raw: String): List<String> =
        raw.split(',', '、', '，', ' ', '　', '\n', '\t').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_KEYWORDS)

    fun normalize(raw: List<String>): List<String> = normalize(raw.joinToString(" "))

    fun encode(keywords: List<String>): String = keywords.joinToString("\n")

    fun decode(stored: String?): List<String> = stored?.let { normalize(it) }.orEmpty()
}
