package io.github.nianztianp.yurusaka.core.route.walk

/** 「坂の避け方」 in 設定: which walking route is shown first (`docs/HILLS.md`, 0.3.8). */
enum class WalkAvoid {
    /** おまかせ: the effort-based pick of [WalkChoice.best]. */
    DEFAULT,

    /** 急な坂（赤）を避ける: the fastest route without a red stretch, within [WalkChoice.AVOID_MAX_EXTRA_MIN]. */
    STEEP,

    /** 坂（橙・赤）を避ける: the fastest route without any uphill stretch, within [WalkChoice.AVOID_MAX_EXTRA_MIN]. */
    ALL;

    companion object {
        fun parse(name: String?): WalkAvoid = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** The option a route is labelled with on its chip: the best route without red stretches / without any slope. */
enum class WalkLabel { NO_STEEP, NO_SLOPE, LESS_STEEP }
