package io.github.nianztianp.yurusaka.core.export

import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsUrls

/**
 * CSV export of lists (design §7.8: "plus a CSV for lists"). RFC 4180: CRLF line ends, fields with a comma, quote
 * or line break are quoted with `"` doubled. One row per place, the list name in the first column, so several
 * lists fit in one file and a spreadsheet can filter by list. Free text starting with `=`, `+`, `-` or `@` is
 * prefixed with `'` so a spreadsheet never evaluates a place name as a formula.
 *
 * Google places are exported as their place id and a Google マップ link only: their name, address and position are
 * Google's content, which the Google Maps Platform terms do not let us copy out (see `PlaceStorage`). A dropped pin is
 * the user's own and is exported in full.
 */
object ListsCsv {
    val HEADER: List<String> = listOf("リスト", "名前", "住所", "緯度", "経度", "Place ID", "Google マップ")

    /** The `query` of a Google place's link: required by the Maps URLs API, unused when `query_place_id` resolves. */
    private const val PLACE_QUERY = "場所"

    /** UTF-8 byte order mark: makes Excel read the file as UTF-8 instead of Shift-JIS. */
    const val BOM = "\uFEFF"

    fun encode(lists: List<PlaceList>): String = buildString {
        appendRow(HEADER)
        for (list in lists) {
            for (item in list.items) {
                val google = item.placeId != null
                appendRow(
                    listOf(
                        safeText(list.name),
                        if (google) "" else safeText(item.name),
                        if (google) "" else safeText(item.address.orEmpty()),
                        if (google) "" else item.coord.lat.toString(),
                        if (google) "" else item.coord.lng.toString(),
                        item.placeId.orEmpty(),
                        if (google) GoogleMapsUrls.place(PLACE_QUERY, item.placeId!!) else GoogleMapsUrls.forPlaceRef(item),
                    ),
                )
            }
        }
    }

    /** File name for one list or all lists, safe for the system file picker. */
    fun fileName(list: PlaceList?): String {
        val base = list?.name?.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")?.trim('_')?.takeIf { it.isNotEmpty() } ?: "lists"
        return "yurusaka-$base.csv"
    }

    internal fun safeText(value: String): String =
        if (value.isNotEmpty() && value[0] in FORMULA_STARTS) "'$value" else value

    private val FORMULA_STARTS = setOf('=', '+', '-', '@')

    internal fun escape(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

    private fun StringBuilder.appendRow(fields: List<String>) {
        append(fields.joinToString(",") { escape(it) }).append("\r\n")
    }
}
