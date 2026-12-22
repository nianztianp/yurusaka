package io.github.nianztianp.yurusaka.core.route.walk

import kotlin.math.floor

/** The optional sex field of [WalkingProfile]. "Skipped" is `null`, never a third value. */
enum class ProfileSex {
    MALE,
    FEMALE;

    companion object {
        fun parse(name: String?): ProfileSex? = entries.firstOrNull { it.name == name }
    }
}

/**
 * The optional 「あなたについて」 profile of 設定 → 快走 (issue #8). Every field is optional; only [age] changes behaviour (it seeds the
 * 快走 defaults in [WalkingTargets]). [heightCm] is kept for a possible cadence hint later and is not used yet. Stored in DataStore on
 * the device only, never sent anywhere. A profile without an age is [hasAge] = false and behaves as no profile at all.
 */
data class WalkingProfile(
    val age: Int? = null,
    val sex: ProfileSex? = null,
    val heightCm: Int? = null,
) {
    val hasAge: Boolean get() = age != null

    /** Nothing entered at all (the state after 「削除」). */
    val isEmpty: Boolean get() = age == null && sex == null && heightCm == null

    companion object {
        const val MIN_AGE = 10
        const val MAX_AGE = 99
        const val MIN_HEIGHT_CM = 100
        const val MAX_HEIGHT_CM = 220

        fun clampAge(v: Int?): Int? = v?.coerceIn(MIN_AGE, MAX_AGE)
        fun clampHeight(v: Int?): Int? = v?.coerceIn(MIN_HEIGHT_CM, MAX_HEIGHT_CM)
    }
}

/**
 * Walking-speed defaults from age (and sex), used only to seed 快走 numbers when the user gave a [WalkingProfile] (issue #8,
 * `docs/BRISK_WALK.md` "Profile and target speeds"). Without a profile nothing here is called and the app behaves as before.
 *
 * **Sources (measured, Western laboratory data; no Japan-specific table was found, older Japanese adults may be slower):**
 * * [COMFORTABLE_MEN] / [COMFORTABLE_WOMEN]: Bohannon & Andrews 2011, *Physiotherapy* 97(3):182-189 (PubMed 21820535), meta-analysis of
 *   comfortable walking speed by decade (m/s). The cells come from a secondary site's reproduction of the paper; they were NOT checked
 *   cell by cell against the paper (only the range 94.3-143.4 cm/s was).
 * * [MAX_MEN] / [MAX_WOMEN]: Bohannon 1997, *Age and Ageing* 26(1):15-19 (PubMed 9143432), maximum speed by decade, ages 20-79
 *   (same caveat). There is no data beyond the 70s: the value of the 70s is kept.
 *
 * **Heuristics (NOT published, hand-tuned, untested on a device, need tuning on the phone):** [FAST_MULTIPLIER],
 * [FAST_MULTIPLIER_UNDER_40], [SLOW_MULTIPLIER], [FAST_MIN_MPS] / [FAST_MAX_MPS], the goal percents by age ([baseGoalPercent]),
 * [MAX_SPEED_SHARE] and [ASSUMED_GOOGLE_MPS], and the history rule ([adaptedFastMps]). They come from the research note of issue #8,
 * which says so. A 快走 is an exercise aid, not medical advice.
 */
object WalkingTargets {
    /** Decade midpoints the tables are anchored at (20-29 → 25, … 70-79 → 75, 80-99 → 90). Linear interpolation in between, flat outside. */
    private val AGES = doubleArrayOf(25.0, 35.0, 45.0, 55.0, 65.0, 75.0, 90.0)

    /** Bohannon & Andrews 2011, comfortable speed (m/s) by decade: 20s, 30s, 40s, 50s, 60s, 70s, 80-99. */
    val COMFORTABLE_MEN = doubleArrayOf(1.36, 1.43, 1.43, 1.43, 1.34, 1.26, 0.97)
    val COMFORTABLE_WOMEN = doubleArrayOf(1.34, 1.34, 1.39, 1.31, 1.24, 1.13, 0.94)

    private val MAX_AGES = doubleArrayOf(25.0, 35.0, 45.0, 55.0, 65.0, 75.0)

    /** Bohannon 1997, maximum speed (m/s) by decade: 20s … 70s. */
    val MAX_MEN = doubleArrayOf(2.53, 2.43, 2.35, 2.18, 2.04, 1.90)
    val MAX_WOMEN = doubleArrayOf(2.27, 2.14, 2.12, 2.01, 1.77, 1.75)

    // ---- heuristic constants (untuned) ------------------------------------------------------------------------------
    /** 速く歩く目安 = comfortable × 1.25 (age 40 and over). Heuristic. */
    const val FAST_MULTIPLIER = 1.25

    /** … × 1.15 under 40 (1.25 would be very hard for the young). Heuristic. */
    const val FAST_MULTIPLIER_UNDER_40 = 1.15

    /** ゆっくり歩く目安 = comfortable × 0.7 (about 40 % of the peak effort in the 能勢式 study). Heuristic. */
    const val SLOW_MULTIPLIER = 0.7

    /** The fast target is clamped to this range (m/s). Heuristic. */
    const val FAST_MIN_MPS = 1.1
    const val FAST_MAX_MPS = 1.9

