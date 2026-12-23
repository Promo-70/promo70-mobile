package com.example.promo70.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive

/**
 * Serializer tolerante para escalares `BigInt` / `Decimal` que el servidor puede emitir
 * como texto (`"42"`, `"8.50"`) o número JSON sin comillas.
 */
object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }

    override fun deserialize(decoder: Decoder): String {
        return if (decoder is JsonDecoder) {
            decoder.decodeJsonElement().jsonPrimitive.content
        } else {
            decoder.decodeString()
        }
    }
}

typealias ScalarString = @Serializable(with = FlexibleStringSerializer::class) String

// =========================================================================
// Vehicles & ClientCars
// =========================================================================

@Serializable
data class EngineDto(
    val id: ScalarString,
    val code: String,
    val displacementL: ScalarString
)

@Serializable
data class CarBrandRefDto(
    val id: ScalarString,
    val name: String
)

@Serializable
data class CarModelRefDto(
    val id: ScalarString,
    val name: String,
    val carBrand: CarBrandRefDto
)

@Serializable
data class CarDto(
    val id: ScalarString,
    val carModelId: ScalarString,
    val yearFrom: Int,
    val yearTo: Int? = null,
    val transmission: String? = null,
    val versionTrim: String? = null,
    val engine: EngineDto,
    val carModel: CarModelRefDto
)

@Serializable
data class ClientCarDto(
    val id: ScalarString,
    val publicId: String,
    val partnerId: ScalarString,
    val carId: ScalarString,
    val alias: String? = null,
    val licensePlate: String? = null,
    val isActive: Boolean = true,
    val car: CarDto
)

@Serializable
data class ClientCarsQueryData(val clientCars: List<ClientCarDto> = emptyList())

@Serializable
data class CreateClientCarData(val createClientCar: ClientCarDto)

@Serializable
data class UpdateClientCarData(val updateClientCar: ClientCarDto)

// =========================================================================
// Catalog & Public Stock Search (SE-01)
// =========================================================================

@Serializable
data class ProductCategoryDto(
    val id: ScalarString,
    val name: String,
    val slug: String,
    val sortOrder: Int = 0,
    val parentId: ScalarString? = null,
    val determinantVariableName: String? = null
)

@Serializable
data class ProductCategoriesQueryData(
    val productCategories: List<ProductCategoryDto> = emptyList()
)

@Serializable
data class TechnicalSourceRefDto(
    val title: String,
    val version: String
)

@Serializable
data class ProductAlternateCodeDto(
    val alternateCode: String,
    val brandReference: String? = null,
    val technicalSource: TechnicalSourceRefDto? = null
)

@Serializable
data class ProductManufacturerDto(
    val id: ScalarString? = null,
    val name: String = ""
)

@Serializable
data class EquivalentProductRefDto(
    val id: ScalarString? = null,
    val oemCode: String,
    val manufacturer: ProductManufacturerDto? = null,
    val name: String
)

@Serializable
data class ProductEquivalenceDto(
    val equivalentProduct: EquivalentProductRefDto,
    val technicalSource: TechnicalSourceRefDto? = null
)

@Serializable
data class ProductCompatibilityDto(
    val determinantVariableValue: String? = null,
    val car: CarDto? = null,
    val engine: EngineDto? = null,
    val technicalSource: TechnicalSourceRefDto? = null
)

@Serializable
data class ProductDto(
    val id: ScalarString,
    val publicId: String,
    val oemCode: String,
    val internalSku: String,
    val name: String,
    val manufacturer: ProductManufacturerDto? = null,
    val description: String? = null,
    val fitmentType: String,
    val priceUsd: ScalarString,
    val qtyAvailable: ScalarString = "0",
    val qtyReserved: ScalarString = "0",
    val technicalSpecs: JsonElement? = null,
    val imageUrl: String? = null,
    val category: ProductCategoryDto,
    val productAlternateCodes: List<ProductAlternateCodeDto> = emptyList(),
    val productEquivalencesAsProduct: List<ProductEquivalenceDto> = emptyList(),
    val productCompatibilities: List<ProductCompatibilityDto> = emptyList()
)

@Serializable
data class ProductsQueryData(val products: List<ProductDto> = emptyList())
