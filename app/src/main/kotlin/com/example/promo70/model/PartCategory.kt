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
    SUSPENSION("Suspensión"),
    TRANSMISSION("Transmisión"),
    LUBRICANTS("Lubricantes"),
    ELECTRICAL("Eléctrico"),
    UNIVERSAL("Universales");

    companion object {
        fun fromSlugOrName(slug: String?, name: String?): PartCategory {
            val normalizedSlug = slug.orEmpty().trim().lowercase()
            val normalizedName = name.orEmpty().trim().lowercase()
            return when {
                normalizedSlug.contains("filtro") || normalizedName.contains("filtro") -> FILTERS
                normalizedSlug.startsWith("frenos") || normalizedName.contains("freno") -> BRAKES
                normalizedSlug.startsWith("suspension") || normalizedName.contains("suspensi") || normalizedName.contains("amortiguador") -> SUSPENSION
                normalizedSlug.startsWith("lubricantes") || normalizedName.contains("lubricante") || normalizedName.contains("aceite de motor") -> LUBRICANTS
                normalizedSlug.startsWith("electrico") ||
                    normalizedSlug.contains("iluminaci") ||
                    normalizedName.contains("eléctric") ||
                    normalizedName.contains("iluminaci") ||
                    normalizedName.contains("bombillo") -> ELECTRICAL
                normalizedSlug.startsWith("transmision") || normalizedName.contains("transmisi") -> TRANSMISSION
                normalizedSlug.startsWith("motor") || normalizedName.contains("motor") || normalizedName.contains("buj") -> ENGINE
                normalizedSlug.contains("universal") || normalizedName.contains("universal") -> UNIVERSAL
                else -> ENGINE
            }
        }
    }
}
