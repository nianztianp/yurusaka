package io.github.nianztianp.yurusaka.core.tabs

/**
 * The ordered list of tabs and which one is active. Immutable; every operation returns a new model, so the
 * view model can keep it in a `StateFlow` and persist it by value equality. Invariant: never empty, and
 * [activeId] always names an existing tab.
 */
data class TabsModel(val tabs: List<TabState>, val activeId: String) {

    init {
        require(tabs.isNotEmpty()) { "A TabsModel needs at least one tab" }
        require(tabs.any { it.id == activeId }) { "activeId $activeId is not a tab" }
    }

    val active: TabState get() = tabs.first { it.id == activeId }

    operator fun get(id: String): TabState? = tabs.firstOrNull { it.id == id }

    fun indexOf(id: String): Int = tabs.indexOfFirst { it.id == id }

    /** Adds [tab] right after the active tab (like a browser opening a link in a new tab). */
    fun add(tab: TabState, activate: Boolean = true): TabsModel {
        if (this[tab.id] != null) return if (activate) select(tab.id) else this
        val at = indexOf(activeId) + 1
        val list = tabs.toMutableList().apply { add(at, tab) }
        return copy(tabs = list, activeId = if (activate) tab.id else activeId)
    }

    fun select(id: String): TabsModel = if (this[id] == null || id == activeId) this else copy(activeId = id)

    /**
     * Closes [id]. Closing the active tab activates its right neighbour (or the left one when it was last);
     * closing the only tab leaves a fresh one from [fresh].
     */
    fun close(id: String, fresh: () -> TabState): TabsModel {
        val index = indexOf(id)
        if (index < 0) return this
        val rest = tabs.filterIndexed { i, _ -> i != index }
        if (rest.isEmpty()) {
            val tab = fresh()
            return TabsModel(listOf(tab), tab.id)
        }
        val newActive = if (id != activeId) activeId else rest[index.coerceAtMost(rest.lastIndex)].id
        return TabsModel(rest, newActive)
    }

    fun update(id: String, transform: (TabState) -> TabState): TabsModel {
        if (this[id] == null) return this
        return copy(tabs = tabs.map { if (it.id == id) transform(it).copy(id = id) else it })
    }

    /** Moves the tab [id] to position [toIndex] (clamped). */
    fun move(id: String, toIndex: Int): TabsModel {
        val from = indexOf(id)
        if (from < 0) return this
        val list = tabs.toMutableList()
        val tab = list.removeAt(from)
        list.add(toIndex.coerceIn(0, list.size), tab)
        return copy(tabs = list)
    }

    companion object {
        fun initial(id: String, nowMs: Long): TabsModel {
            val tab = TabState.blank(id, nowMs)
            return TabsModel(listOf(tab), tab.id)
        }

        /** Builds a model from stored tabs; null when [tabs] is empty. An unknown [activeId] falls back to the first. */
        fun restore(tabs: List<TabState>, activeId: String?): TabsModel? {
            if (tabs.isEmpty()) return null
            val unique = tabs.distinctBy { it.id }
            return TabsModel(unique, activeId?.takeIf { id -> unique.any { it.id == id } } ?: unique.first().id)
        }
    }
}
