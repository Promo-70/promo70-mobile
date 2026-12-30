package com.example.promo70.data.remote.orders

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.model.CustomerOrderPaymentStatus
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.DeliveryMode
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

class KarsysOrdersApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KarsysOrdersApi
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        api = KarsysOrdersApi()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun RecordedRequest.sentBody(): String = body?.utf8().orEmpty()

    private fun RecordedRequest.variables() =
        Json.parseToJsonElement(sentBody()).jsonObject["variables"]!!.jsonObject

    private fun orderJson(
        status: String = "RECEIVED",
        paymentStatus: String = "REPORTED"
    ): String = """
        {
          "publicId": "$ORDER_ID",
          "orderNumber": "VTA-2026-0001",
          "status": "$status",
          "paymentStatus": "$paymentStatus",
          "deliveryType": "DELIVERY",
          "deliveryAddress": "Av. Lara, Barquisimeto",
          "authorizedReceiver": "Carlos Mendoza",
          "exchangeRateVes": "950.000000",
          "taxTotalUsd": "16.00",
          "taxTotalVes": "15200.00",
          "totalUsd": "116.00",
          "totalVes": "110200.00",
          "balanceDueUsd": "116.00",
          "isCreditSale": false,
          "dueDate": null,
          "receivedAt": "2026-12-30T14:00:00.000Z",
          "sentAt": null,
          "deliveredAt": null,
          "cancelledAt": null,
          "cancelReason": null,
          "timeline": [
            { "status": "RECEIVED", "at": "2026-12-30T14:00:00.000Z" }
          ],
          "lines": [
            {
              "productId": "101",
              "internalSku": "BRK-001",
              "name": "Pastillas de freno Corolla",
              "qty": "2",
              "unitPriceUsd": "50.00",
              "unitPriceVes": "47500.00",
              "subtotalUsd": "100.00",
              "subtotalVes": "95000.00",
              "taxPct": "16",
              "taxAmountUsd": "16.00",
              "taxAmountVes": "15200.00"
            }
          ],
          "payments": [
            {
              "publicId": "pay-1",
              "status": "$paymentStatus",
              "amountOriginal": "116.00",
              "amountUsdEquivalent": "116.00",
              "paymentDate": "2026-12-30T14:15:00.000Z",
              "referenceNumber": "REF-991",
              "rejectionReason": null
            }
          ]
        }
    """.trimIndent()

    @Test
    fun myOrders_parsesOrdersTaxesTimelineAndNeverRequestsCost() = runTest {
        server.enqueue(
            MockResponse(code = 200, body = """{"data":{"myOrders":[${orderJson()}]}}""")
        )

        val orders = api.myOrders(baseUrl, "tok-1", status = "RECEIVED")

        assertEquals(1, orders.size)
        val order = orders.first()
        assertEquals(ORDER_ID, order.publicId)
        assertEquals("VTA-2026-0001", order.orderNumber)
        assertEquals(CustomerOrderStatus.RECEIVED, order.status)
        assertEquals(CustomerOrderPaymentStatus.REPORTED, order.paymentStatus)
        assertEquals(DeliveryMode.DISPATCH, order.deliveryType)
        assertEquals("100.00", order.subtotalUsd)
        assertEquals("95000.00", order.subtotalVes)
        assertEquals("16.00", order.taxTotalUsd)
        assertTrue(order.hasTax)
        assertTrue(order.canCustomerCancel)
        assertEquals(1, order.lines.size)
        assertEquals("16", order.lines.first().taxPct)

        val req = server.takeRequest()
        val body = req.sentBody()
        assertFalse(body.contains("costUsd"))
        assertFalse(body.contains("availableQty"))
        assertEquals("RECEIVED", req.variables()["status"]!!.jsonPrimitive.content)
    }

    @Test
    fun myOrder_andCancelMyOrder_sendPublicIdAndMapCancelledState() = runTest {
        server.enqueue(
            MockResponse(code = 200, body = """{"data":{"myOrder":${orderJson("SENT", "VERIFIED")}}}""")
        )
        val detail = api.myOrder(baseUrl, "tok-1", ORDER_ID)
        assertEquals(CustomerOrderStatus.SENT, detail.status)
        assertFalse(detail.canCustomerCancel)
        assertEquals(ORDER_ID, server.takeRequest().variables()["publicId"]!!.jsonPrimitive.content)

        server.enqueue(
            MockResponse(code = 200, body = """{"data":{"cancelMyOrder":${orderJson("CANCELLED", "NONE")}}}""")
        )
        val cancelled = api.cancelMyOrder(baseUrl, "tok-1", ORDER_ID)
        assertEquals(CustomerOrderStatus.CANCELLED, cancelled.status)
        assertEquals(ORDER_ID, server.takeRequest().variables()["publicId"]!!.jsonPrimitive.content)
    }

    @Test
    fun myReceipt_queriesRateFieldAndMapsLines() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "myReceipt": {
                          "publicId": "inv-1",
                          "documentNumber": "FC-000012",
                          "type": "FC",
                          "issueDate": "2026-12-30T15:00:00.000Z",
                          "rate": "950.000000",
                          "totalUsd": "116.00",
                          "totalVes": "110200.00",
                          "invoiceLines": [
                            {
                              "publicId": "invl-1",
                              "productId": "101",
                              "qty": "2",
                              "unitPriceUsd": "50.00",
                              "subtotalUsd": "100.00",
                              "taxAmountUsd": "16.00",
                              "totalUsd": "116.00",
                              "product": {
                                "publicId": "prod-uuid-1",
                                "name": "Pastillas de freno Corolla",
                                "oemCode": "04465-02220"
                              }
                            }
                          ]
                        }
                      }
                    }
                """.trimIndent()
            )
        )

        val receipt = api.myReceipt(baseUrl, "tok-1", ORDER_ID)

        assertEquals("FC-000012", receipt.documentNumber)
        assertEquals("950.000000", receipt.exchangeRateVes)
        assertEquals("100.00", receipt.subtotalUsd)
        assertEquals("16.00", receipt.taxTotalUsd)
        assertTrue(receipt.hasTax)
        assertEquals("116.00", receipt.totalUsd)
        assertEquals(1, receipt.lines.size)
        assertEquals("Pastillas de freno Corolla", receipt.lines.first().productName)

        val req = server.takeRequest()
        val body = req.sentBody()
        assertTrue(body.contains("rate"))
        assertFalse(body.contains("exchangeRateVes"))
        assertEquals(ORDER_ID, req.variables()["salePublicId"]!!.jsonPrimitive.content)
    }

    @Test
    fun myPurchaseHistory_andOrderDraft_preserveRn19AndMapTaxes() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "myPurchaseHistory": [
                          {
                            "productId": "101",
                            "internalSku": "BRK-001",
                            "name": "Pastillas de freno Corolla",
                            "timesPurchased": 3,
                            "totalQty": "6",
                            "lastQty": "2",
                            "lastPurchasedAt": "2026-12-20T10:00:00.000Z"
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )
        val history = api.myPurchaseHistory(baseUrl, "tok-1")
        assertEquals(1, history.size)
        assertEquals(3, history.first().timesPurchased)
        assertEquals("2", history.first().lastQty)
        server.takeRequest()

        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "orderDraft": {
                          "lines": [
                            {
                              "productId": "101",
                              "internalSku": "BRK-001",
                              "name": "Pastillas de freno Corolla",
                              "qty": "2",
                              "inStock": true,
                              "unitPriceUsd": "50.00",
                              "unitPriceVes": "47500.00",
                              "subtotalUsd": "100.00",
                              "subtotalVes": "95000.00",
                              "taxPct": "16",
                              "taxAmountUsd": "16.00",
                              "taxAmountVes": "15200.00"
                            }
                          ],
                          "omittedProductIds": ["999"],
                          "subtotalUsd": "100.00",
                          "taxTotalUsd": "16.00",
                          "taxTotalVes": "15200.00",
                          "totalUsd": "116.00",
                          "totalVes": "110200.00",
                          "rate": {
                            "value": "950.000000",
                            "effectiveDate": "2026-12-30",
                            "registeredAt": "2026-12-30T08:00:00.000Z"
                          }
                        }
                      }
                    }
                """.trimIndent()
            )
        )

        val draft = api.orderDraft(
            baseUrl = baseUrl,
            accessToken = "tok-1",
            lines = listOf(OrderLineInputRequest("101", "2"))
        )

        assertTrue(draft.allInStock)
        assertTrue(draft.hasTax)
        assertEquals("95000.00", draft.subtotalVes)
        assertEquals(listOf("999"), draft.omittedProductIds)
        assertEquals("116.00", draft.totalUsd)
        val req = server.takeRequest()
        val body = req.sentBody()
        assertFalse(body.contains("availableQty"))
        assertFalse(body.contains("costUsd"))
        val sentLine = req.variables()["input"]!!.jsonObject["lines"]!!.jsonArray[0].jsonObject
        assertEquals("101", sentLine["productId"]!!.jsonPrimitive.content)
        assertEquals("2", sentLine["qty"]!!.jsonPrimitive.content)
    }

    @Test
    fun placeOrder_fromLines_andFromQuote_sendMobileChannelAndDeliveryFields() = runTest {
        val responseBody = """
            {
              "data": {
                "placeOrder": {
                  "publicId": "$ORDER_ID",
                  "orderNumber": "VTA-2026-0002",
                  "deliveryType": "DELIVERY",
                  "exchangeRateVes": "950.000000",
                  "subtotalUsd": "100.00",
                  "taxTotalUsd": "16.00",
                  "taxTotalVes": "15200.00",
                  "totalUsd": "116.00",
                  "totalVes": "110200.00"
                }
              }
            }
        """.trimIndent()

        server.enqueue(MockResponse(code = 200, body = responseBody))
        val placedFromLines = api.placeOrder(
            baseUrl = baseUrl,
            accessToken = "tok-1",
            request = PlaceOrderRequest(
                publicId = ORDER_ID,
                lines = listOf(OrderLineInputRequest("101", "2")),
                deliveryMode = DeliveryMode.DISPATCH,
                deliveryAddress = "Av. Lara, Barquisimeto",
                authorizedReceiver = "Carlos Mendoza"
            )
        )
        assertEquals("VTA-2026-0002", placedFromLines.orderNumber)
        assertEquals(DeliveryMode.DISPATCH, placedFromLines.deliveryType)
        val linesInput = server.takeRequest().variables()["input"]!!.jsonObject
        assertEquals("MOBILE", linesInput["channel"]!!.jsonPrimitive.content)
        assertEquals(ORDER_ID, linesInput["publicId"]!!.jsonPrimitive.content)
        assertEquals("DELIVERY", linesInput["deliveryType"]!!.jsonPrimitive.content)
        assertEquals("Av. Lara, Barquisimeto", linesInput["deliveryAddress"]!!.jsonPrimitive.content)
        assertEquals("Carlos Mendoza", linesInput["authorizedReceiver"]!!.jsonPrimitive.content)

        server.enqueue(MockResponse(code = 200, body = responseBody))
        api.placeOrder(
            baseUrl = baseUrl,
            accessToken = "tok-1",
            request = PlaceOrderRequest(
                quotePublicId = QUOTE_ID,
                deliveryMode = DeliveryMode.STORE_PICKUP
            )
        )
        val quoteInput = server.takeRequest().variables()["input"]!!.jsonObject
        assertEquals(QUOTE_ID, quoteInput["quotePublicId"]!!.jsonPrimitive.content)
        assertEquals("PICKUP", quoteInput["deliveryType"]!!.jsonPrimitive.content)
        assertFalse(quoteInput.containsKey("lines"))
    }

    @Test
    fun placeOrder_expiredQuoteConflict_exposesRequoteFlag() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Cotización vencida.","extensions":{"code":"CONFLICT","details":{"field":"validUntil","requote":true}}}]}"""
            )
        )

        try {
            api.placeOrder(
                baseUrl = baseUrl,
                accessToken = "tok-1",
                request = PlaceOrderRequest(quotePublicId = QUOTE_ID)
            )
            throw AssertionError("Se esperaba KarsysGraphQlException")
        } catch (ex: KarsysGraphQlException) {
            assertEquals("CONFLICT", ex.code)
            assertTrue(ex.requote)
        }
    }

    companion object {
        private const val ORDER_ID = "019b0000-0000-7000-8000-000000000101"
        private const val QUOTE_ID = "019b0000-0000-7000-8000-000000000202"
    }
}
