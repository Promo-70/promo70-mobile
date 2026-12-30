package com.example.promo70.model

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.Serializable

/** Estado visible de una cotización del cliente. */
@Serializable
enum class QuoteStatus(val displayLabel: String) {
    ACTIVE("Vigente"),
    EXPIRED("Vencida"),
    CONFIRMED("Confirmada"),
    CANCELLED("Cancelada")
}

/** Línea de una cotización con los precios e impuestos congelados por el servidor. */
@Serializable
data class QuoteLine(
    val productPublicId: String,
    val name: String,
    val oemCode: String,
    val quantity: String,
    val unitPriceUsd: String,
    val unitPriceVes: String,
    val subtotalUsd: String,
    val subtotalVes: String,
    val taxPct: String = "0",
    val taxAmountUsd: String = "0.00",
    val taxAmountVes: String = "0.00"
) {
    /** Indica si la línea tiene impuesto aplicado mayor a cero. */
    val hasTax: Boolean
        get() = (taxPct.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
}

/**
 * Cotización de dominio. Los montos VES, el desglose de impuestos y [exchangeRateVes]
 * son los que congeló el backend (RN-05).
 */
@Serializable
data class Quote(
    val publicId: String,
    val orderNumber: String,
    val status: QuoteStatus,
    val validUntil: String?,
    val confirmedAt: String?,
    val exchangeRateVes: String,
    val totalUsd: String,
    val totalVes: String,
    val lines: List<QuoteLine>,
    val subtotalUsd: String = "",
    val taxTotalUsd: String = "0.00",
    val taxTotalVes: String = "0.00"
) {
    /** Indica si la cotización incluye impuestos sumados sobre el subtotal. */
    val hasTax: Boolean
        get() = (taxTotalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO

    /** Subtotal efectivo en USD, usando [totalUsd] como respaldo para caché previa a v2.8. */
    val effectiveSubtotalUsd: String
        get() = subtotalUsd.ifBlank { totalUsd }

    /** Subtotal efectivo en VES (`totalVes - taxTotalVes`) usando aritmética decimal exacta. */
    val effectiveSubtotalVes: String
        get() {
            val total = totalVes.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val tax = taxTotalVes.toBigDecimalOrNull() ?: BigDecimal.ZERO
            return total.subtract(tax).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString()
        }
}

/** Copia local de las cotizaciones, con la fecha de la última carga remota. */
@Serializable
data class QuotesSnapshot(
    val quotes: List<Quote>,
    val updatedAtEpochMillis: Long,
    val fromCache: Boolean
)
