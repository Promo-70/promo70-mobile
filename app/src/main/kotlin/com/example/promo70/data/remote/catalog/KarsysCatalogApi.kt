package com.example.promo70.data.remote.catalog

import com.example.promo70.data.remote.KarsysGraphQlClient
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Operaciones públicas de búsqueda, vehículos, tasa y precio.
 * Ninguna de estas consultas pide costo, cantidades ni ubicaciones (RN-19 / RN-24).
 */
class KarsysCatalogApi(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun vehicleBrands(baseUrl: String): List<VehicleOptionDto> {
        return client.execute(
            baseUrl = baseUrl,
            query = VEHICLE_BRANDS_QUERY,
            deserializer = VehicleBrandsData.serializer()
        ).vehicleBrands
    }

    suspend fun vehicleModels(baseUrl: String, brandId: String): List<VehicleOptionDto> {
        val vars = buildJsonObject { put("brandId", brandId) }
        return client.execute(
            baseUrl = baseUrl,
            query = VEHICLE_MODELS_QUERY,
            variables = vars,
            deserializer = VehicleModelsData.serializer()
        ).vehicleModels
    }

    suspend fun vehicleYears(baseUrl: String, modelId: String): List<Int> {
        val vars = buildJsonObject { put("modelId", modelId) }
        return client.execute(
            baseUrl = baseUrl,
            query = VEHICLE_YEARS_QUERY,
            variables = vars,
            deserializer = VehicleYearsData.serializer()
        ).vehicleYears
    }

    suspend fun currentRate(baseUrl: String): CurrentRateDto? {
        return client.execute(
            baseUrl = baseUrl,
            query = CURRENT_RATE_QUERY,
            deserializer = CurrentRateData.serializer()
        ).currentRate
    }

    suspend fun productPrice(
        baseUrl: String,
        productPublicId: String,
        quantity: Int,
        accessToken: String?
    ): ProductPriceDto {
        val vars = buildJsonObject {
            put("productId", productPublicId)
            put("quantity", quantity)
        }
        return client.execute(
            baseUrl = baseUrl,
            query = PRODUCT_PRICE_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = ProductPriceData.serializer()
        ).productPrice
    }

    suspend fun searchByCode(baseUrl: String, code: String): ProductSearchResultDto {
        val vars = buildJsonObject { put("code", code.trim()) }
        return client.execute(
            baseUrl = baseUrl,
            query = SEARCH_BY_CODE_QUERY,
            variables = vars,
            deserializer = SearchByCodeData.serializer()
        ).searchByCode
    }

    suspend fun searchByVehicle(
        baseUrl: String,
        input: VehicleSearchRequest
    ): RemoteVehicleSearchOutcome {
        val payload = buildJsonObject {
            put("brandId", input.brandId)
            put("modelId", input.modelId)
            put("year", input.year)
            if (!input.carId.isNullOrBlank()) put("carId", input.carId)
            if (!input.categoryId.isNullOrBlank()) put("categoryId", input.categoryId)
            if (!input.determinantValue.isNullOrBlank()) put("determinantValue", input.determinantValue)
        }
        val vars = buildJsonObject { put("input", payload) }
        val union = client.execute(
            baseUrl = baseUrl,
            query = SEARCH_BY_VEHICLE_QUERY,
            variables = vars,
            deserializer = SearchByVehicleData.serializer()
        ).searchByVehicle

        return if (union.typeName == "VariantRequired" || !union.kind.isNullOrBlank()) {
            RemoteVehicleSearchOutcome.VariantSelectionRequired(
                kind = union.kind ?: "TECHNICAL",
                field = union.field ?: "determinantValue",
                variable = union.variable ?: "Variante",
                options = union.options
            )
        } else {
            RemoteVehicleSearchOutcome.ProductsFound(
                total = union.total,
                items = union.items,
                emptyMessage = union.emptyMessage?.text
            )
        }
    }

    companion object {
        private const val PRICE_FIELDS = """
            quoteRequired
            rateDate
            rateValue
            quoteMessage
            usd
            ves
        """

        private const val PUBLIC_PRODUCT_FIELDS = """
            id
            oemCode
            name
            manufacturerBrand
            description
            availability
            category {
              name
              slug
            }
            alternateCodes
            technicalSpecs
            price {
              $PRICE_FIELDS
            }
            equivalents {
              id
              oemCode
              name
              manufacturerBrand
              availability
              price {
                $PRICE_FIELDS
              }
            }
        """

        private const val VEHICLE_BRANDS_QUERY = """
            query VehicleBrands {
              vehicleBrands { id name }
            }
        """

        private const val VEHICLE_MODELS_QUERY = """
            query VehicleModels(${"$"}brandId: BigInt) {
              vehicleModels(brandId: ${"$"}brandId) { id name }
            }
        """

        private const val VEHICLE_YEARS_QUERY = """
            query VehicleYears(${"$"}modelId: BigInt) {
              vehicleYears(modelId: ${"$"}modelId)
            }
        """

        private const val CURRENT_RATE_QUERY = """
            query CurrentRate {
              currentRate { rateValue effectiveDate }
            }
        """

        private const val PRODUCT_PRICE_QUERY = """
            query ProductPrice(${"$"}productId: ID!, ${"$"}quantity: Float) {
              productPrice(productId: ${"$"}productId, quantity: ${"$"}quantity) {
                $PRICE_FIELDS
              }
            }
        """

        private const val SEARCH_BY_CODE_QUERY = """
            query SearchByCode(${"$"}code: String) {
              searchByCode(code: ${"$"}code) {
                total
                emptyMessage {
                  code
                  text
                }
                items {
                  $PUBLIC_PRODUCT_FIELDS
                }
              }
            }
        """

        private const val SEARCH_BY_VEHICLE_QUERY = """
            query SearchByVehicle(${"$"}input: VehicleSearchInput!) {
              searchByVehicle(input: ${"$"}input) {
                __typename
                ... on VariantRequired {
                  kind
                  field
                  variable
                  options {
                    value
                    label
                  }
                }
                ... on ProductSearchResult {
                  total
                  emptyMessage {
                    code
                    text
                  }
                  items {
                    $PUBLIC_PRODUCT_FIELDS
                    compatibility {
                      level
                      determinantValue
                      sources {
                        title
                        version
                      }
                    }
                  }
                }
              }
            }
        """
    }
}
