package com.example.promo70.data.remote.quotes

import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.model.Quote
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Operaciones de cotización del cliente autenticado.
 * El cliente nunca envía precios; `productId` viaja como UUID público (contrato pedido al backend).
 */
class KarsysQuotesApi(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun requestQuote(
        baseUrl: String,
        accessToken: String,
        publicId: String,
        lines: List<QuoteLineRequest>
    ): Quote {
        val vars = buildJsonObject {
            put(
                "input",
                buildJsonObject {
                    put("publicId", publicId)
                    put("channel", "MOBILE")
                    put(
                        "lines",
                        JsonArray(
                            lines.map { line ->
                                buildJsonObject {
                                    put("productId", line.productPublicId)
                                    put("qty", line.quantity.toString())
                                }
                            }
                        )
                    )
                }
            )
        }
        return client.execute(
            baseUrl = baseUrl,
            query = REQUEST_QUOTE_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = RequestQuoteData.serializer()
        ).requestQuote.toQuote()
    }

    suspend fun myQuotes(baseUrl: String, accessToken: String, take: Int = 50): List<Quote> {
        val vars = buildJsonObject { put("take", take) }
        return client.execute(
            baseUrl = baseUrl,
            query = MY_QUOTES_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = MyQuotesData.serializer()
        ).myQuotes.map { it.toQuote() }
    }

    suspend fun quote(baseUrl: String, accessToken: String, publicId: String): Quote {
        val vars = buildJsonObject { put("publicId", publicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = QUOTE_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = QuoteData.serializer()
        ).quote.toQuote()
    }

    suspend fun convert(baseUrl: String, accessToken: String, publicId: String): Quote {
        val vars = buildJsonObject { put("publicId", publicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = CONVERT_QUOTE_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = ConvertQuoteData.serializer()
        ).convertQuoteToOrder.toQuote()
    }

    suspend fun requote(
        baseUrl: String,
        accessToken: String,
        publicId: String,
        newPublicId: String
    ): Quote {
        val vars = buildJsonObject {
            put("publicId", publicId)
            put("newPublicId", newPublicId)
        }
        return client.execute(
            baseUrl = baseUrl,
            query = REQUOTE_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = RequoteData.serializer()
        ).requote.toQuote()
    }

    companion object {
        private const val QUOTE_FIELDS =
            "publicId orderNumber status validUntil quoteExpired confirmedAt " +
                "exchangeRateVes subtotalUsd taxTotalUsd taxTotalVes totalUsd totalVes " +
                "saleLines { qty unitPriceUsd unitPriceVes subtotalUsd subtotalVes " +
                "taxPct taxAmountUsd taxAmountVes " +
                "product { publicId name oemCode } }"

        private val REQUEST_QUOTE_MUTATION = """
            mutation RequestQuote(${'$'}input: RequestQuoteInput!) {
              requestQuote(input: ${'$'}input) { $QUOTE_FIELDS }
            }
        """.trimIndent()

        private val MY_QUOTES_QUERY = """
            query MyQuotes(${'$'}take: Int) {
              myQuotes(take: ${'$'}take) { $QUOTE_FIELDS }
            }
        """.trimIndent()

        private val QUOTE_QUERY = """
            query Quote(${'$'}publicId: String!) {
              quote(publicId: ${'$'}publicId) { $QUOTE_FIELDS }
            }
        """.trimIndent()

        private val CONVERT_QUOTE_MUTATION = """
            mutation ConvertQuoteToOrder(${'$'}publicId: String!) {
              convertQuoteToOrder(publicId: ${'$'}publicId) { $QUOTE_FIELDS }
            }
        """.trimIndent()

        private val REQUOTE_MUTATION = """
            mutation Requote(${'$'}publicId: String!, ${'$'}newPublicId: String) {
              requote(publicId: ${'$'}publicId, newPublicId: ${'$'}newPublicId) { $QUOTE_FIELDS }
            }
        """.trimIndent()
    }
}
