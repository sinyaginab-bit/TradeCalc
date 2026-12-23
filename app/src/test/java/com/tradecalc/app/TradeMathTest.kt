package com.tradecalc.app

import org.junit.Assert.*
import org.junit.Test

class TradeMathTest {
    private fun close(expected: Double, actual: Double) = assertEquals(expected, actual, 1e-6)

    @Test fun gldrubfLongCalculatesRiskRewardAndBreakEven() {
        val r = TradeMath.calculate("ЛОНГ", 10000.0, 9950.0, 10100.0, 0.1, 0.1, 0.5, 0.5, 300.0)
        assertTrue(r.valid)
        close(500.0, r.stopTicks)
        close(1000.0, r.takeTicks)
        close(51.0, r.riskPerContract)
        close(99.0, r.rewardPerContract)
        close(10001.0, r.breakEvenPrice)
        assertEquals(5, r.quantity)
        close(255.0, r.totalRisk)
        close(495.0, r.totalReward)
        close(99.0 / 51.0, r.riskReward)
    }

    @Test fun imoexfLongUsesFiveRublesPerTick() {
        val r = TradeMath.calculate("ЛОНГ", 2200.0, 2190.0, 2220.0, 0.5, 5.0, 1.0, 1.0, 300.0)
        assertTrue(r.valid)
        close(20.0, r.stopTicks)
        close(40.0, r.takeTicks)
        close(102.0, r.riskPerContract)
        close(198.0, r.rewardPerContract)
        close(2200.2, r.breakEvenPrice)
        assertEquals(2, r.quantity)
        close(204.0, r.totalRisk)
        close(396.0, r.totalReward)
    }

    @Test fun shortBreakEvenMovesBelowEntry() {
        val r = TradeMath.calculate("ШОРТ", 10000.0, 10050.0, 9900.0, 0.1, 0.1, 0.5, 0.5, 300.0, 2)
        assertTrue(r.valid)
        close(9999.0, r.breakEvenPrice)
        assertEquals(2, r.quantity)
        close(102.0, r.totalRisk)
        close(198.0, r.totalReward)
    }

    @Test fun manualQuantityIsRespectedEvenWhenRiskIsExceeded() {
        val r = TradeMath.calculate("ЛОНГ", 10000.0, 9950.0, 10100.0, 0.1, 0.1, 0.0, 0.0, 300.0, 7)
        assertTrue(r.valid)
        assertEquals(7, r.quantity)
        close(350.0, r.totalRisk)
    }

    @Test fun rejectsWrongDirectionAndOffTickPrices() {
        assertFalse(TradeMath.calculate("ЛОНГ", 100.0, 101.0, 110.0, 0.5, 5.0, 0.0, 0.0, 300.0).valid)
        assertFalse(TradeMath.calculate("ЛОНГ", 100.0, 99.7, 101.0, 0.5, 5.0, 0.0, 0.0, 300.0).valid)
    }

    @Test fun zeroRiskBudgetProducesZeroAutomaticContracts() {
        val r = TradeMath.calculate("ЛОНГ", 100.0, 99.0, 102.0, 0.5, 5.0, 0.0, 0.0, 0.0)
        assertTrue(r.valid)
        assertEquals(0, r.quantity)
        close(0.0, r.totalRisk)
    }

    @Test fun commissionsCanMakeTargetNetLoss() {
        val r = TradeMath.calculate("ЛОНГ", 100.0, 99.0, 100.5, 0.5, 5.0, 3.0, 3.0, 100.0, 1)
        assertTrue(r.valid)
        close(-1.0, r.rewardPerContract)
        close(-1.0, r.totalReward)
    }

    @Test fun realizedLongPnlSubtractsBothCommissions() {
        close(90.0, TradeMath.realizedPnl("ЛОНГ", 100.0, 110.0, 2, 1.0, 5.0, 2.0, 3.0))
    }

    @Test fun realizedShortPnlHandlesPriceDecline() {
        close(190.0, TradeMath.realizedPnl("ШОРТ", 100.0, 80.0, 2, 1.0, 5.0, 2.0, 3.0))
    }
}
