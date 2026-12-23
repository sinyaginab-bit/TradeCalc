package com.tradecalc.app

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

data class TradeCalculation(
    val valid: Boolean,
    val stopTicks: Double,
    val takeTicks: Double,
    val riskPerContract: Double,
    val rewardPerContract: Double,
    val breakEvenPrice: Double,
    val quantity: Int,
    val totalRisk: Double,
    val totalReward: Double,
    val riskReward: Double
)

object TradeMath {
    private const val EPS = 1e-6

    fun calculate(
        side: String,
        entry: Double,
        stop: Double,
        take: Double,
        priceStep: Double,
        stepValue: Double,
        commissionOpen: Double,
        commissionClose: Double,
        riskBudget: Double,
        manualQuantity: Int? = null
    ): TradeCalculation {
        val long = side == "ЛОНГ" || side.equals("LONG", true)
        val short = side == "ШОРТ" || side.equals("SHORT", true)
        val directionOk = (long && stop < entry && take > entry) || (short && stop > entry && take < entry)
        val inputsOk = (long || short) && entry > 0 && stop > 0 && take > 0 && priceStep > 0 && stepValue > 0 && commissionOpen >= 0 && commissionClose >= 0 && riskBudget >= 0
        val stopTicksRaw = if (priceStep > 0) abs(entry - stop) / priceStep else 0.0
        val takeTicksRaw = if (priceStep > 0) abs(take - entry) / priceStep else 0.0
        val onTick = abs(stopTicksRaw - round(stopTicksRaw)) < EPS && abs(takeTicksRaw - round(takeTicksRaw)) < EPS
        val valid = inputsOk && directionOk && onTick
        if (!valid) return TradeCalculation(false, stopTicksRaw, takeTicksRaw, 0.0, 0.0, 0.0, 0, 0.0, 0.0, 0.0)

        val commission = commissionOpen + commissionClose
        val riskOne = stopTicksRaw * stepValue + commission
        val rewardOne = takeTicksRaw * stepValue - commission
        val autoQty = if (riskOne > 0) floor(riskBudget / riskOne).toInt().coerceAtLeast(0) else 0
        val qty = (manualQuantity ?: autoQty).coerceAtLeast(0)
        val signed = if (long) 1.0 else -1.0
        val breakEven = entry + signed * commission / (stepValue / priceStep)
        return TradeCalculation(
            true, stopTicksRaw, takeTicksRaw, riskOne, rewardOne, breakEven, qty,
            riskOne * qty, rewardOne * qty,
            if (riskOne > 0 && rewardOne > 0) rewardOne / riskOne else 0.0
        )
    }
    fun realizedPnl(
        side: String, entry: Double, exit: Double, quantity: Int,
        priceStep: Double, stepValue: Double,
        commissionOpen: Double, commissionClose: Double
    ): Double {
        require(side == "ЛОНГ" || side == "ШОРТ")
        require(entry > 0 && exit > 0 && quantity >= 0 && priceStep > 0 && stepValue > 0)
        require(commissionOpen >= 0 && commissionClose >= 0)
        val direction = if (side == "ЛОНГ") 1.0 else -1.0
        val gross = (exit - entry) * direction / priceStep * stepValue * quantity
        return gross - (commissionOpen + commissionClose) * quantity
    }

}
