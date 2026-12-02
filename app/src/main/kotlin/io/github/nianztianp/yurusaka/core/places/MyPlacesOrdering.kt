package io.github.nianztianp.yurusaka.core.places

import io.github.nianztianp.yurusaka.core.model.LabeledPlace

object MyPlacesOrdering {
    /**
     * Moves [id] by [delta] positions (−1 up, +1 down) in the ordered list and returns the rows whose
     * `order` changed, renumbered and stamped with [nowMs] so they sync. Empty when nothing moves.
     */
    fun move(places: List<LabeledPlace>, id: String, delta: Int, nowMs: Long): List<LabeledPlace> {
        val sorted = places.filter { !it.deleted }.sortedWith(compareBy({ it.order }, { it.name }))
        val from = sorted.indexOfFirst { it.id == id }
        if (from < 0) return emptyList()
        val to = (from + delta).coerceIn(0, sorted.lastIndex)
        if (to == from) return emptyList()
        val list = sorted.toMutableList()
        list.add(to, list.removeAt(from))
        return list.mapIndexedNotNull { index, p ->
            if (p.order == index) null else p.copy(order = index, updatedAt = nowMs)
        }
    }
}
