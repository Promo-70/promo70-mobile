package com.example.promo70.model

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.Serializable

/**
 * Estado operativo de un pedido en línea del cliente (`GC-08` / `GC-09`).
 */
@Serializable
enum class CustomerOrderStatus(val displayLabel: String) {
    RECEIVED("Recibido"),
    SENT("Enviado"),
    DELIVERED("Entregado"),
    CANCELLED("Cancelado");

    companion object {
        fun fromBackend(raw: String?): CustomerOrderStatus = when (raw?.trim()?.uppercase()) {
            "RECEIVED" -> RECEIVED
            "SENT" -> SENT
            "DELIVERED" -> DELIVERED
            "CANCELLED" -> CANCELLED
            else -> RECEIVED
        }
    }
}

/**
 * Estado agregado de los pagos reportados para un pedido (`GC-08`).
 */
@Serializable
enum class CustomerOrderPaymentStatus(val displayLabel: String) {
    NONE("Sin pagos reportados"),
    REPORTED("Pago en verificación"),
    VERIFIED("Pago verificado"),
    REJECTED("Pago rechazado");

    companion object {
        fun fromBackend(raw: String?): CustomerOrderPaymentStatus = when (raw?.trim()?.uppercase()) {
            "REPORTED" -> REPORTED
            "VERIFIED" -> VERIFIED
            "REJECTED" -> REJECTED
            else -> NONE
        }
    }
}

/** Evento cronológico en la línea de tiempo de un pedido (`GC-08`). */
@Serializable
data class CustomerOrderTimelineEvent(
    val status: CustomerOrderStatus,
    val at: String
)

/**
 * Línea de detalle de un pedido confirmado del cliente con precios e impuestos congelados.
 * Nunca incluye costos internos ni ubicaciones de almacén (RN-19 / RN-24).
 */
