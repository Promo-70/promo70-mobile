package com.example.promo70.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Calculadora bimonetaria exacta basada en [BigDecimal] (RN-04, RN-05).
 *
 * Todos los montos monetarios se transportan como cadenas decimales exactas (`Decimal`)
 * para evitar errores de representación en punto flotante:
 * - Precios y totales: `decimal(18,2)`
 * - Tasas de cambio BCV: `decimal(18,6)`
 */
object BimonetaryCalculator {

    const val RATE_BCV_BASE: String = "46.800000"
    const val RATE_BCV_CONFLICT: String = "48.200000"

    private const val MONETARY_SCALE = 2
    private const val RATE_SCALE = 6

    private val venezuelaSymbols = DecimalFormatSymbols(Locale.forLanguageTag("es-VE")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    /**
     * Calcula el equivalente en bolívares (VES) con redondeo `HALF_UP` a 2 decimales
     * a partir de un monto unitario en USD, la tasa oficial BCV y la cantidad.
     */
    fun calculateVesAmount(
        usdAmount: String,
        bcvRate: String,
        quantity: Int = 1
    ): BigDecimal {
        return try {
            val usd = BigDecimal(usdAmount.trim()).setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
            val rate = BigDecimal(bcvRate.trim()).setScale(RATE_SCALE, RoundingMode.HALF_UP)
            val qty = BigDecimal.valueOf(quantity.toLong())
            usd.multiply(rate).multiply(qty).setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        } catch (_: NumberFormatException) {
            BigDecimal.ZERO.setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        }
    }

    /**
     * Suma de forma exacta una lista de pares `(precioUnitarioUsd, cantidad)` devolviendo
     * un texto canónico `decimal(18,2)` con punto decimal (ej. `"42.50"`).
     */
    fun sumLinesUsd(lines: List<Pair<String, Int>>): String {
        val total = lines.fold(BigDecimal.ZERO) { acc, (unitUsd, qty) ->
            val unit = try {
                BigDecimal(unitUsd.trim()).setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
            } catch (_: NumberFormatException) {
                BigDecimal.ZERO
            }
            acc.add(unit.multiply(BigDecimal.valueOf(qty.toLong())))
        }.setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        return total.toPlainString()
    }

    /**
     * Formatea un monto en VES con separador de miles `.` y coma decimal `,` (ej. `"1.333,80"`).
     */
    fun formatVes(
        usdAmount: String,
        bcvRate: String,
        quantity: Int = 1
    ): String {
        val ves = calculateVesAmount(usdAmount, bcvRate, quantity)
        return formatLocalizedDecimal(ves)
    }

    /**
     * Formatea un monto en USD visible al usuario (ej. `"28,50 USD"`).
     */
    fun formatUsd(usdAmount: String): String {
        val parsed = try {
            BigDecimal(usdAmount.trim()).setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        } catch (_: NumberFormatException) {
            BigDecimal.ZERO.setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        }
        return "${formatLocalizedDecimal(parsed)} USD"
    }

    /**
     * Formatea la tasa oficial BCV a 2 decimales visibles (ej. `"46,80"`).
     */
    fun formatBcvRate(rateString: String): String {
        val parsed = try {
            BigDecimal(rateString.trim()).setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        } catch (_: NumberFormatException) {
            BigDecimal.ZERO.setScale(MONETARY_SCALE, RoundingMode.HALF_UP)
        }
        return formatLocalizedDecimal(parsed)
    }

    private fun formatLocalizedDecimal(value: BigDecimal): String {
        val formatter = DecimalFormat("#,##0.00", venezuelaSymbols)
        return formatter.format(value)
    }
}
