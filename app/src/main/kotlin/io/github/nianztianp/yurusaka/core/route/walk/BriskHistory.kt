package io.github.nianztianp.yurusaka.core.route.walk

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * One finished 快走, as stored in Room (`brisk_records`, `docs/BRISK_WALK.md` "History"). No route line is kept: only numbers and the display names of the route ends.
 */
data class BriskRecord(
    val id: Long = 0,
    /** Wall-clock start, epoch ms. */
    val startedAt: Long,
    val mode: BriskMode,
    val durationSec: Int,
    val distanceM: Int,
    val avgMPerMin: Int,
    /** タイム挑戦: the headline target; 0 for インターバル. */
    val targetSec: Int = 0,
    /** タイム挑戦 only: reached the target (slope time excluded). */
    val achieved: Boolean = false,
    /** 終了 was pressed before arrival. */
    val endedEarly: Boolean = false,
    /** インターバル: completed fast phases. */
    val fastSets: Int = 0,
    /** インターバル: total seconds walked fast. */
    val fastSec: Int = 0,
    val fromName: String? = null,
    val toName: String? = null,
) {
    /** The route pair for 自己ベスト: both names, trimmed; null when either is missing. */
    val pairKey: String? get() = BriskHistory.pairKey(fromName, toName)
}

/** 今週 / 今月 totals. */
data class BriskSummary(val count: Int, val totalSec: Int, val totalM: Int, val fastSets: Int) {
    companion object {
        val EMPTY = BriskSummary(0, 0, 0, 0)
    }
}

/** One day of the list. */
data class BriskDayGroup(val date: LocalDate, val records: List<BriskRecord>)

/** Aggregation of the 快走 history. Pure; every date rule is in Japan time. */
object BriskHistory {
    /** Records shorter than this are not saved. */
    const val MIN_SAVE_SEC = 60

    val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    private const val WEEKDAYS = "月火水木金土日"

    /** Whether a finished session is worth keeping. */
    fun shouldSave(durationSec: Int): Boolean = durationSec >= MIN_SAVE_SEC

    /** 「自宅 → まいばすけっと」 as a key; null unless both ends have a name. */
    fun pairKey(from: String?, to: String?): String? {
        val f = from?.trim().orEmpty()
        val t = to?.trim().orEmpty()
        return if (f.isEmpty() || t.isEmpty()) null else "$f\u0000$t"
    }

    /** Start of this week (Monday 00:00 JST) as epoch ms. */
    fun weekStartMs(nowMs: Long): Long =
        localDate(nowMs).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(JST).toInstant().toEpochMilli()

    /** Start of next week (exclusive end of this one). */
    fun weekEndMs(nowMs: Long): Long =
        localDate(nowMs).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1).atStartOfDay(JST).toInstant().toEpochMilli()

    fun monthStartMs(nowMs: Long): Long = localDate(nowMs).withDayOfMonth(1).atStartOfDay(JST).toInstant().toEpochMilli()

    fun monthEndMs(nowMs: Long): Long = localDate(nowMs).withDayOfMonth(1).plusMonths(1).atStartOfDay(JST).toInstant().toEpochMilli()

    fun thisWeek(records: List<BriskRecord>, nowMs: Long): BriskSummary =
        summarize(records, weekStartMs(nowMs), weekEndMs(nowMs))

    fun thisMonth(records: List<BriskRecord>, nowMs: Long): BriskSummary =
        summarize(records, monthStartMs(nowMs), monthEndMs(nowMs))

    /** Totals of the records started in `[fromMs, toMs)`. */
    fun summarize(records: List<BriskRecord>, fromMs: Long, toMs: Long): BriskSummary {
        val inRange = records.filter { it.startedAt in fromMs until toMs }
        return BriskSummary(
            count = inRange.size,
            totalSec = inRange.sumOf { it.durationSec },
            totalM = inRange.sumOf { it.distanceM },
            fastSets = inRange.sumOf { it.fastSets },
        )
    }

    /** Newest first, grouped by JST date (newest date first). */
    fun groupByDate(records: List<BriskRecord>): List<BriskDayGroup> =
        records.sortedWith(compareByDescending<BriskRecord> { it.startedAt }.thenByDescending { it.id })
            .groupBy { localDate(it.startedAt) }
            .map { (date, list) -> BriskDayGroup(date, list) }

    /** Only a タイム挑戦 that reached the goal counts for 自己ベスト (終了 on the way has no time to compare). */
    private fun eligible(r: BriskRecord) = r.mode == BriskMode.TIME_ATTACK && !r.endedEarly && r.pairKey != null

    /** Ids of the record with the shortest time per route pair (the earlier one keeps the badge on a tie). */
    fun bestIds(records: List<BriskRecord>): Set<Long> =
        records.filter(::eligible).groupBy { it.pairKey }.values.mapNotNull { group ->
            group.minWithOrNull(compareBy<BriskRecord> { it.durationSec }.thenBy { it.startedAt }.thenBy { it.id })?.id
        }.toSet()

    /**
     * 「自己ベスト更新！」: [fresh] is a タイム挑戦 on a named route pair that is strictly faster than the best of [previous] for the
     * same pair. A first record for a pair is not an update.
     */
    fun beatsPreviousBest(previous: List<BriskRecord>, fresh: BriskRecord): Boolean {
        if (!eligible(fresh)) return false
        val best = previous.filter { eligible(it) && it.pairKey == fresh.pairKey }.minOfOrNull { it.durationSec } ?: return false
        return fresh.durationSec < best
    }

    fun localDate(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(JST).toLocalDate()

    /** 「11/21(金)」. */
    fun dateLabel(date: LocalDate): String =
        "${date.monthValue}/${date.dayOfMonth}(${WEEKDAYS[date.dayOfWeek.value - 1]})"

    /** 「16:30」. */
    fun timeLabel(epochMs: Long): String {
        val t = Instant.ofEpochMilli(epochMs).atZone(JST)
        return "%d:%02d".format(t.hour, t.minute)
    }

    /** 「1.9 km」 (one decimal), 「850 m」 below a kilometre. */
    fun distanceLabel(meters: Int): String =
        if (meters < 1000) "$meters m" else "%.1f km".format(java.util.Locale.ROOT, meters / 1000.0)

    /** Total time of the summary cards: 「2時間05分」 / 「45分」 / 「0分」. */
    fun totalTimeLabel(seconds: Int): String {
        val minutes = seconds / 60
        return if (minutes >= 60) "${minutes / 60}時間%02d分".format(minutes % 60) else "${minutes}分"
    }
}

/** The record of a finished session; [startedAt] is the wall-clock start, [fromName] / [toName] the display names of the route ends. */
fun BriskResult.toRecord(startedAt: Long, fromName: String?, toName: String?) = BriskRecord(
    startedAt = startedAt,
    mode = mode,
    durationSec = elapsedSec,
    distanceM = distanceM,
    avgMPerMin = avgMPerMin,
    targetSec = if (mode == BriskMode.TIME_ATTACK) targetSec else 0,
    achieved = achieved == true,
    endedEarly = !arrived,
    fastSets = if (mode == BriskMode.INTERVAL) sets else 0,
    fastSec = if (mode == BriskMode.INTERVAL) fastSec else 0,
    fromName = fromName,
    toName = toName,
)
