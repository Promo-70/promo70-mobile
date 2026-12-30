package com.example.promo70.data.remote.orders

import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerReceipt
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderDraft
import com.example.promo70.model.PlacedOrderSummary
import com.example.promo70.model.PurchaseHistoryItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Cliente GraphQL para pedidos en línea, seguimiento, cancelación, historial de recompra
 * y comprobantes del cliente (`GC-05`, `GC-06`, `GC-08`, `GC-09`, `AF-06`).
 *
 * Cumple RN-19 y RN-24: nunca solicita costos internos, márgenes, cantidades exactas de almacén
 * ni ubicaciones físicas.
 */
class KarsysOrdersApi(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun myOrders(
        baseUrl: String,
        accessToken: String,
        status: String? = null,
        skip: Int = 0,
        take: Int = 50
    ): List<CustomerOrder> {
        val vars = buildJsonObject {
            if (!status.isNullOrBlank()) put("status", status)
            put("skip", skip)
            put("take", take)
        }
        return client.execute(
            baseUrl = baseUrl,
            query = MY_ORDERS_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = MyOrdersData.serializer()
        ).myOrders.map { it.toCustomerOrder() }
    }

    suspend fun myOrder(
        baseUrl: String,
        accessToken: String,
        publicId: String
    ): CustomerOrder {
        val vars = buildJsonObject { put("publicId", publicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = MY_ORDER_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = MyOrderData.serializer()
        ).myOrder.toCustomerOrder()
    }

    suspend fun cancelMyOrder(
        baseUrl: String,
        accessToken: String,
        publicId: String
    ): CustomerOrder {
        val vars = buildJsonObject { put("publicId", publicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = CANCEL_MY_ORDER_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = CancelMyOrderData.serializer()
        ).cancelMyOrder.toCustomerOrder()
    }

    suspend fun myReceipt(
        baseUrl: String,
        accessToken: String,
        salePublicId: String
    ): CustomerReceipt {
        val vars = buildJsonObject { put("salePublicId", salePublicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = MY_RECEIPT_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = MyReceiptData.serializer()
        ).myReceipt.toCustomerReceipt()
    }

    suspend fun myPurchaseHistory(
        baseUrl: String,
        accessToken: String,
        skip: Int = 0,
        take: Int = 50
    ): List<PurchaseHistoryItem> {
        val vars = buildJsonObject {
            put("skip", skip)
            put("take", take)
        }
        return client.execute(
            baseUrl = baseUrl,
            query = MY_PURCHASE_HISTORY_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = MyPurchaseHistoryData.serializer()
        ).myPurchaseHistory.map { it.toPurchaseHistoryItem() }
    }

    suspend fun orderDraft(
        baseUrl: String,
        accessToken: String,
        lines: List<OrderLineInputRequest>
    ): OrderDraft {
        val vars = buildJsonObject {
            put(
                "input",
                buildJsonObject {
                    put(
                        "lines",
                        JsonArray(
                            lines.map { line ->
                                buildJsonObject {
                                    put("productId", line.productId)
                                    put("qty", line.quantity)
                                }
                            }
                        )
                    )
                }
            )
        }
        return client.execute(
            baseUrl = baseUrl,
            query = ORDER_DRAFT_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = OrderDraftData.serializer()
        ).orderDraft.toOrderDraft()
    }

    suspend fun placeOrder(
        baseUrl: String,
        accessToken: String,
        request: PlaceOrderRequest
    ): PlacedOrderSummary {
        val deliveryType = when (request.deliveryMode) {
            DeliveryMode.DISPATCH -> "DELIVERY"
            DeliveryMode.STORE_PICKUP -> "PICKUP"
        }
        val vars = buildJsonObject {
            put(
                "input",
                buildJsonObject {
                    put("channel", "MOBILE")
                    put("deliveryType", deliveryType)
                    if (!request.quotePublicId.isNullOrBlank()) {
                        put("quotePublicId", request.quotePublicId)
                    } else {
                        if (!request.publicId.isNullOrBlank()) {
                            put("publicId", request.publicId)
                        }
                        put(
                            "lines",
                            JsonArray(
                                request.lines.map { line ->
                                    buildJsonObject {
                                        put("productId", line.productId)
                                        put("qty", line.quantity)
                                    }
                                }
                            )
                        )
                    }
                    if (request.deliveryMode == DeliveryMode.DISPATCH) {
                        request.deliveryAddress?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            put("deliveryAddress", it)
                        }
                        request.authorizedReceiver?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            put("authorizedReceiver", it)
                        }
                    }
                }
            )
        }
        return client.execute(
            baseUrl = baseUrl,
            query = PLACE_ORDER_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = PlaceOrderData.serializer()
        ).placeOrder.toPlacedOrderSummary()
    }

    companion object {
        private const val ORDER_STATUS_VIEW_FIELDS =
            "publicId orderNumber status paymentStatus deliveryType deliveryAddress authorizedReceiver " +
                "exchangeRateVes taxTotalUsd taxTotalVes totalUsd totalVes balanceDueUsd " +
                "isCreditSale dueDate receivedAt sentAt deliveredAt cancelledAt cancelReason " +
                "timeline { status at } " +
                "lines { productId internalSku name qty unitPriceUsd unitPriceVes subtotalUsd subtotalVes taxPct taxAmountUsd taxAmountVes } " +
                "payments { publicId status amountOriginal amountUsdEquivalent paymentDate referenceNumber rejectionReason }"

        private val MY_ORDERS_QUERY = """
            query MyOrders(${'$'}status: String, ${'$'}skip: Int, ${'$'}take: Int) {
              myOrders(status: ${'$'}status, skip: ${'$'}skip, take: ${'$'}take) { $ORDER_STATUS_VIEW_FIELDS }
            }
        """.trimIndent()

        private val MY_ORDER_QUERY = """
            query MyOrder(${'$'}publicId: String!) {
              myOrder(publicId: ${'$'}publicId) { $ORDER_STATUS_VIEW_FIELDS }
            }
        """.trimIndent()

        private val CANCEL_MY_ORDER_MUTATION = """
            mutation CancelMyOrder(${'$'}publicId: String!) {
              cancelMyOrder(publicId: ${'$'}publicId) { $ORDER_STATUS_VIEW_FIELDS }
            }
        """.trimIndent()

        private val MY_RECEIPT_QUERY = """
            query MyReceipt(${'$'}salePublicId: String!) {
              myReceipt(salePublicId: ${'$'}salePublicId) {
                publicId
                documentNumber
                type
                issueDate
                rate
                totalUsd
                totalVes
                invoiceLines {
                  publicId
                  productId
                  qty
                  unitPriceUsd
                  subtotalUsd
                  taxAmountUsd
                  totalUsd
                  product {
                    name
                    oemCode
                  }
                }
              }
            }
        """.trimIndent()

        private val MY_PURCHASE_HISTORY_QUERY = """
            query MyPurchaseHistory(${'$'}skip: Int, ${'$'}take: Int) {
              myPurchaseHistory(skip: ${'$'}skip, take: ${'$'}take) {
                productId
                internalSku
                name
                timesPurchased
                totalQty
                lastQty
                lastPurchasedAt
              }
            }
        """.trimIndent()

        private val ORDER_DRAFT_QUERY = """
            query OrderDraft(${'$'}input: OrderDraftInput!) {
              orderDraft(input: ${'$'}input) {
                lines {
                  productId
                  internalSku
                  name
                  qty
                  inStock
                  unitPriceUsd
                  unitPriceVes
                  subtotalUsd
                  subtotalVes
                  taxPct
                  taxAmountUsd
                  taxAmountVes
                }
                omittedProductIds
                subtotalUsd
                taxTotalUsd
                taxTotalVes
                totalUsd
                totalVes
                rate {
                  value
                  effectiveDate
                  registeredAt
                }
              }
            }
        """.trimIndent()

        private val PLACE_ORDER_MUTATION = """
            mutation PlaceOrder(${'$'}input: PlaceOrderInput!) {
              placeOrder(input: ${'$'}input) {
                publicId
                orderNumber
                deliveryType
                exchangeRateVes
                subtotalUsd
                taxTotalUsd
                taxTotalVes
                totalUsd
                totalVes
              }
            }
        """.trimIndent()
    }
}
