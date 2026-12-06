package com.example.promo70.model

import kotlinx.serialization.Serializable

/**
 * Categorías oficiales de repuestos automotrices del catálogo de clientes Karsys.
 */
@Serializable
enum class PartCategory(val displayName: String) {
    ALL("Todos"),
    BRAKES("Frenos"),
    ENGINE("Motor"),
    FILTERS("Filtros"),
    TRANSMISSION("Transmisión"),
    UNIVERSAL("Universales")
}
