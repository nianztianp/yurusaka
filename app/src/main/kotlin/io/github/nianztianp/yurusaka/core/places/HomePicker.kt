package io.github.nianztianp.yurusaka.core.places

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.MyPlaceLabels

/** How 「自宅へ」 chooses among several homes (design §7.8). */
enum class HomeStrategy { NEAREST, MOST_RECENT }

object HomePicker {

    fun homes(places: List<LabeledPlace>): List<LabeledPlace> =
        places.filter { !it.deleted && MyPlaceLabels.isHome(it.label) }

    /**
     * The home to route to. [HomeStrategy.NEAREST] needs [from]; without a position it falls back to the
     * most recently used home, and finally to the first by order. Null when there is no home.
     */
    fun pick(places: List<LabeledPlace>, from: LatLng?, strategy: HomeStrategy = HomeStrategy.NEAREST): LabeledPlace? =
        ranked(places, from, strategy).firstOrNull()

    /** All homes, best first: the list shown when the user long-presses 「自宅へ」 to choose another. */
    fun ranked(places: List<LabeledPlace>, from: LatLng?, strategy: HomeStrategy = HomeStrategy.NEAREST): List<LabeledPlace> {
        val homes = homes(places)
        val byOrder = compareBy<LabeledPlace>({ it.order }, { it.name })
        val recent = compareByDescending<LabeledPlace> { it.lastUsedAt }.then(byOrder)
        return when {
            strategy == HomeStrategy.NEAREST && from != null ->
                homes.sortedWith(compareBy<LabeledPlace> { from.distanceTo(it.coord) }.then(recent))
            else -> homes.sortedWith(recent)
        }
    }
}
