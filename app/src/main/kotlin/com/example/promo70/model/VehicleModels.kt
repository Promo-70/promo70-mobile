package com.example.promo70.model

import kotlinx.serialization.Serializable

/**
 * Variante vehicular concreta (`Car` del backend) asociada a un modelo y rango de años.
 */
@Serializable
data class VehicleCarVariant(
    val carId: String,
    val label: String,
    val yearFrom: Int,
    val yearTo: Int,
    val engineCode: String = "",
    val displacementL: String = "",
    val transmission: String = "",
    val versionTrim: String = ""
)

/**
 * Especificación técnica de un modelo vehicular del catálogo maestro, incluyendo su
 * variable técnica determinante cuando aplica (RN-01).
 */
@Serializable
data class VehicleModelSpec(
    val brand: String,
    val model: String,
    val years: List<Int>,
    val variantName: String?,
    val variants: List<String>,
    val brandId: String? = null,
    val modelId: String? = null,
    val carVariants: List<VehicleCarVariant> = emptyList()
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
    val plate: String = "",
    val carId: String? = null,
    val backendId: String? = null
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
    val plate: String = "",
    val brandId: String? = null,
    val modelId: String? = null,
    val carId: String? = null,
    val categoryId: String? = null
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
