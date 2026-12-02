package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.LatLng

/**
 * When follow-mode results are out of date (docs/ROUTE_SEARCH.md §3.2): the detours were measured from where the
 * owner stood, so after a few minutes or some distance they mislead. The UI then offers 「再検索」; it never searches
 * again by itself.
 */
object AlongStaleness {
    const val MOVED_M = 150.0
    const val AGE_MS = 3 * 60_000L

    /** [origin] is where the search started, [here] the live position (null when unknown: only the age counts). */
    fun isStale(origin: LatLng?, here: LatLng?, searchedAtMs: Long, nowMs: Long): Boolean {
        if (searchedAtMs > 0 && nowMs - searchedAtMs >= AGE_MS) return true
        return origin != null && here != null && origin.distanceTo(here) >= MOVED_M
    }
}
