package com.tradecalc.app

import org.junit.Assert.*
import org.junit.Test

class TradeStatsTest {
    private fun trade(symbol: String, pnl: Double, time: Long) = Trade(
        symbol=symbol, side="ЛОНГ", entry=100.0, stop=99.0, take=102.0,
        qty=1, pnl=0.0, exit=100.0, actualPnl=pnl, openedAt=time
    )

    @Test fun calculatesCoreStatisticsAndLosingStreak() {
        val stats = TradeStatsCalculator.calculate(listOf(
            trade("GLDRUBF", 100.0, 1),
            trade("IMOEXF", -40.0, 2),
            trade("IMOEXF", -60.0, 3),
            trade("GLDRUBF", 0.0, 4),
            trade("GLDRUBF", 50.0, 5)
        ))
        assertEquals(5, stats.closed)
        assertEquals(2, stats.wins)
        assertEquals(2, stats.losses)
        assertEquals(1, stats.breakeven)
        assertEquals(40.0, stats.winRate, 1e-6)
        assertEquals(50.0, stats.net, 1e-6)
        assertEquals(75.0, stats.averageWin, 1e-6)
        assertEquals(-50.0, stats.averageLoss, 1e-6)
        assertEquals(1.25, stats.profitFactor!!, 1e-6)
        assertEquals(2, stats.maxLosingStreak)
        assertEquals(2, stats.bySymbol.size)
        assertEquals(100.0, stats.maxDrawdown, 1e-6)
        assertEquals(1.0, stats.averagePlannedRisk, 1e-6)
        assertEquals(0, stats.tradesOverRiskBudget)
        assertEquals(2, TradeStatsCalculator.calculate(listOf(
            trade("GLDRUBF", 1.0, 10), trade("GLDRUBF", -1.0, 11)
        ), riskBudget = 0.5).tradesOverRiskBudget)
    }

    @Test fun ignoresOpenTradesAndHandlesEmptyStats() {
        val open = Trade("GLDRUBF", "ЛОНГ", 100.0, 99.0, 102.0, 1, 10.0)
        val stats = TradeStatsCalculator.calculate(listOf(open))
        assertEquals(0, stats.closed)
        assertEquals(0.0, stats.winRate, 1e-6)
        assertEquals(0.0, stats.net, 1e-6)
        assertEquals(0, stats.maxLosingStreak)
        assertNull(stats.profitFactor)
        assertEquals(0.0, stats.maxDrawdown, 1e-6)
        assertEquals(0.0, stats.averagePlannedRisk, 1e-6)
        assertNull(stats.bestDay)
        assertNull(stats.worstDay)
    }
}

