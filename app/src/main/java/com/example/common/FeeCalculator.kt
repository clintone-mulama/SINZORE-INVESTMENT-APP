package com.example.common

import kotlin.math.floor

/**
 * Safaricom Buy Goods (Business Till) to Mobile Number disbursement fee calculator.
 *
 * Rounding rule: Decimal amounts are normalized to whole KES using half-up rounding
 * (`floor(amount + 0.5).toLong()`), matching JavaScript's `Math.round(amount)` exactly
 * for positive numbers so Android and backend fee lookups always agree to the shilling.
 */
object FeeCalculator {
    const val MIN_BUY_GOODS_AMOUNT = 1L
    const val MAX_BUY_GOODS_AMOUNT = 250_000L

    private data class TariffBand(val min: Long, val max: Long, val fee: Double)

    private val BUY_GOODS_TO_MOBILE_TARIFFS = listOf(
        TariffBand(1L, 100L, 0.0),
        TariffBand(101L, 500L, 4.0),
        TariffBand(501L, 1_000L, 7.0),
        TariffBand(1_001L, 1_500L, 12.0),
        TariffBand(1_501L, 2_500L, 17.0),
        TariffBand(2_501L, 3_500L, 27.0),
        TariffBand(3_501L, 5_000L, 29.0),
        TariffBand(5_001L, 7_500L, 39.0),
        TariffBand(7_501L, 10_000L, 45.0),
        TariffBand(10_001L, 15_000L, 50.0),
        TariffBand(15_001L, 20_000L, 53.0),
        TariffBand(20_001L, 250_000L, 54.0)
    )

    fun normalizeKesAmount(amount: Double): Long {
        require(!amount.isNaN() && !amount.isInfinite() && amount > 0.0) {
            "Amount must be a finite number greater than zero."
        }
        val normalized = floor(amount + 0.5).toLong()
        require(normalized >= MIN_BUY_GOODS_AMOUNT) {
            "Amount must normalize to at least KES $MIN_BUY_GOODS_AMOUNT."
        }
        require(normalized <= MAX_BUY_GOODS_AMOUNT) {
            "Amount exceeds maximum Buy Goods to Mobile limit of KES 250,000."
        }
        return normalized
    }

    /**
     * Calculates the Safaricom Buy Goods (Business Till) to Mobile Number disbursement fee in KES.
     *
     * @throws IllegalArgumentException if amount is NaN, infinite, <= 0, normalized < 1, or normalized > 250,000.
     */
    fun calculateBuyGoodsToMobileFee(amount: Double): Double {
        val normalized = normalizeKesAmount(amount)
        val band = BUY_GOODS_TO_MOBILE_TARIFFS.firstOrNull { normalized in it.min..it.max }
            ?: throw IllegalArgumentException("No Buy Goods to Mobile tariff band defined for KES $normalized.")
        return band.fee
    }

    /**
     * Non-throwing variant for live compose UI previews while a user types.
     */
    fun calculateBuyGoodsToMobileFeeOrNull(amount: Double): Double? =
        runCatching { calculateBuyGoodsToMobileFee(amount) }.getOrNull()
}
