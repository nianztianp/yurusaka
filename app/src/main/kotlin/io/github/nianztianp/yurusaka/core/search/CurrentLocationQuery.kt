package io.github.nianztianp.yurusaka.core.search

import java.text.Normalizer
import java.util.Locale

/**
 * Whether text typed into the endpoint picker is a request for the device's own position
 * (「現在地」「現在位置」「今いる場所」「今の場所」「現在」「GPS」「ここ」), so the 現在地 row stays on top.
 * Spaces are ignored, full-width letters are folded (ＧＰＳ = gps) and a prefix of a word (at least two characters,
 * e.g. 「現在」 while typing) counts too.
 */
object CurrentLocationQuery {
    private val WORDS = listOf("現在地", "現在位置", "今いる場所", "今の場所", "現在", "gps", "ここ")

    fun matches(query: String): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return false
        return WORDS.any { it == q || (q.length >= 2 && it.startsWith(q)) }
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC)
            .filterNot { it.isWhitespace() }
            .lowercase(Locale.ROOT)
}
