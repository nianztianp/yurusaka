package io.github.nianztianp.yurusaka.core.route

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Labels for the date row of the route time dialog (Google Maps style): 「今日」「明日」「明後日」 relative to today, and
 * 「10月22日(木)」 with the relative word after it. [today] is passed in (JST in the app), so this is testable.
 */
object RouteDateLabels {
    val JST: ZoneId = ZoneId.of("Asia/Tokyo")

    private val WEEKDAYS = arrayOf("月", "火", "水", "木", "金", "土", "日")

    /** 「今日」「明日」「明後日」 for the next two days, otherwise null. */
    fun relative(date: LocalDate, today: LocalDate): String? =
        when (ChronoUnit.DAYS.between(today, date)) {
            0L -> "今日"
            1L -> "明日"
            2L -> "明後日"
            else -> null
        }

    /** 「10月22日(木)」; a different year is written out. */
    fun dateText(date: LocalDate, today: LocalDate): String {
        val weekday = WEEKDAYS[date.dayOfWeek.value - 1]
        val year = if (date.year != today.year) "${date.year}年" else ""
        return "$year${date.monthValue}月${date.dayOfMonth}日($weekday)"
    }

    /** 「10月22日(木) · 明後日」, or just the date when there is no relative word. */
    fun label(date: LocalDate, today: LocalDate): String {
        val text = dateText(date, today)
        return relative(date, today)?.let { "$text · $it" } ?: text
    }
}
