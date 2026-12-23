package com.example.promo70.model

import kotlinx.serialization.Serializable

/** Estado visible de una cotización del cliente. */
@Serializable
enum class QuoteStatus(val displayLabel: String) {
    ACTIVE("Vigente"),
    EXPIRED("Vencida"),
    CONFIRMED("Confirmada"),
    CANCELLED("Cancelada")
}

/** Línea de una cotización con los precios congelados por el servidor. */
@Serializable
data class QuoteLine(
    val productPublicId: String,
    val name: String,
    val oemCode: String,
    val quantity: String,
    val unitPriceUsd: String,
    val unitPriceVes: String,
    val subtotalUsd: String,
    val subtotalVes: String
)

/**
 * Cotización de dominio. Los montos VES y [exchangeRateVes] son los que congeló el backend (RN-05).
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
    val lines: List<QuoteLine>
)

/** Copia local de las cotizaciones, con la fecha de la última carga remota. */
@Serializable
data class QuotesSnapshot(
    val quotes: List<Quote>,
    val updatedAtEpochMillis: Long,
    val fromCache: Boolean
)
