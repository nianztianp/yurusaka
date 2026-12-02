package io.github.nianztianp.yurusaka.platform.links

/**
 * 食べログ handoff (design §7.9). Tabelog has no API, so we only deep-link to its search page.
 * [googleSiteSearch] is the fallback.
 */
object TabelogUrls {
    /** The keyword-search endpoint: `sw` is the shop keyword, `sa` the area. (`rstLst` ignores the keyword.) */
    private const val SEARCH = "https://tabelog.com/rst/rstsearch/"

    /**
     * Tabelog restaurant search for [shopName] near [area] (station name or municipality; may be null).
     */
    fun search(shopName: String, area: String? = null): String =
        "$SEARCH?" + UrlParts.query(
            "sw" to shopName,
            "sa" to area?.takeIf { it.isNotBlank() },
        )

    /** Google search restricted to tabelog.com, for when the Tabelog search URL misbehaves. */
    fun googleSiteSearch(shopName: String, area: String? = null): String {
        val q = listOfNotNull(shopName, area?.takeIf { it.isNotBlank() }, "site:tabelog.com").joinToString(" ")
        return "https://www.google.com/search?" + UrlParts.query("q" to q, "hl" to "ja")
    }

    /**
     * Picks a short area string out of a Japanese formatted address such as
     * 「日本、〒169-0075 東京都新宿区高田馬場１丁目…」 → 「新宿区」. Returns null if nothing recognisable.
     */
    fun areaFromAddress(address: String?): String? {
        if (address.isNullOrBlank()) return null
        val cleaned = address.replace(Regex("^日本、?\\s*"), "").replace(Regex("〒?\\d{3}-\\d{4}\\s*"), "")
        // 市区町村: prefer 区 / 市 / 郡の町村 directly after the prefecture.
        val m = Regex("(?:東京都|北海道|(?:京都|大阪)府|.{2,3}県)(.+?[市区町村])").find(cleaned)
        return m?.groupValues?.get(1)
    }
}
