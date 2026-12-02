package io.github.nianztianp.yurusaka.core.search

import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.PlaceSuggestion

/**
 * One history entry as the place picker shows it: a past search text, or a place used as a route end.
 * [key] only has to be unique within one list.
 */
data class PickerHistoryItem(
    val key: String,
    val text: String,
    val placeId: String? = null,
    /** A place that is ready to use without a lookup (a route end from history). */
    val ref: PlaceRef? = null,
)

sealed interface PickerRow {
    data class History(val item: PickerHistoryItem) : PickerRow
    data class Suggestion(val suggestion: PlaceSuggestion) : PickerRow
}

/**
 * Orders the place picker's single list (inline panel under the field, like Google Maps):
 *  1. history entries that match the typed text (all of them when nothing is typed), in history order;
 *  2. autocomplete suggestions that are not in history, in the order Google returned them;
 *  3. the remaining history.
 * Group 1 is capped at [MAX_MATCHING_HISTORY] when text is typed. A suggestion with the same place id as a history
 * entry is shown once, as that history row in group 1; same text alone never hides a suggestion.
 */
object PickerMerge {
    fun merge(query: String, suggestions: List<PlaceSuggestion>, history: List<PickerHistoryItem>): List<PickerRow> {
        val typed = query.trim()
        val uniqueHistory = history.distinctBy { it.key }
        val uniqueSuggestions = suggestions.distinctBy { it.placeId }

        val duplicated = uniqueHistory.filter { h -> uniqueSuggestions.any { same(h, it) } }.map { it.key }.toSet()
        val first = uniqueHistory.filter { h ->
            h.key in duplicated || typed.isEmpty() || h.text.contains(typed, ignoreCase = true)
        }.let { if (typed.isEmpty()) it else it.take(MAX_MATCHING_HISTORY) } // the rest goes after the suggestions
        val firstKeys = first.map { it.key }.toSet()
        val fresh = uniqueSuggestions.filter { s -> uniqueHistory.none { same(it, s) } }
        val rest = uniqueHistory.filter { it.key !in firstKeys }

        return first.map { PickerRow.History(it) } +
            fresh.map { PickerRow.Suggestion(it) } +
            rest.map { PickerRow.History(it) }
    }

    /** Matching history rows shown before the suggestions when text is typed. */
    const val MAX_MATCHING_HISTORY = 3

    /** The same place: both have a Google place id and it is equal. Never by text (many clinics share one name). */
    private fun same(h: PickerHistoryItem, s: PlaceSuggestion): Boolean {
        val id = h.placeId ?: h.ref?.placeId
        return id != null && id == s.placeId
    }
}
