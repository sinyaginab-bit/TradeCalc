package com.tradecalc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class TradeTimelineStatsTest {
    private val zone = ZoneId.of("UTC")
    private fun trade(pnl: Double?, opened: String, closed: String? = null): Trade {
        fun time(value: String) = Instant.parse(value).toEpochMilli()
        return Trade("GLDRUBF", "ЛОНГ", 100.0, 99.0, 102.0, 1, 1.0, actualPnl=pnl, openedAt=time(opened), closedAt=closed?.let(::time))
    }

    @Test fun groupsByCloseDateAndBuildsCumulativeEquity() {
        val result = TradeTimelineStatsCalculator.calculate(listOf(
            trade(10.0, "2026-01-02T23:50:00Z", "2026-01-03T00:10:00Z"),
            trade(-4.0, "2026-01-03T10:00:00Z", "2026-01-03T11:00:00Z"),
            trade(6.0, "2026-01-05T10:00:00Z", "2026-01-05T11:00:00Z"),
            trade(null, "2026-01-05T12:00:00Z")
        ), zone)
        assertEquals(3, result.equity.size)
        assertEquals(10.0, result.equity[0].cumulativeNet, 0.0001)
        assertEquals(6.0, result.equity[1].cumulativeNet, 0.0001)
        assertEquals(12.0, result.equity[2].cumulativeNet, 0.0001)
        assertEquals(2, result.daily.size)
        assertEquals("2026-01-03", result.daily[0].date.toString())
        assertEquals(2, result.daily[0].closed)
        assertEquals(6.0, result.daily[0].net, 0.0001)
        assertEquals(1, result.daily[1].wins)
    }

    @Test fun usesOpenDateForLegacyClosedTradesAndGroupsWeekdays() {
        val result = TradeTimelineStatsCalculator.calculate(listOf(
            trade(5.0, "2026-01-05T10:00:00Z"), trade(-2.0, "2026-01-06T10:00:00Z")
        ), zone)
        assertEquals(2, result.daily.size)
        assertEquals("Понедельник", result.byWeekday[0].dayName)
        assertEquals("Вторник", result.byWeekday[1].dayName)
        assertEquals(3.0, result.equity.last().cumulativeNet, 0.0001)
    }

    @Test fun emptyAndOnlyOpenTradesProduceNoTimeline() {
        val result = TradeTimelineStatsCalculator.calculate(listOf(trade(null, "2026-01-01T10:00:00Z")), zone)
        assertTrue(result.daily.isEmpty())
        assertTrue(result.equity.isEmpty())
        assertTrue(result.byWeekday.isEmpty())
    }
}