    /** The タイム挑戦 default never asks for more than this share of the age's maximum speed (Bohannon 1997). Heuristic. */
    const val MAX_SPEED_SHARE = 0.8

    /** Google's walking time assumes roughly this speed (m/s), unverified; used only to cap the default percent. Heuristic. */
    const val ASSUMED_GOOGLE_MPS = 1.3

    /** History rule: needs this many successful タイム挑戦 … */
    const val ADAPT_MIN_SUCCESSES = 5

    /** … and uses the newest this many of them. Heuristic. */
    const val ADAPT_WINDOW = 10

    /** From this age the history never raises the target above the table value. Heuristic. */
    const val SENIOR_AGE = 65

    // ---- table lookups ----------------------------------------------------------------------------------------------
    /** Comfortable speed (m/s) at [age]; [sex] `null` = average of the two columns. */
    fun comfortableMps(age: Int, sex: ProfileSex?): Double = byAge(AGES, COMFORTABLE_MEN, COMFORTABLE_WOMEN, age, sex)

    /** Maximum speed (m/s) at [age]; [sex] `null` = average. */
    fun maxMps(age: Int, sex: ProfileSex?): Double = byAge(MAX_AGES, MAX_MEN, MAX_WOMEN, age, sex)

    /** 速く歩く目安 (m/s): `1.25 × comfortable` (`1.15 ×` under 40), clamped to [[FAST_MIN_MPS], [FAST_MAX_MPS]]. */
    fun fastMps(age: Int, sex: ProfileSex?): Double {
        val m = if (age < 40) FAST_MULTIPLIER_UNDER_40 else FAST_MULTIPLIER
        return (m * comfortableMps(age, sex)).coerceIn(FAST_MIN_MPS, FAST_MAX_MPS)
    }

    /** ゆっくり歩く目安 (m/s): `0.7 × comfortable`. */
    fun slowMps(age: Int, sex: ProfileSex?): Double = SLOW_MULTIPLIER * comfortableMps(age, sex)

    /** The percent by age before the cap: 25 under 40, 20 for 40-64, 15 for 65-74, 10 from 75. */
    fun baseGoalPercent(age: Int): Int = when {
        age < 40 -> 25
        age < 65 -> 20
        age < 75 -> 15
        else -> 10
    }

    /**
     * The タイム挑戦 default percent for a profile: [baseGoalPercent], capped so that [ASSUMED_GOOGLE_MPS] / (1 − percent) stays within
     * [MAX_SPEED_SHARE] of [maxMps] (rounded down to a multiple of 5, the settings step), then clamped to the setting's range
     * (`BriskSettings.MIN_GOAL_PERCENT` … `MAX_GOAL_PERCENT`, so the 10 % floor wins over the cap).
     */
    fun defaultGoalPercent(age: Int, sex: ProfileSex?): Int {
        val limit = MAX_SPEED_SHARE * maxMps(age, sex)
        val capPercent = (floor((1.0 - ASSUMED_GOOGLE_MPS / limit) * 100.0 / 5.0) * 5.0).toInt()
        return BriskSettings.clampGoal(minOf(baseGoalPercent(age), capPercent))
    }

    /**
     * Adapting the fast target from the user's own history: with at least [ADAPT_MIN_SUCCESSES] reached タイム挑戦 (not ended early) the
     * median `avgMPerMin` of the newest [ADAPT_WINDOW] of them, in m/s, clamped like [fastMps]; from [SENIOR_AGE] never above the table
     * value. `null` = not enough history (or no age): use the table. Whole-route averages include slopes and stops, so this
     * is a rough guide only.
     */
    fun adaptedFastMps(profile: WalkingProfile, records: List<BriskRecord>): Double? {
        val age = profile.age ?: return null
        val speeds = records
            .filter { it.mode == BriskMode.TIME_ATTACK && it.achieved && !it.endedEarly && it.avgMPerMin > 0 }
            .sortedByDescending { it.startedAt }
            .take(ADAPT_WINDOW)
            .map { it.avgMPerMin / 60.0 }
        if (speeds.size < ADAPT_MIN_SUCCESSES) return null
        val s = speeds.sorted()
        val median = if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
        val adapted = median.coerceIn(FAST_MIN_MPS, FAST_MAX_MPS)
        return if (age >= SENIOR_AGE) minOf(adapted, fastMps(age, profile.sex)) else adapted
    }

    fun kmh(mps: Double): Double = mps * 3.6

    private fun byAge(ages: DoubleArray, men: DoubleArray, women: DoubleArray, age: Int, sex: ProfileSex?): Double {
        fun col(i: Int): Double = when (sex) {
            ProfileSex.MALE -> men[i]
            ProfileSex.FEMALE -> women[i]
            null -> (men[i] + women[i]) / 2.0
        }
        val a = age.toDouble()
        if (a <= ages.first()) return col(0)
        if (a >= ages.last()) return col(ages.size - 1)
        var i = 0
        while (a > ages[i + 1]) i++
        val t = (a - ages[i]) / (ages[i + 1] - ages[i])
        return col(i) + t * (col(i + 1) - col(i))
    }
}
