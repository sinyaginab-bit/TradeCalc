package com.tradecalc.app

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class DailyTradeStats(val date: LocalDate, val closed: Int, val wins: Int, val losses: Int, val net: Double)
data class EquityPoint(val timestamp: Long, val cumulativeNet: Double)
data class WeekdayTradeStats(val dayOfWeek: Int, val dayName: String, val closed: Int, val wins: Int, val losses: Int, val net: Double, val average: Double)
data class TradeTimelineStats(val daily: List<DailyTradeStats>, val equity: List<EquityPoint>, val byWeekday: List<WeekdayTradeStats>)

object TradeTimelineStatsCalculator {
    private const val EPS = 0.0000001

    fun calculate(trades: List<Trade>, zoneId: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale("ru")): TradeTimelineStats {
        val closed = trades.filter { it.actualPnl != null }.sortedBy { it.closedAt ?: it.openedAt }
        var cumulative = 0.0
        val equity = closed.map { trade ->
            cumulative += trade.actualPnl ?: 0.0
            EquityPoint(trade.closedAt ?: trade.openedAt, cumulative)
        }
        val daily = closed.groupBy { trade ->
            Instant.ofEpochMilli(trade.closedAt ?: trade.openedAt).atZone(zoneId).toLocalDate()
        }.map { (date, rows) ->
            val values = rows.mapNotNull { it.actualPnl }
            DailyTradeStats(date, values.size, values.count { it > EPS }, values.count { it < -EPS }, values.sum())
        }.sortedBy { it.date }
        val byWeekday = closed.groupBy { trade ->
            Instant.ofEpochMilli(trade.closedAt ?: trade.openedAt).atZone(zoneId).dayOfWeek
        }.map { (day, rows) ->
            val values = rows.mapNotNull { it.actualPnl }
            WeekdayTradeStats(day.value, day.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }, values.size, values.count { it > EPS }, values.count { it < -EPS }, values.sum(), if (values.isEmpty()) 0.0 else values.average())
        }.sortedBy { it.dayOfWeek }
        return TradeTimelineStats(daily, equity, byWeekday)
    }
}
