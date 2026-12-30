package com.example.promo70.data.remote.orders

import com.example.promo70.data.remote.ScalarString
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrderLine
import com.example.promo70.model.CustomerOrderPayment
import com.example.promo70.model.CustomerOrderPaymentStatus
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.CustomerOrderTimelineEvent
import com.example.promo70.model.CustomerReceipt
import com.example.promo70.model.CustomerReceiptLine
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderDraft
import com.example.promo70.model.OrderDraftLine
import com.example.promo70.model.OrderDraftRate
import com.example.promo70.model.PlacedOrderSummary
import com.example.promo70.model.PurchaseHistoryItem
import kotlinx.serialization.Serializable

/** Línea enviada al servidor para `orderDraft` y `placeOrder(lines)`. Nunca incluye precios. */
data class OrderLineInputRequest(
    val productId: String,
    val quantity: String
)

/** Parámetros para `placeOrder` desde líneas o desde una cotización vigente (`GC-05`). */
data class PlaceOrderRequest(
    val publicId: String? = null,
    val quotePublicId: String? = null,
    val lines: List<OrderLineInputRequest> = emptyList(),
    val deliveryMode: DeliveryMode = DeliveryMode.STORE_PICKUP,
    val deliveryAddress: String? = null,
    val authorizedReceiver: String? = null
)

@Serializable
data class OrderStatusEventDto(
    val status: String,
    val at: String
)

@Serializable
data class OrderStatusLineDto(
    val productId: ScalarString,
    val internalSku: String,
    val name: String,
    val qty: ScalarString,
    val unitPriceUsd: ScalarString,
    val unitPriceVes: ScalarString = "0.00",
    val subtotalUsd: ScalarString,
    val subtotalVes: ScalarString = "0.00",
    val taxPct: ScalarString = "0",
    val taxAmountUsd: ScalarString = "0.00",
    val taxAmountVes: ScalarString = "0.00"
)

@Serializable
data class OrderStatusPaymentDto(
    val publicId: String,
    val status: String,
    val amountOriginal: ScalarString,
    val amountUsdEquivalent: ScalarString = "0.00",
    val paymentDate: String,
    val referenceNumber: String? = null,
    val rejectionReason: String? = null
)

@Serializable
data class OrderStatusViewDto(
    val publicId: String,
    val orderNumber: String,
    val status: String,
    val paymentStatus: String = "NONE",
    val deliveryType: String = "PICKUP",
    val deliveryAddress: String? = null,
    val authorizedReceiver: String? = null,
    val exchangeRateVes: ScalarString = "0",
    val taxTotalUsd: ScalarString = "0.00",
    val taxTotalVes: ScalarString = "0.00",
    val totalUsd: ScalarString,
    val totalVes: ScalarString = "0.00",
    val balanceDueUsd: ScalarString = "0.00",
    val isCreditSale: Boolean = false,
    val dueDate: String? = null,
    val receivedAt: String,
    val sentAt: String? = null,
    val deliveredAt: String? = null,
    val cancelledAt: String? = null,
    val cancelReason: String? = null,
    val timeline: List<OrderStatusEventDto> = emptyList(),
    val lines: List<OrderStatusLineDto> = emptyList(),
    val payments: List<OrderStatusPaymentDto> = emptyList()
)

@Serializable
data class MyOrdersData(val myOrders: List<OrderStatusViewDto> = emptyList())

@Serializable
data class MyOrderData(val myOrder: OrderStatusViewDto)

@Serializable
data class CancelMyOrderData(val cancelMyOrder: OrderStatusViewDto)

@Serializable
data class ReceiptProductRefDto(
    val name: String = "",
    val oemCode: String = ""
)

@Serializable
data class InvoiceLineDto(
    val publicId: String = "",
    val productId: ScalarString,
    val qty: ScalarString,
    val unitPriceUsd: ScalarString,
    val subtotalUsd: ScalarString,
    val taxAmountUsd: ScalarString = "0.00",
    val totalUsd: ScalarString,
    val product: ReceiptProductRefDto? = null
)

