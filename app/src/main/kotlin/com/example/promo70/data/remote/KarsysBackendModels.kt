package com.example.promo70.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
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
// Auth & User / Partner
// =========================================================================

@Serializable
data class AuthUserDto(
    val id: String,
    val username: String,
    val email: String,
    val fullName: String,
    val emailVerified: Boolean = false,
    val roles: List<String> = emptyList()
)

@Serializable
data class AuthPayloadDto(
    val accessToken: String,
    val expiresIn: Int,
    val user: AuthUserDto
)

@Serializable
data class LoginMutationData(val login: AuthPayloadDto)

@Serializable
data class RegisterMutationData(val register: AuthPayloadDto)

@Serializable
data class MeQueryData(val me: AuthUserDto)

@Serializable
data class PartnerDto(
    val id: ScalarString,
    val publicId: String,
    val name: String,
    val taxId: String,
    val customerCategory: String? = null,
    val email: String? = null,
    val phone: String? = null
)

@Serializable
data class UserRecordDto(
    val id: ScalarString,
    val publicId: String,
    val username: String,
    val email: String,
    val fullName: String,
    val partnerId: ScalarString? = null,
    val partner: PartnerDto? = null
)

@Serializable
data class UsersQueryData(val users: List<UserRecordDto> = emptyList())

@Serializable
data class PartnersQueryData(val partners: List<PartnerDto> = emptyList())

@Serializable
data class CreatePartnerData(val createPartner: PartnerDto)

@Serializable
data class UpdateUserData(val updateUser: UserRecordDto)

// =========================================================================
// Currency & Rate
// =========================================================================

@Serializable
data class CurrencyDto(
    val id: ScalarString,
    val code: String,
    val isBase: Boolean = false,
    val symbol: String = "$"
)

@Serializable
data class CurrencyCodeRefDto(
    val code: String
)

@Serializable
data class RateDto(
    val id: ScalarString,
    val rateValue: ScalarString,
    val effectiveDate: String,
    val fromCurrencyId: ScalarString,
    val toCurrencyId: ScalarString,
    val fromCurrency: CurrencyCodeRefDto? = null,
    val toCurrency: CurrencyCodeRefDto? = null
)

@Serializable
data class RatesAndCurrenciesData(
    val currencies: List<CurrencyDto> = emptyList(),
    val rates: List<RateDto> = emptyList()
)

data class BcvRateContext(
    val rateId: String,
    val rateValue: String,
    val usdCurrencyId: String,
    val vesCurrencyId: String,
    val effectiveDate: String
)

// =========================================================================
// Vehicles & ClientCars
// =========================================================================

@Serializable
data class VehicleOptionDto(
    val id: ScalarString,
    val name: String
)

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
data class CarModelSummaryDto(
    val id: ScalarString,
    val name: String,
    val carBrandId: ScalarString? = null,
    val carBrand: CarBrandRefDto? = null
)

@Serializable
data class VehicleCatalogQueryData(
    val carBrands: List<VehicleOptionDto> = emptyList(),
    val carModels: List<CarModelSummaryDto> = emptyList(),
    val vehicleBrands: List<VehicleOptionDto> = emptyList(),
    val cars: List<CarDto> = emptyList()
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

@Serializable
data class PublicCategoryDto(
    val name: String,
    val slug: String
)

@Serializable
data class PublicPriceDto(
    val quoteRequired: Boolean = false,
    val rateDate: String? = null,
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
    // VariantRequired fields
    val kind: String? = null,
    val field: String? = null,
    val variable: String? = null,
    val options: List<VariantOptionDto> = emptyList(),
    // ProductSearchResult fields
    val total: Int = 0,
    val emptyMessage: SearchMessageDto? = null,
    val items: List<PublicProductDto> = emptyList()
)

@Serializable
data class SearchByVehicleData(val searchByVehicle: VehicleSearchUnionDto)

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

// =========================================================================
// Sales & SaleLines
// =========================================================================

@Serializable
data class SaleProductRefDto(
    val id: ScalarString,
    val publicId: String,
    val name: String,
    val oemCode: String
)

@Serializable
data class SaleLineDto(
    val id: ScalarString,
    val publicId: String,
    val productId: ScalarString,
    val qty: ScalarString,
    val unitPriceUsd: ScalarString,
    val unitPriceVes: ScalarString,
    val subtotalUsd: ScalarString,
    val subtotalVes: ScalarString,
    val product: SaleProductRefDto? = null
)

@Serializable
data class SaleDto(
    val id: ScalarString,
    val publicId: String,
    val orderNumber: String,
    val customerId: ScalarString,
    val channel: String,
    val status: String,
    val fulfillmentStatus: String = "RECEIVED",
    val deliveryType: String = "PICKUP",
    val deliveryAddress: String? = null,
    val exchangeRateVes: ScalarString,
    val subtotalUsd: ScalarString,
    val totalUsd: ScalarString,
    val totalVes: ScalarString,
    val cancelReason: String? = null,
    val createdAt: String,
    val confirmedAt: String? = null,
    val saleLines: List<SaleLineDto> = emptyList()
)

@Serializable
data class SalesQueryData(val sales: List<SaleDto> = emptyList())

@Serializable
data class CreateSaleData(val createSale: SaleDto)

@Serializable
data class CreateSaleLineData(val createSaleLine: SaleLineDto)

@Serializable
data class UpdateSaleData(val updateSale: SaleDto)

data class RemoteSessionBundle(
    val accessToken: String,
    val expiresInSeconds: Int,
    val userPublicId: String,
    val userNumericId: String,
    val username: String,
    val email: String,
    val fullName: String,
    val partnerId: String?,
    val taxId: String?,
    val customerCategory: String?
)
