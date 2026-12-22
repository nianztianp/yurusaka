package io.github.nianztianp.yurusaka.data.valhalla

import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid

/**
 * The `costing_options.pedestrian` fields we send, from the user's settings (`docs/HILLS.md` "Stairs"). Applies only to the
 * OpenStreetMap candidate: Google's routes and the GSI slope profile cannot see stairs.
 *
 * Verified 2026-12-22 against the pedestrian options of https://valhalla.github.io/valhalla/api/turn-by-turn/api-reference/ :
 *  - `use_hills`: number 0..1 (0 avoids hills even if longer, 1 does not fear them), default 0.5. We always send 0.0 (unchanged).
 *  - `step_penalty`: seconds added to each transition onto a path with steps / stairs; higher = avoid stairs. The doc gives
 *    no range or default (the source `pedestriancost.cc` uses 30 s for foot).
 *  - `walking_speed` (0.5..25 km/h, default 5.1) is documented but not sent: the app has no walking-speed setting, and the
 *    time shown must stay comparable with Google's.
 *  - `max_grade` is NOT a documented pedestrian option, so it is not sent.
 */
object ValhallaCosting {
    /** 階段を避ける switch, or 坂（赤）を避ける: stairs cost clearly more than a short detour (2 minutes per flight). */
    const val STEP_PENALTY_AVOID_S = 120.0

    /** 階段を避ける switch on, or 坂（橙・赤）を避ける: a flight of stairs is worth about a five-minute detour. */
    const val STEP_PENALTY_STRONG_S = 300.0

    /**
     * Pedestrian options for [avoid] and the 「階段を避ける」 switch [avoidStairs]. [WalkAvoid.DEFAULT] without the switch
     * sends exactly what 0.2.0 sent (no `step_penalty`).
     * Presets such as 車いす / ベビーカー / 高齢者 (WalkAvoid in PR #10) map here with one more `when` branch.
     */
    fun pedestrian(avoid: WalkAvoid = WalkAvoid.DEFAULT, avoidStairs: Boolean = false): ValhallaPedestrianOptions {
        val fromAvoid = when (avoid) {
            WalkAvoid.DEFAULT -> null
            WalkAvoid.STEEP -> STEP_PENALTY_AVOID_S
            WalkAvoid.ALL -> STEP_PENALTY_STRONG_S
        }
        val penalty = if (avoidStairs) maxOf(fromAvoid ?: 0.0, STEP_PENALTY_STRONG_S) else fromAvoid
        return ValhallaPedestrianOptions(useHills = 0.0, stepPenalty = penalty)
    }
}
