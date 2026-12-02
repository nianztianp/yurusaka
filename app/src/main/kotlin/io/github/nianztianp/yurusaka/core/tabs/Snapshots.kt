package io.github.nianztianp.yurusaka.core.tabs

import io.github.nianztianp.yurusaka.core.model.toPlaceSummary
import io.github.nianztianp.yurusaka.core.model.toRef
import io.github.nianztianp.yurusaka.core.search.ResultItem
import io.github.nianztianp.yurusaka.core.search.Walking

/** Conversions between live results (memory) and the snapshot stored with the tab (design §7.5). */
object Snapshots {
    fun of(items: List<ResultItem>, savedAtMs: Long): ResultsSnapshot =
        ResultsSnapshot(items.map { SnapshotItem(it.place.toRef(), it.distanceM) }, savedAtMs)

    /** Items without a Google place id cannot be reopened and are dropped. */
    fun toItems(snapshot: ResultsSnapshot): List<ResultItem> = snapshot.items.mapNotNull { s ->
        s.ref.toPlaceSummary()?.let { ResultItem(it, s.distanceM, s.distanceM?.let { d -> Walking.minutes(d) }) }
    }
}
