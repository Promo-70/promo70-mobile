package com.example.promo70.data.remote.quotes

import com.example.promo70.data.remote.ScalarString
import com.example.promo70.model.Quote
import com.example.promo70.model.QuoteLine
import com.example.promo70.model.QuoteStatus
import kotlinx.serialization.Serializable

/** Referencia pública del producto en una línea. Nunca incluye costo (RN-19). */
@Serializable
data class QuoteProductRefDto(
    val publicId: String,
    val name: String,
    val oemCode: String
)

@Serializable
data class SaleQuoteLineDto(
    val qty: ScalarString,
    val unitPriceUsd: ScalarString,
    val unitPriceVes: ScalarString,
    val subtotalUsd: ScalarString,
    val subtotalVes: ScalarString,
    val taxPct: ScalarString = "0",
    val taxAmountUsd: ScalarString = "0.00",
    val taxAmountVes: ScalarString = "0.00",
    val product: QuoteProductRefDto
)

/** Cotización tal como la devuelve `Sale` en las operaciones de cotización. */
@Serializable
data class SaleQuoteDto(
    val publicId: String,
    val orderNumber: String,
    val status: String,
    val validUntil: String? = null,
    val quoteExpired: Boolean? = null,
    val confirmedAt: String? = null,
    val exchangeRateVes: ScalarString,
    val subtotalUsd: ScalarString = "",
    val taxTotalUsd: ScalarString = "0.00",
    val taxTotalVes: ScalarString = "0.00",
    val totalUsd: ScalarString,
    val totalVes: ScalarString,
    val saleLines: List<SaleQuoteLineDto> = emptyList()
)

@Serializable
data class RequestQuoteData(val requestQuote: SaleQuoteDto)

@Serializable
data class MyQuotesData(val myQuotes: List<SaleQuoteDto>)

@Serializable
data class QuoteData(val quote: SaleQuoteDto)

@Serializable
data class ConvertQuoteData(val convertQuoteToOrder: SaleQuoteDto)

@Serializable
data class RequoteData(val requote: SaleQuoteDto)

/** Línea que el cliente envía al pedir cotización. El servidor pone los precios. */
data class QuoteLineRequest(
    val productPublicId: String,
    val quantity: Int
)

/**
 * Traduce el `Sale` del backend al modelo de dominio.
 * `QUOTATION` vencida pasa a [QuoteStatus.EXPIRED]; el resto se mapea uno a uno.
 */
fun SaleQuoteDto.toQuote(): Quote {
    val mapped = when (status) {
        "QUOTATION" -> if (quoteExpired == true) QuoteStatus.EXPIRED else QuoteStatus.ACTIVE
        "CONFIRMED" -> QuoteStatus.CONFIRMED
        "CANCELLED" -> QuoteStatus.CANCELLED
        else -> QuoteStatus.ACTIVE
    }
    return Quote(
        publicId = publicId,
        orderNumber = orderNumber,
        status = mapped,
        validUntil = validUntil,
        confirmedAt = confirmedAt,
        exchangeRateVes = exchangeRateVes,
        totalUsd = totalUsd,
        totalVes = totalVes,
        subtotalUsd = subtotalUsd.ifBlank { totalUsd },
        taxTotalUsd = taxTotalUsd,
        taxTotalVes = taxTotalVes,
        lines = saleLines.map { line ->
            QuoteLine(
                productPublicId = line.product.publicId,
                name = line.product.name,
                oemCode = line.product.oemCode,
                quantity = line.qty,
                unitPriceUsd = line.unitPriceUsd,
                unitPriceVes = line.unitPriceVes,
                subtotalUsd = line.subtotalUsd,
                subtotalVes = line.subtotalVes,
                taxPct = line.taxPct,
                taxAmountUsd = line.taxAmountUsd,
                taxAmountVes = line.taxAmountVes
            )
        }
    )
}
