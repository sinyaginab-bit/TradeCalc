package com.tradecalc.app

data class SymbolStats(
    val symbol: String,
    val closed: Int,
    val wins: Int,
    val losses: Int,
    val net: Double
)

data class TradeStats(
    val closed: Int,
    val wins: Int,
    val losses: Int,
    val breakeven: Int,
    val winRate: Double,
    val net: Double,
    val averageWin: Double,
    val averageLoss: Double,
    val profitFactor: Double?,
    val maxLosingStreak: Int,
    val maxDrawdown: Double,
    val bestDay: DailyTradeStats?,
    val worstDay: DailyTradeStats?,
    val averagePlannedRisk: Double,
    val tradesOverRiskBudget: Int,
    val bySymbol: List<SymbolStats>
)

object TradeStatsCalculator {
    fun calculate(trades: List<Trade>, riskBudget: Double? = null): TradeStats {
        val closed = trades.filter { it.actualPnl != null }.sortedBy { it.closedAt ?: it.openedAt }
        val results = closed.mapNotNull { it.actualPnl }
        val wins = results.filter { it > 0.0000001 }
        val losses = results.filter { it < -0.0000001 }
        val breakeven = results.size - wins.size - losses.size
        val grossProfit = wins.sum()
        val grossLoss = -losses.sum()
        var currentStreak = 0
        var maxStreak = 0
        results.forEach { value ->
            if (value < -0.0000001) {
                currentStreak++
                maxStreak = maxOf(maxStreak, currentStreak)
            } else currentStreak = 0
        }
        var peak = 0.0
        var maxDrawdown = 0.0
        var cumulative = 0.0
        results.forEach { value ->
            cumulative += value
            peak = maxOf(peak, cumulative)
            maxDrawdown = maxOf(maxDrawdown, peak - cumulative)
        }
        val daily = TradeTimelineStatsCalculator.calculate(closed).daily
        val plannedRisks = closed.map { trade ->
            val priceRisk = kotlin.math.abs(trade.entry - trade.stop) / trade.step * trade.stepValue * trade.qty
            priceRisk + (trade.commissionOpen + trade.commissionClose) * trade.qty
        }
        val bySymbol = closed.groupBy { it.symbol }.map { (symbol, rows) ->
            val values = rows.mapNotNull { it.actualPnl }
            SymbolStats(symbol, values.size, values.count { it > 0.0000001 }, values.count { it < -0.0000001 }, values.sum())
        }.sortedByDescending { it.net }
        return TradeStats(
            closed = results.size,
            wins = wins.size,
            losses = losses.size,
            breakeven = breakeven,
            winRate = if (results.isEmpty()) 0.0 else wins.size * 100.0 / results.size,
            net = results.sum(),
            averageWin = if (wins.isEmpty()) 0.0 else grossProfit / wins.size,
            averageLoss = if (losses.isEmpty()) 0.0 else losses.sum() / losses.size,
            profitFactor = if (grossLoss == 0.0) null else grossProfit / grossLoss,
            maxLosingStreak = maxStreak,
            maxDrawdown = maxDrawdown,
            bestDay = daily.maxByOrNull { it.net },
            worstDay = daily.minByOrNull { it.net },
            averagePlannedRisk = if (plannedRisks.isEmpty()) 0.0 else plannedRisks.average(),
            tradesOverRiskBudget = if (riskBudget == null || riskBudget <= 0.0) 0 else plannedRisks.count { it > riskBudget + 0.0000001 },
            bySymbol = bySymbol
        )
    }
}
