package com.example.promo70.data.remote.catalog

import com.example.promo70.data.remote.ScalarString
import com.example.promo70.data.remote.TechnicalSourceRefDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Tasa oficial vigente (`currentRate`). */
@Serializable
data class CurrentRateDto(
    val rateValue: ScalarString,
    val effectiveDate: String
)

@Serializable
data class CurrentRateData(val currentRate: CurrentRateDto? = null)

/**
 * Precio público de un repuesto (`productPrice` y `PublicProduct.price`).
 * Sin tasa, `ves`, `rateValue` y `rateDate` llegan nulos.
 */
@Serializable
data class ProductPriceDto(
    val usd: ScalarString? = null,
    val ves: ScalarString? = null,
    val rateValue: ScalarString? = null,
    val rateDate: String? = null,
    val quoteRequired: Boolean = false,
    val quoteMessage: String? = null
)

@Serializable
data class ProductPriceData(val productPrice: ProductPriceDto)

@Serializable
data class VehicleOptionDto(
    val id: ScalarString,
    val name: String
)

@Serializable
data class VehicleBrandsData(val vehicleBrands: List<VehicleOptionDto> = emptyList())

@Serializable
data class VehicleModelsData(val vehicleModels: List<VehicleOptionDto> = emptyList())

@Serializable
data class VehicleYearsData(val vehicleYears: List<Int> = emptyList())

/**
 * Categoría pública. En `PublicProduct.category` el esquema solo trae `name` y `slug`;
 * la query de listado pedida al backend agrega `id`, `parentId` y `determinantVariableName`.
 */
@Serializable
data class PublicCategoryDto(
    val id: ScalarString = "",
    val name: String,
    val slug: String,
    val parentId: ScalarString? = null,
    val determinantVariableName: String? = null
)

/** Precio anidado en `PublicProduct`; mismos campos que [ProductPriceDto]. */
@Serializable
data class PublicPriceDto(
    val quoteRequired: Boolean = false,
    val rateDate: String? = null,
    val rateValue: ScalarString? = null,
    val quoteMessage: String? = null,
    val usd: ScalarString? = null,
    val ves: ScalarString? = null
)

@Serializable
data class PublicCompatibilityDto(
    val level: String,
    val determinantValue: String? = null,
    val sources: List<TechnicalSourceRefDto> = emptyList()
)

@Serializable
data class PublicProductSummaryDto(
    val id: String,
    val oemCode: String,
    val name: String,
    val manufacturerBrand: String = "",
    val availability: String = "AVAILABLE",
    val price: PublicPriceDto = PublicPriceDto()
)

@Serializable
data class PublicProductDto(
    val id: String,
    val oemCode: String,
    val name: String,
    val manufacturerBrand: String = "",
    val description: String? = null,
    val availability: String = "AVAILABLE",
    val category: PublicCategoryDto,
    val alternateCodes: List<String> = emptyList(),
    val technicalSpecs: JsonElement? = null,
    val imageUrl: String? = null,
    val price: PublicPriceDto = PublicPriceDto(),
    val equivalents: List<PublicProductSummaryDto> = emptyList(),
    val compatibility: PublicCompatibilityDto? = null
)

@Serializable
data class SearchMessageDto(
    val code: String,
    val text: String
)

@Serializable
data class ProductSearchResultDto(
    val total: Int = 0,
    val emptyMessage: SearchMessageDto? = null,
    val items: List<PublicProductDto> = emptyList()
)

@Serializable
data class SearchByCodeData(val searchByCode: ProductSearchResultDto)

@Serializable
data class VariantOptionDto(
    val value: String,
    val label: String
)

@Serializable
data class VehicleSearchUnionDto(
    @SerialName("__typename") val typeName: String? = null,
    val kind: String? = null,
    val field: String? = null,
    val variable: String? = null,
    val options: List<VariantOptionDto> = emptyList(),
    val total: Int = 0,
    val emptyMessage: SearchMessageDto? = null,
    val items: List<PublicProductDto> = emptyList()
)

@Serializable
data class SearchByVehicleData(val searchByVehicle: VehicleSearchUnionDto)

/** Filtros de `searchByVehicle`. Los ids viajan como texto (`BigInt`). */
data class VehicleSearchRequest(
    val brandId: String,
    val modelId: String,
    val year: Int,
    val carId: String? = null,
    val categoryId: String? = null,
    val determinantValue: String? = null
)

sealed interface RemoteVehicleSearchOutcome {
    data class VariantSelectionRequired(
        val kind: String,
        val field: String,
        val variable: String,
        val options: List<VariantOptionDto>
    ) : RemoteVehicleSearchOutcome

    data class ProductsFound(
        val total: Int,
        val items: List<PublicProductDto>,
        val emptyMessage: String?
    ) : RemoteVehicleSearchOutcome
}
