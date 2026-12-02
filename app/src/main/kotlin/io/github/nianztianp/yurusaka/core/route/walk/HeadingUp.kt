package io.github.nianztianp.yurusaka.core.route.walk

import kotlin.math.abs

/** What a tap on ◎ does. */
enum class HeadingTapAction {
    /** Not in follow mode (or no fix yet): the old behaviour, centre on the location. */
    CENTER,

    /** Follow mode: centre and turn the map so that the walking direction is up. */
    ENTER,

    /** In heading-up: back to north-up, centred once. */
    EXIT_NORTH_UP,
}

class HeadingTapOutcome(val state: HeadingUpState, val action: HeadingTapAction)

/**
 * 進行方向モード (heading-up) of the ◎ button during walking follow mode (see `references/ui-and-navigation.md`). Opt-in only: follow mode never turns or moves the map by itself. The state lives in memory in the
 * map screen; every transition is a pure function so that the rules are unit tested.
 *
 * [bearing] is the camera bearing the map is held at while [active]; it only changes when the walking direction moves by at least
 * [MIN_CHANGE_DEG] (GPS heading jitter would otherwise make the map shake), and a missing heading keeps the last one.
 */
data class HeadingUpState(val active: Boolean = false, val bearing: Float = 0f) {

    /**
     * A tap on ◎. [followFix]: follow mode is on and has a position. [rawBearing]: the follow marker's bearing (null = not yet known).
     * [cameraBearing]: the current camera bearing, used when there is no heading yet.
     */
    fun tap(followFix: Boolean, rawBearing: Float?, cameraBearing: Float): HeadingTapOutcome = when {
        !followFix -> HeadingTapOutcome(HeadingUpState(), HeadingTapAction.CENTER)
        active -> HeadingTapOutcome(HeadingUpState(), HeadingTapAction.EXIT_NORTH_UP)
        else -> HeadingTapOutcome(HeadingUpState(true, HeadingUp.normalize(rawBearing ?: cameraBearing)), HeadingTapAction.ENTER)
    }

    /** A new heading from the follow marker; inactive state is unchanged. */
    fun withHeading(raw: Float?): HeadingUpState =
        if (!active) this else copy(bearing = HeadingUp.filter(bearing, raw))

    /** The user moved the map by finger, or used the compass button: leave heading-up without any move. */
    fun onUserMove(): HeadingUpState = if (active) HeadingUpState() else this
}

object HeadingUp {
    /** Heading changes smaller than this (degrees) are ignored. */
    const val MIN_CHANGE_DEG = 10f

    /** Camera tilt in heading-up. Kept flat: a tilted map hides the slope colours and the route dots (owner can ask for 45). */
    const val TILT_DEG = 0f

    /** Camera animation per update (ms). The updates are sequential, so a new fix never interrupts a running animation. */
    const val ANIMATION_MS = 500

    fun normalize(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    /** Smallest absolute angle between two bearings, 0..180. */
    fun difference(a: Float, b: Float): Float {
        val d = abs(normalize(a) - normalize(b))
        return if (d > 180f) 360f - d else d
    }

    /** [current] unless [raw] is known and differs by at least [MIN_CHANGE_DEG]. */
    fun filter(current: Float, raw: Float?): Float =
        if (raw == null || difference(current, raw) < MIN_CHANGE_DEG) current else normalize(raw)
}