@Serializable
data class InvoiceDto(
    val publicId: String,
    val documentNumber: String,
    val type: String,
    val issueDate: String,
    val rate: ScalarString,
    val totalUsd: ScalarString,
    val totalVes: ScalarString,
    val invoiceLines: List<InvoiceLineDto> = emptyList()
)

@Serializable
data class MyReceiptData(val myReceipt: InvoiceDto)

@Serializable
data class PurchasedProductDto(
    val productId: ScalarString,
    val internalSku: String,
    val name: String,
    val timesPurchased: Int,
    val totalQty: ScalarString,
    val lastQty: ScalarString,
    val lastPurchasedAt: String
)

@Serializable
data class MyPurchaseHistoryData(val myPurchaseHistory: List<PurchasedProductDto> = emptyList())

@Serializable
data class DraftLineDto(
    val productId: ScalarString,
    val internalSku: String,
    val name: String,
    val qty: ScalarString,
    val inStock: Boolean,
    val unitPriceUsd: ScalarString,
    val unitPriceVes: ScalarString,
    val subtotalUsd: ScalarString,
    val subtotalVes: ScalarString,
    val taxPct: ScalarString = "0",
    val taxAmountUsd: ScalarString = "0.00",
    val taxAmountVes: ScalarString = "0.00"
)

@Serializable
data class DraftRateDto(
    val value: ScalarString,
    val effectiveDate: String,
    val registeredAt: String
)

@Serializable
data class OrderDraftDto(
    val lines: List<DraftLineDto> = emptyList(),
    val omittedProductIds: List<ScalarString> = emptyList(),
    val subtotalUsd: ScalarString,
    val taxTotalUsd: ScalarString = "0.00",
    val taxTotalVes: ScalarString = "0.00",
    val totalUsd: ScalarString,
    val totalVes: ScalarString,
    val rate: DraftRateDto
)

@Serializable
data class OrderDraftData(val orderDraft: OrderDraftDto)

@Serializable
data class PlacedOrderSaleDto(
    val publicId: String,
    val orderNumber: String,
    val deliveryType: String = "PICKUP",
    val exchangeRateVes: ScalarString = "0",
    val subtotalUsd: ScalarString = "0.00",
    val taxTotalUsd: ScalarString = "0.00",
    val taxTotalVes: ScalarString = "0.00",
    val totalUsd: ScalarString,
    val totalVes: ScalarString = "0.00"
)

@Serializable
data class PlaceOrderData(val placeOrder: PlacedOrderSaleDto)

private fun parseDeliveryMode(raw: String?): DeliveryMode = when (raw?.trim()?.uppercase()) {
    "DELIVERY" -> DeliveryMode.DISPATCH
    else -> DeliveryMode.STORE_PICKUP
}

/** Traduce `OrderStatusView` del backend al modelo de dominio. */
fun OrderStatusViewDto.toCustomerOrder(): CustomerOrder = CustomerOrder(
    publicId = publicId,
    orderNumber = orderNumber,
    status = CustomerOrderStatus.fromBackend(status),
    paymentStatus = CustomerOrderPaymentStatus.fromBackend(paymentStatus),
    deliveryType = parseDeliveryMode(deliveryType),
    deliveryAddress = deliveryAddress,
    authorizedReceiver = authorizedReceiver,
    exchangeRateVes = exchangeRateVes,
    taxTotalUsd = taxTotalUsd,
    taxTotalVes = taxTotalVes,
    totalUsd = totalUsd,
    totalVes = totalVes,
    balanceDueUsd = balanceDueUsd,
    isCreditSale = isCreditSale,
    dueDate = dueDate,
    receivedAt = receivedAt,
    sentAt = sentAt,
    deliveredAt = deliveredAt,
    cancelledAt = cancelledAt,
    cancelReason = cancelReason,
    timeline = timeline.map { event ->
        CustomerOrderTimelineEvent(
            status = CustomerOrderStatus.fromBackend(event.status),
            at = event.at
        )
    },
    lines = lines.map { line ->
        CustomerOrderLine(
            productId = line.productId,
            internalSku = line.internalSku,
            name = line.name,
            qty = line.qty,
            unitPriceUsd = line.unitPriceUsd,
            unitPriceVes = line.unitPriceVes,
            subtotalUsd = line.subtotalUsd,
            subtotalVes = line.subtotalVes,
            taxPct = line.taxPct,
            taxAmountUsd = line.taxAmountUsd,
            taxAmountVes = line.taxAmountVes
        )
    },
    payments = payments.map { payment ->
        CustomerOrderPayment(
            publicId = payment.publicId,
            status = CustomerOrderPaymentStatus.fromBackend(payment.status),
            amountOriginal = payment.amountOriginal,
            amountUsdEquivalent = payment.amountUsdEquivalent,
            paymentDate = payment.paymentDate,
            referenceNumber = payment.referenceNumber,
            rejectionReason = payment.rejectionReason
        )
    }
)

