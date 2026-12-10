package com.example.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class FeeCalculatorTest {

    @Test
    fun `all 12 Buy Goods to Mobile tariff bands return exact fees at lower, mid, and upper boundaries`() {
        val bands = listOf(
            Triple(1L, 100L, 0.0),
            Triple(101L, 500L, 4.0),
            Triple(501L, 1_000L, 7.0),
            Triple(1_001L, 1_500L, 12.0),
            Triple(1_501L, 2_500L, 17.0),
            Triple(2_501L, 3_500L, 27.0),
            Triple(3_501L, 5_000L, 29.0),
            Triple(5_001L, 7_500L, 39.0),
            Triple(7_501L, 10_000L, 45.0),
            Triple(10_001L, 15_000L, 50.0),
            Triple(15_001L, 20_000L, 53.0),
            Triple(20_001L, 250_000L, 54.0)
        )

        for ((min, max, expectedFee) in bands) {
            assertEquals("Min $min", expectedFee, FeeCalculator.calculateBuyGoodsToMobileFee(min.toDouble()), 0.0)
            assertEquals("Max $max", expectedFee, FeeCalculator.calculateBuyGoodsToMobileFee(max.toDouble()), 0.0)
            val mid = (min + max) / 2
            assertEquals("Mid $mid", expectedFee, FeeCalculator.calculateBuyGoodsToMobileFee(mid.toDouble()), 0.0)
        }
    }

    @Test
    fun `half-up decimal rounding aligns with JavaScript Math round`() {
        assertEquals(0.0, FeeCalculator.calculateBuyGoodsToMobileFee(0.5), 0.0)
        assertEquals(0.0, FeeCalculator.calculateBuyGoodsToMobileFee(100.49), 0.0)
        assertEquals(4.0, FeeCalculator.calculateBuyGoodsToMobileFee(100.5), 0.0)
        assertEquals(4.0, FeeCalculator.calculateBuyGoodsToMobileFee(500.49), 0.0)
        assertEquals(7.0, FeeCalculator.calculateBuyGoodsToMobileFee(500.5), 0.0)
        assertEquals(54.0, FeeCalculator.calculateBuyGoodsToMobileFee(250_000.4), 0.0)
    }

    @Test
    fun `invalid amounts throw IllegalArgumentException and OrNull returns null`() {
        val invalidAmounts = listOf(
            0.0,
            0.49,
            -1.0,
            -1000.0,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            250_000.5,
            250_001.0
        )

        for (bad in invalidAmounts) {
            assertThrows(IllegalArgumentException::class.java) {
                FeeCalculator.calculateBuyGoodsToMobileFee(bad)
            }
            assertNull(FeeCalculator.calculateBuyGoodsToMobileFeeOrNull(bad))
        }
    }
}
