package com.example.promo70.data.remote.quotes

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.model.QuoteStatus
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysQuotesApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KarsysQuotesApi
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        api = KarsysQuotesApi()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun RecordedRequest.sentBody(): String = body?.utf8().orEmpty()

    private fun RecordedRequest.variables() =
        Json.parseToJsonElement(sentBody()).jsonObject["variables"]!!.jsonObject

    private fun saleJson(
        status: String,
        quoteExpired: Boolean? = false,
        publicId: String = QUOTE_ID
    ): String {
        val expired = if (quoteExpired == null) "null" else quoteExpired.toString()
        return """
            {
              "publicId": "$publicId",
              "orderNumber": "COT-1001",
              "status": "$status",
              "validUntil": "2026-12-30T16:00:00.000Z",
              "quoteExpired": $expired,
              "confirmedAt": null,
              "exchangeRateVes": "948.966400",
              "subtotalUsd": "64.00",
              "taxTotalUsd": "10.24",
              "taxTotalVes": "9717.42",
              "totalUsd": "74.24",
              "totalVes": "70451.27",
              "saleLines": [
                {
                  "qty": "2",
                  "unitPriceUsd": "32.00",
                  "unitPriceVes": "30366.92",
                  "subtotalUsd": "64.00",
                  "subtotalVes": "60733.85",
                  "taxPct": "16",
                  "taxAmountUsd": "10.24",
                  "taxAmountVes": "9717.42",
                  "product": {
                    "publicId": "$PRODUCT_ID",
                    "name": "Pastillas de freno delanteras Toyota Corolla",
                    "oemCode": "04465-02220"
                  }
                }
              ]
            }
        """.trimIndent()
    }

    @Test
    fun requestQuote_sendsMobileChannelAndPublicIds() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"requestQuote":${saleJson("QUOTATION")}}}"""
            )
        )

        val quote = api.requestQuote(
            baseUrl = baseUrl,
            accessToken = "token-1",
            publicId = QUOTE_ID,
            lines = listOf(QuoteLineRequest(PRODUCT_ID, 2))
        )

        assertEquals(QUOTE_ID, quote.publicId)
        assertEquals("COT-1001", quote.orderNumber)
        assertEquals(QuoteStatus.ACTIVE, quote.status)
        assertEquals("64.00", quote.subtotalUsd)
        assertEquals("10.24", quote.taxTotalUsd)
        assertEquals("9717.42", quote.taxTotalVes)
        assertTrue(quote.hasTax)
        val body = server.takeRequest().sentBody()
        val input = Json.parseToJsonElement(body).jsonObject["variables"]!!.jsonObject["input"]!!.jsonObject
        assertFalse(input.toString().contains("unitPrice"))
        assertEquals("MOBILE", input["channel"]!!.jsonPrimitive.content)
        assertEquals(QUOTE_ID, input["publicId"]!!.jsonPrimitive.content)
        val line = input["lines"]!!.jsonArray[0].jsonObject
        assertEquals(PRODUCT_ID, line["productId"]!!.jsonPrimitive.content)
        assertEquals("2", line["qty"]!!.jsonPrimitive.content)
        assertTrue(line["productId"]!!.jsonPrimitive.isString)
        assertTrue(line["qty"]!!.jsonPrimitive.isString)
    }

    @Test
    fun toQuote_mapsStatuses() {
        assertEquals(QuoteStatus.EXPIRED, saleDto("QUOTATION", true).toQuote().status)
        assertEquals(QuoteStatus.ACTIVE, saleDto("QUOTATION", false).toQuote().status)
        assertEquals(QuoteStatus.CONFIRMED, saleDto("CONFIRMED", null).toQuote().status)
        assertEquals(QuoteStatus.CANCELLED, saleDto("CANCELLED", null).toQuote().status)
    }

    @Test
    fun myQuotes_parsesLinesAndTaxBreakdownWithoutCost() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"myQuotes":[${saleJson("QUOTATION")}]}}"""
            )
        )

        val quotes = api.myQuotes(baseUrl, "token-1")

        assertEquals(1, quotes.size)
        val quote = quotes.first()
        assertEquals("64.00", quote.effectiveSubtotalUsd)
        assertEquals("10.24", quote.taxTotalUsd)
        assertEquals("74.24", quote.totalUsd)
        val line = quote.lines.first()
        assertEquals(PRODUCT_ID, line.productPublicId)
        assertEquals("04465-02220", line.oemCode)
        assertEquals("16", line.taxPct)
        assertEquals("10.24", line.taxAmountUsd)
        assertEquals("9717.42", line.taxAmountVes)
        assertTrue(line.hasTax)
        val body = server.takeRequest().sentBody()
        assertFalse(body.contains("costUsd"))
        assertTrue(body.contains("taxTotalUsd"))
        assertTrue(body.contains("taxPct"))
        assertTrue(body.contains("product { publicId name oemCode }") || body.contains("publicId name oemCode"))
    }

    @Test
    fun convert_conflictCarriesRequote() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"La cotización venció.","extensions":{"code":"CONFLICT","details":{"field":"validUntil","requote":true}}}]}"""
            )
        )

        try {
            api.convert(baseUrl, "token-1", QUOTE_ID)
            throw AssertionError("Se esperaba CONFLICT")
        } catch (ex: KarsysGraphQlException) {
            assertEquals("CONFLICT", ex.code)
            assertTrue(ex.requote)
        }
    }

    @Test
    fun requote_sendsBothIds() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"requote":${saleJson("QUOTATION", publicId = NEW_QUOTE_ID)}}}"""
            )
        )

        val quote = api.requote(baseUrl, "token-1", QUOTE_ID, NEW_QUOTE_ID)

        assertEquals(NEW_QUOTE_ID, quote.publicId)
        val vars = server.takeRequest().variables()
        assertEquals(QUOTE_ID, vars["publicId"]!!.jsonPrimitive.content)
        assertEquals(NEW_QUOTE_ID, vars["newPublicId"]!!.jsonPrimitive.content)
    }

    private fun saleDto(status: String, quoteExpired: Boolean?): SaleQuoteDto {
        return Json { ignoreUnknownKeys = true }.decodeFromString(
            SaleQuoteDto.serializer(),
            saleJson(status, quoteExpired)
        )
    }

    companion object {
        private const val QUOTE_ID = "019b0000-0000-7000-8000-000000000001"
        private const val NEW_QUOTE_ID = "019b0000-0000-7000-8000-000000000002"
        private const val PRODUCT_ID = "01a249ef-a34a-700f-bce6-a0bae148ebed"
    }
}
