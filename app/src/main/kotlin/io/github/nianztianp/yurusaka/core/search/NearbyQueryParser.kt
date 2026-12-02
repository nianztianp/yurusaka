package io.github.nianztianp.yurusaka.core.search

/** Result of [NearbyQueryParser.parse]. */
sealed interface ParsedQuery {
    /** An ordinary text search. */
    data class Plain(val text: String) : ParsedQuery

    /**
     * A nearby keyword search for [what]. [where] is the anchor text, or null when the query names none and
     * the selected place / pin / my location should be used.
     */
    data class Nearby(val what: String, val where: String?) : ParsedQuery
}

/**
 * Parses the one-line forms of the nearby keyword search (design §7.4):
 *
 *  - `インド料理 @ 高田馬場駅` (also full-width `＠`, spaces optional)
 *  - `高田馬場駅の近く インド料理`, `高田馬場駅の近くのインド料理` (anchor first)
 *  - `インド料理 高田馬場駅の近く` (anchor last; the last word is the anchor)
 *  - `近くのカフェ` / `インド料理 @` (no anchor named: [ParsedQuery.Nearby.where] is null)
 *
 * 「近く」 may also be written 「周辺」 or 「付近」. Anything else is [ParsedQuery.Plain].
 */
object NearbyQueryParser {

    private val AT_SIGNS = charArrayOf('@', '＠')
    private val MARKER = Regex("の?(?:近く|周辺|付近)")
    private val LEADING_PARTICLE = Regex("^(?:で|の|に)")

    fun parse(input: String): ParsedQuery {
        val text = normalize(input)
        if (text.isEmpty()) return ParsedQuery.Plain("")

        val at = text.indexOfFirst { it in AT_SIGNS }
        if (at >= 0) return parseAt(text, at)

        val marker = MARKER.find(text) ?: return ParsedQuery.Plain(text)
        val before = text.substring(0, marker.range.first).trim()
        val after = text.substring(marker.range.last + 1).replace(LEADING_PARTICLE, "").trim()
        return when {
            before.isNotEmpty() && after.isNotEmpty() -> ParsedQuery.Nearby(what = after, where = before)
            before.isEmpty() && after.isNotEmpty() -> ParsedQuery.Nearby(what = after, where = null)
            before.isNotEmpty() -> splitTrailingAnchor(before) ?: ParsedQuery.Plain(text)
            else -> ParsedQuery.Plain(text)
        }
    }

    private fun parseAt(text: String, at: Int): ParsedQuery {
        val what = text.substring(0, at).trim()
        val where = text.substring(at + 1).trim()
        return when {
            what.isEmpty() -> ParsedQuery.Plain(where)
            where.isEmpty() -> ParsedQuery.Nearby(what, null)
            else -> ParsedQuery.Nearby(what, where)
        }
    }

    /** `インド料理 高田馬場駅` → what = インド料理, where = 高田馬場駅 (needs at least two words). */
    private fun splitTrailingAnchor(before: String): ParsedQuery.Nearby? {
        val space = before.lastIndexOf(' ')
        if (space <= 0) return null
        return ParsedQuery.Nearby(what = before.substring(0, space).trim(), where = before.substring(space + 1).trim())
    }

    /** Ideographic spaces become ordinary ones, runs of whitespace collapse, ends are trimmed. */
    internal fun normalize(input: String): String =
        input.replace('　', ' ').trim().replace(Regex("\\s+"), " ")
}
