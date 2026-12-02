package io.github.nianztianp.yurusaka.core.route

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteDateLabelsTest {
    private val today = LocalDate.of(2026, 10, 20) // a Tuesday

    @Test fun todayTomorrowAndTheDayAfterAreNamed() {
        assertEquals("今日", RouteDateLabels.relative(today, today))
        assertEquals("明日", RouteDateLabels.relative(today.plusDays(1), today))
        assertEquals("明後日", RouteDateLabels.relative(today.plusDays(2), today))
    }

    @Test fun otherDatesHaveNoRelativeWord() {
        assertNull(RouteDateLabels.relative(today.minusDays(1), today))
        assertNull(RouteDateLabels.relative(today.plusDays(3), today))
    }

    @Test fun labelShowsTheDateWithWeekdayAndTheRelativeWord() {
        assertEquals("10月22日(木) · 明後日", RouteDateLabels.label(LocalDate.of(2026, 10, 22), today))
        assertEquals("10月20日(火) · 今日", RouteDateLabels.label(today, today))
        assertEquals("10月21日(水) · 明日", RouteDateLabels.label(today.plusDays(1), today))
    }

    @Test fun farDatesShowOnlyTheDateAndAnotherYearIsWrittenOut() {
        assertEquals("10月25日(日)", RouteDateLabels.label(LocalDate.of(2026, 10, 25), today))
        assertEquals("2027年1月3日(日)", RouteDateLabels.label(LocalDate.of(2027, 1, 3), today))
    }
}