/** Traduce `Invoice` de `myReceipt` al modelo de dominio. */
fun InvoiceDto.toCustomerReceipt(): CustomerReceipt = CustomerReceipt(
    publicId = publicId,
    documentNumber = documentNumber,
    type = type,
    issueDate = issueDate,
    exchangeRateVes = rate,
    totalUsd = totalUsd,
    totalVes = totalVes,
    lines = invoiceLines.map { line ->
        CustomerReceiptLine(
            publicId = line.publicId,
            productId = line.productId,
            productName = line.product?.name.orEmpty(),
            oemCode = line.product?.oemCode.orEmpty(),
            qty = line.qty,
            unitPriceUsd = line.unitPriceUsd,
            subtotalUsd = line.subtotalUsd,
            taxAmountUsd = line.taxAmountUsd,
            totalUsd = line.totalUsd
        )
    }
)

/** Traduce `PurchasedProduct` de `myPurchaseHistory` al modelo de dominio. */
fun PurchasedProductDto.toPurchaseHistoryItem(): PurchaseHistoryItem = PurchaseHistoryItem(
    productId = productId,
    internalSku = internalSku,
    name = name,
    timesPurchased = timesPurchased,
    totalQty = totalQty,
    lastQty = lastQty,
    lastPurchasedAt = lastPurchasedAt
)

/** Traduce `OrderDraft` del backend al modelo de dominio. */
fun OrderDraftDto.toOrderDraft(): OrderDraft = OrderDraft(
    lines = lines.map { line ->
        OrderDraftLine(
            productId = line.productId,
            internalSku = line.internalSku,
            name = line.name,
            qty = line.qty,
            inStock = line.inStock,
            unitPriceUsd = line.unitPriceUsd,
            unitPriceVes = line.unitPriceVes,
            subtotalUsd = line.subtotalUsd,
            subtotalVes = line.subtotalVes,
            taxPct = line.taxPct,
            taxAmountUsd = line.taxAmountUsd,
            taxAmountVes = line.taxAmountVes
        )
    },
    omittedProductIds = omittedProductIds,
    subtotalUsd = subtotalUsd,
    taxTotalUsd = taxTotalUsd,
    taxTotalVes = taxTotalVes,
    totalUsd = totalUsd,
    totalVes = totalVes,
    rate = OrderDraftRate(
        value = rate.value,
        effectiveDate = rate.effectiveDate,
        registeredAt = rate.registeredAt
    )
)

/** Traduce `Sale` de `placeOrder` al resumen de pedido confirmado. */
fun PlacedOrderSaleDto.toPlacedOrderSummary(): PlacedOrderSummary = PlacedOrderSummary(
    publicId = publicId,
    orderNumber = orderNumber,
    deliveryType = parseDeliveryMode(deliveryType),
    exchangeRateVes = exchangeRateVes,
    subtotalUsd = subtotalUsd,
    taxTotalUsd = taxTotalUsd,
    taxTotalVes = taxTotalVes,
    totalUsd = totalUsd,
    totalVes = totalVes
)
