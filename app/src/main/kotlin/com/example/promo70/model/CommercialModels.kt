package com.example.promo70.model

import kotlinx.serialization.Serializable

/**
 * Tipo de perfil comercial del cliente en Karsys.
 */
@Serializable
enum class AccountType(val displayName: String) {
    PARTICULAR("Particular"),
    WORKSHOP("Taller")
}

/**
 * Perfil autenticado del cliente externo.
 */
@Serializable
data class CustomerProfile(
    val publicId: String,
    val name: String,
    val accountType: AccountType,
    val documentId: String,
    val email: String,
    val demoKey: String? = null,
    val partnerId: String? = null,
    val userNumericId: String? = null,
    val username: String? = null,
    val contactEmail: String = "",
    val phone: String = "",
    val address: String = ""
)

/**
 * Línea de producto agregada al carrito de compras.
 */
@Serializable
data class CartItem(
    val partId: String,
    val name: String,
    val oemCode: String,
    val compatibilityLabel: String,
    val variantLabel: String = "",
    val unitPriceUsd: String,
    val quantity: Int,
    val productBackendId: String? = null
)

/**
 * Modalidad de entrega seleccionada al confirmar un pedido.
 */
@Serializable
enum class DeliveryMode(val displayName: String) {
    STORE_PICKUP("Retiro en tienda"),
    DISPATCH("Despacho")
}

/**
 * Estado operativo y de sincronización de un pedido móvil (RN-17, RNF-04).
 */
@Serializable
enum class OrderSyncStatus(val displayLabel: String) {
    PENDING_OFFLINE("Pendiente · se enviará cuando los pedidos en línea estén disponibles"),
    RESERVED("Unidades reservadas"),
    PENDING_CONFLICT("En revisión por cambio"),
    CANCELLED("Cancelado")
}

/**
 * Pedido de cliente con identificador público `UUIDv7` (`Idempotency-Key`, RNF-01)
 * y tasa BCV congelada al momento de la operación (RN-05).
 */
@Serializable
data class SalesOrder(
    val sequenceNumber: Int,
    val publicId: String,
    val label: String,
    val createdAtLabel: String,
    val vehicleReference: String,
    val deliveryMode: DeliveryMode,
    val itemsSummary: String,
    val totalUsd: String,
    val rateSnapshot: String,
    val status: OrderSyncStatus,
    val conflictCode: String = "",
    val conflictReason: String = "",
    val cancelReason: String = "",
    val backendId: String? = null,
    val orderNumber: String = "",
    val deliveryAddress: String = "",
    val totalVes: String = "",
    val lines: List<CartItem> = emptyList()
)

/**
 * Registro histórico de compra previa para recompra rápida en un toque.
 */
@Serializable
data class RepeatPurchaseRecord(
    val id: String,
    val dateLabel: String,
    val vehicleLabel: String,
    val items: List<CartItem>
)