@Serializable
data class CustomerOrderLine(
    val productId: String,
    val internalSku: String,
    val name: String,
    val qty: String,
    val unitPriceUsd: String,
    val unitPriceVes: String,
    val subtotalUsd: String,
    val subtotalVes: String,
    val taxPct: String = "0",
    val taxAmountUsd: String = "0.00",
    val taxAmountVes: String = "0.00"
) {
    /** Indica si la línea tiene impuesto mayor a cero. */
    val hasTax: Boolean
        get() = (taxPct.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
}

/** Pago reportado sobre un pedido del cliente (`GC-08`). */
@Serializable
data class CustomerOrderPayment(
    val publicId: String,
    val status: CustomerOrderPaymentStatus,
    val amountOriginal: String,
    val amountUsdEquivalent: String,
    val paymentDate: String,
    val referenceNumber: String? = null,
    val rejectionReason: String? = null
)

/**
 * Vista de pedido del cliente proveniente del backend (`myOrders` / `myOrder`, `GC-08` / `GC-09`).
 */
@Serializable
data class CustomerOrder(
    val publicId: String,
    val orderNumber: String,
    val status: CustomerOrderStatus,
    val paymentStatus: CustomerOrderPaymentStatus,
    val deliveryType: DeliveryMode,
    val deliveryAddress: String? = null,
    val authorizedReceiver: String? = null,
    val exchangeRateVes: String,
    val taxTotalUsd: String = "0.00",
    val taxTotalVes: String = "0.00",
    val totalUsd: String,
    val totalVes: String,
    val balanceDueUsd: String = "0.00",
    val isCreditSale: Boolean = false,
    val dueDate: String? = null,
    val receivedAt: String,
    val sentAt: String? = null,
    val deliveredAt: String? = null,
    val cancelledAt: String? = null,
    val cancelReason: String? = null,
    val timeline: List<CustomerOrderTimelineEvent> = emptyList(),
    val lines: List<CustomerOrderLine> = emptyList(),
    val payments: List<CustomerOrderPayment> = emptyList()
) {
    /** Indica si el pedido incluye impuestos sumados sobre el subtotal (PR #29). */
    val hasTax: Boolean
        get() = (taxTotalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO

    /** Subtotal calculado en USD (`totalUsd - taxTotalUsd`) usando aritmética decimal exacta. */
    val subtotalUsd: String
        get() {
            val total = totalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val tax = taxTotalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO
            return total.subtract(tax).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString()
        }

    /** Subtotal calculado en VES (`totalVes - taxTotalVes`) usando aritmética decimal exacta. */
    val subtotalVes: String
        get() {
            val total = totalVes.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val tax = taxTotalVes.toBigDecimalOrNull() ?: BigDecimal.ZERO
            return total.subtract(tax).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString()
        }

    /** Indica si el cliente aún puede cancelar el pedido desde la app (`GC-09`). */
    val canCustomerCancel: Boolean
        get() = status == CustomerOrderStatus.RECEIVED &&
            paymentStatus != CustomerOrderPaymentStatus.VERIFIED

    /** Indica si el pedido tiene saldo pendiente mayor a cero. */
    val hasPendingBalance: Boolean
        get() = (balanceDueUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
}

/** Copia local en caché de los pedidos del cliente con fecha de última actualización (RN-17). */
@Serializable
data class CustomerOrdersSnapshot(
    val orders: List<CustomerOrder>,
    val updatedAtEpochMillis: Long,
    val fromCache: Boolean
)

/** Línea del comprobante interno FC del pedido (`myReceipt`, `AF-06`). */
@Serializable
data class CustomerReceiptLine(
    val publicId: String,
    val productId: String,
    val productName: String = "",
    val oemCode: String = "",
    val qty: String,
    val unitPriceUsd: String,
    val subtotalUsd: String,
    val taxAmountUsd: String,
    val totalUsd: String
)

/** Comprobante informativo FC de una venta del cliente (`myReceipt`, `AF-06`). */
@Serializable
data class CustomerReceipt(
    val publicId: String,
    val documentNumber: String,
    val type: String,
    val issueDate: String,
    val exchangeRateVes: String,
    val totalUsd: String,
    val totalVes: String,
    val lines: List<CustomerReceiptLine>
) {
    /** Suma exacta del subtotal en USD de las líneas del comprobante. */
    val subtotalUsd: String
        get() {
            if (lines.isEmpty()) return totalUsd
            return lines.fold(BigDecimal.ZERO) { acc, line ->
                acc.add(line.subtotalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO)
            }.setScale(2, RoundingMode.HALF_UP).toPlainString()
        }

    /** Suma exacta de los impuestos en USD de las líneas del comprobante. */
    val taxTotalUsd: String
        get() = lines.fold(BigDecimal.ZERO) { acc, line ->
            acc.add(line.taxAmountUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO)
        }.setScale(2, RoundingMode.HALF_UP).toPlainString()

    /** Indica si el comprobante incluye impuestos mayores a cero. */
    val hasTax: Boolean
        get() = (taxTotalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
}

/**
 * Producto comprado previamente por el cliente para recompra rápida (`myPurchaseHistory`, `GC-06`).
 */
@Serializable
data class PurchaseHistoryItem(
    val productId: String,
    val internalSku: String,
    val name: String,
    val timesPurchased: Int,
    val totalQty: String,
    val lastQty: String,
    val lastPurchasedAt: String
)

/** Copia local en caché del historial de recompra del cliente (RN-17). */
@Serializable
data class PurchaseHistorySnapshot(
    val items: List<PurchaseHistoryItem>,
    val updatedAtEpochMillis: Long,
    val fromCache: Boolean
)

/**
 * Línea de borrador de pedido valorizada a precios e impuestos vigentes (`orderDraft`, `GC-06`).
 * Nunca expone cantidades exactas de inventario al cliente (RN-19 / RN-24).
 */
@Serializable
data class OrderDraftLine(
    val productId: String,
    val internalSku: String,
    val name: String,
    val qty: String,
    val inStock: Boolean,
    val unitPriceUsd: String,
    val unitPriceVes: String,
    val subtotalUsd: String,
    val subtotalVes: String,
    val taxPct: String = "0",
    val taxAmountUsd: String = "0.00",
    val taxAmountVes: String = "0.00"
) {
    val hasTax: Boolean
        get() = (taxPct.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
}

/** Tasa oficial BCV utilizada por el servidor para valorizar el borrador (`orderDraft`). */
@Serializable
data class OrderDraftRate(
    val value: String,
    val effectiveDate: String,
    val registeredAt: String
)

/** Resumen valorizado antes de confirmar un pedido en línea (`orderDraft`, `GC-06`). */
@Serializable
data class OrderDraft(
    val lines: List<OrderDraftLine>,
    val omittedProductIds: List<String>,
    val subtotalUsd: String,
    val taxTotalUsd: String = "0.00",
    val taxTotalVes: String = "0.00",
    val totalUsd: String,
    val totalVes: String,
    val rate: OrderDraftRate
) {
    val hasTax: Boolean
        get() = (taxTotalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO

    /** Subtotal calculado en VES (`totalVes - taxTotalVes`) usando aritmética decimal exacta. */
    val subtotalVes: String
        get() {
            val total = totalVes.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val tax = taxTotalVes.toBigDecimalOrNull() ?: BigDecimal.ZERO
            return total.subtract(tax).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString()
        }

    val allInStock: Boolean
        get() = lines.isNotEmpty() && lines.all { it.inStock }
}

/** Resultado breve devuelto por `placeOrder` al confirmar un pedido en línea (`GC-05`). */
@Serializable
data class PlacedOrderSummary(
    val publicId: String,
    val orderNumber: String,
    val deliveryType: DeliveryMode,
    val exchangeRateVes: String,
    val subtotalUsd: String,
    val taxTotalUsd: String,
    val taxTotalVes: String,
    val totalUsd: String,
    val totalVes: String
)
