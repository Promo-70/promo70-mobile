package com.example.promo70.domain

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BimonetaryAndUuidV7Test {

    @Test
    fun calculateVesAmount_usesExactBigDecimalHalfUpRounding() {
        val ves = BimonetaryCalculator.calculateVesAmount(
            usdAmount = "28.50",
            bcvRate = BimonetaryCalculator.RATE_BCV_BASE,
            quantity = 1
        )
        assertEquals(BigDecimal("1333.80"), ves)
        assertEquals("1.333,80", BimonetaryCalculator.formatVes("28.50", BimonetaryCalculator.RATE_BCV_BASE, 1))
    }

    @Test
    fun sumLinesUsd_andFormatting_areExactWithoutFloatingPointDrift() {
        val total = BimonetaryCalculator.sumLinesUsd(
            listOf(
                "11.50" to 2,
                "36.00" to 1,
                "9.50" to 3
            )
        )
        assertEquals("87.50", total)
        assertEquals("87,50 USD", BimonetaryCalculator.formatUsd(total))
        assertEquals("46,80", BimonetaryCalculator.formatBcvRate(BimonetaryCalculator.RATE_BCV_BASE))
        assertEquals("48,20", BimonetaryCalculator.formatBcvRate(BimonetaryCalculator.RATE_BCV_CONFLICT))
    }

    @Test
    fun invalidMonetaryInputs_fallbackGracefullyToZero() {
        assertEquals(BigDecimal("0.00"), BimonetaryCalculator.calculateVesAmount("invalid", "46.800000"))
        assertEquals("0,00 USD", BimonetaryCalculator.formatUsd("bad"))
    }

    @Test
    fun uuidV7Generator_producesValidSortableRfc9562Identifiers() {
        val early = UuidV7Generator.generate(epochMillis = 1_700_000_000_000L)
        val later = UuidV7Generator.generate(epochMillis = 1_700_000_005_000L)

        assertTrue(UuidV7Generator.isValidUuidV7(early))
        assertTrue(UuidV7Generator.isValidUuidV7(later))
        assertNotEquals(early, later)
        assertTrue("UUIDv7 con mayor timestamp debe ordenarse lexicográficamente después", later > early)

        val generatedSet = (1..100).map { UuidV7Generator.generate() }.toSet()
        assertEquals(100, generatedSet.size)
    }

    @Test
    fun domainErrorCode_formatsNormalizedAreaNumberPrefix() {
        val formatted = DomainErrorCode.DETERMINANT_VARIANT_REQUIRED.formatWithDetail(
            "Selecciona Motorización."
        )
        assertEquals("[CAT-001] Selecciona Motorización.", formatted)
        assertTrue(DomainErrorCode.SYNC_STOCK_OR_RATE_CONFLICT.formatWithDetail().startsWith("[SE-002]"))
    }
}
