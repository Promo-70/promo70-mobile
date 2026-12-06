package com.example.promo70.model

import kotlinx.serialization.Serializable

/**
 * Especificación técnica de un modelo vehicular del catálogo maestro, incluyendo su
 * variable técnica determinante cuando aplica (RN-01).
 */
data class VehicleModelSpec(
    val brand: String,
    val model: String,
    val years: List<Int>,
    val variantName: String?,
    val variants: List<String>
)

/**
 * Vehículo guardado por el cliente en su perfil ("Mis Vehículos").
 */
@Serializable
data class SavedVehicle(
    val publicId: String,
    val brand: String,
    val model: String,
    val year: Int,
    val variantName: String? = null,
    val variantValue: String = "",
    val alias: String = "",
    val plate: String = ""
)

/**
 * Origen del filtro vehicular activo en el catálogo.
 */
@Serializable
enum class VehicleFilterSource {
    SAVED,
    QUICK
}

/**
 * Filtro vehicular activo aplicado sobre la consulta de catálogo (con o sin sesión iniciada).
 */
@Serializable
data class ActiveVehicleFilter(
    val id: String? = null,
    val source: VehicleFilterSource,
    val brand: String,
    val model: String,
    val year: Int,
    val variantName: String? = null,
    val variantValue: String = "",
    val alias: String = "",
    val plate: String = ""
) {
    val displayTitle: String
        get() = "$brand $model $year"

    val fullReferenceLabel: String
        get() = buildString {
            append("$brand $model $year")
            if (variantValue.isNotBlank()) {
                append(" ($variantValue)")
            }
            if (alias.isNotBlank()) {
                append(" · $alias")
            }
        }
}
