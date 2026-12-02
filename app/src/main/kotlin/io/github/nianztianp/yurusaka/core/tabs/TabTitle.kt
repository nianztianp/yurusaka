package io.github.nianztianp.yurusaka.core.tabs

import io.github.nianztianp.yurusaka.core.model.RouteEndpoint

/** Derives the short title shown on a tab chip; null means "nothing yet" (the UI shows 「新しいタブ」). */
object TabTitle {
    const val MAX_CHARS = 14

    /** Longest name the user may give a tab; the chip still shows at most [MAX_CHARS]. */
    const val MAX_CUSTOM_CHARS = 30

    /** Normalises a name typed by the user: trimmed, at most [MAX_CUSTOM_CHARS]; null when blank (= automatic title). */
    fun customName(typed: String): String? = typed.trim().take(MAX_CUSTOM_CHARS).trim().takeIf { it.isNotEmpty() }

    fun of(tab: TabState): String? {
        tab.customTitle?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.ellipsize() }
        val raw = routeTitle(tab) ?: tab.selectedPlace?.name ?: searchTitle(tab)
        return raw?.trim()?.takeIf { it.isNotEmpty() }?.ellipsize()
    }

    private fun routeTitle(tab: TabState): String? {
        val route = tab.route ?: return null
        val to = (route.to as? RouteEndpoint.AtPlace)?.ref?.name
        val from = (route.from as? RouteEndpoint.AtPlace)?.ref?.name
        return when {
            to != null -> "→ $to"
            from != null -> "$from →"
            else -> null
        }
    }

    private fun searchTitle(tab: TabState): String? {
        val s = tab.search
        if (s.query.isBlank()) return null
        return if (s.mode == SearchMode.NEARBY && s.whereText.isNotBlank()) "${s.query.trim()} @ ${s.whereText.trim()}" else s.query
    }

    private fun String.ellipsize(): String = if (length <= MAX_CHARS) this else take(MAX_CHARS - 1) + "…"
}
