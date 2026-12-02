package io.github.nianztianp.yurusaka.core.route.along

import io.github.nianztianp.yurusaka.core.model.Place

/** One place found along the route, with what it costs to stop there. */
data class AlongCandidate(
    val place: Place,
    /** Every searched keyword that returned this place. */
    val keywords: Set<String>,
    val detourSec: Long,
    /** Walking seconds from the route start to the place (Google's first leg); null for an estimate. */
    val toPlaceSec: Long?,
    /** Metres from the route start to the point of the line nearest to the place. */
    val alongM: Double,
    /** Metres from that point to the place. */
    val offsetM: Double,
    /** True when the detour is the geometric guess (shown as 約). */
    val estimated: Boolean,
) {
    val detourMin: Int get() = DetourMath.minutes(detourSec)
}

/** 「少し寄り道で探す？」: the next level that has hits when the chosen one has none, and how many. */
data class AlongOffer(val level: DetourLevel, val count: Int)

object AlongRanking {
    /** Merges duplicates of one place (keywords joined, the lowest detour kept). */
    fun merge(candidates: List<AlongCandidate>): List<AlongCandidate> =
        candidates.groupBy { it.place.id }.values.map { same ->
            val best = same.minWith(compareBy<AlongCandidate> { it.detourSec }.thenBy { it.estimated })
            best.copy(keywords = same.flatMapTo(LinkedHashSet()) { it.keywords })
        }

    /** Candidates within [level], nearest detour first, then along the route, then better rated, then by name. */
    fun rank(candidates: List<AlongCandidate>, level: DetourLevel): List<AlongCandidate> =
        merge(candidates)
            .filter { DetourMath.minutes(it.detourSec) <= level.limitMin }
            .sortedWith(
                compareBy<AlongCandidate> { it.detourSec }
                    .thenBy { it.alongM }
                    .thenByDescending { it.place.rating ?: -1.0 }
                    .thenBy { it.place.name },
            )

    /** Only meaningful when [level] has no hit: the first wider level that has some. Never offered from the widest level. */
    fun offer(candidates: List<AlongCandidate>, level: DetourLevel): AlongOffer? {
        if (rank(candidates, level).isNotEmpty()) return null
        var next = level.next()
        while (next != null) {
            val count = rank(candidates, next).size
            if (count > 0) return AlongOffer(next, count)
            next = next.next()
        }
        return null
    }
}
