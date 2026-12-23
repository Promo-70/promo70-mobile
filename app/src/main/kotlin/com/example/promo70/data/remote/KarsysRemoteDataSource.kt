package com.example.promo70.data.remote

import com.example.promo70.model.CartItem
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Fuente de datos remota GraphQL para el backend NestJS + Prisma de Karsys.
 *
 * Cumple RN-19 y RN-24: nunca solicita ni almacena `costUsd`, márgenes ni ubicaciones de almacén.
 */
class KarsysRemoteDataSource(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun checkReadiness(baseUrl: String): Boolean = client.checkReadiness(baseUrl)

    // =========================================================================
    // Categories & Catalog Products
    // =========================================================================

    suspend fun fetchProductCategories(
        baseUrl: String,
        accessToken: String? = null
    ): List<ProductCategoryDto> {
        return client.execute(
            baseUrl = baseUrl,
            query = PRODUCT_CATEGORIES_QUERY,
            accessToken = accessToken,
            deserializer = ProductCategoriesQueryData.serializer()
        ).productCategories
    }

    suspend fun fetchCatalogProducts(
        baseUrl: String,
        search: String? = null,
        take: Int = 150,
        accessToken: String? = null
    ): List<PartItem> {
        val vars = buildJsonObject {
            put("filter", buildJsonObject {
                put("isActive", true)
                if (!search.isNullOrBlank()) {
                    put("search", search.trim())
                }
            })
            put("take", take)
        }
        val products = client.execute(
            baseUrl = baseUrl,
            query = PRODUCTS_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = ProductsQueryData.serializer()
        ).products

        return products.map { dto -> mapProductDtoToPartItem(dto) }
    }

    // =========================================================================
    // ClientCars ("Mis Vehículos")
    // =========================================================================

    suspend fun fetchClientCars(
        baseUrl: String,
        partnerId: String,
        accessToken: String? = null
    ): List<SavedVehicle> {
        val vars = buildJsonObject { put("partnerId", partnerId) }
        val rows = client.execute(
            baseUrl = baseUrl,
            query = CLIENT_CARS_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = ClientCarsQueryData.serializer()
        ).clientCars
        return rows.map { dto ->
            val variantLabel = formatCarVariantLabel(dto.car)
            SavedVehicle(
                publicId = dto.publicId,
                brand = dto.car.carModel.carBrand.name,
                model = dto.car.carModel.name,
                year = dto.car.yearFrom,
                variantName = "Motorización",
                variantValue = variantLabel,
                alias = dto.alias.orEmpty(),
                plate = dto.licensePlate.orEmpty(),
                carId = dto.carId,
                backendId = dto.id
            )
        }
    }

    suspend fun createClientCar(
        baseUrl: String,
        partnerId: String,
        carId: String,
        publicId: String,
        alias: String,
        plate: String,
        accessToken: String? = null
    ): SavedVehicle {
        val vars = buildJsonObject {
            put("data", buildJsonObject {
                put("publicId", publicId)
                put("partnerId", partnerId)
                put("carId", carId)
                put("isActive", true)
                if (alias.isNotBlank()) put("alias", alias.trim())
                if (plate.isNotBlank()) put("licensePlate", plate.trim().uppercase())
            })
        }
        val dto = client.execute(
            baseUrl = baseUrl,
            query = CREATE_CLIENT_CAR_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = CreateClientCarData.serializer()
        ).createClientCar
        return SavedVehicle(
            publicId = dto.publicId,
            brand = dto.car.carModel.carBrand.name,
            model = dto.car.carModel.name,
            year = dto.car.yearFrom,
            variantName = "Motorización",
            variantValue = formatCarVariantLabel(dto.car),
            alias = dto.alias.orEmpty(),
            plate = dto.licensePlate.orEmpty(),
            carId = dto.carId,
            backendId = dto.id
        )
    }

    suspend fun deactivateClientCar(
        baseUrl: String,
        clientCarBackendId: String,
        accessToken: String? = null
    ) {
        val vars = buildJsonObject { put("id", clientCarBackendId) }
        client.execute(
            baseUrl = baseUrl,
            query = DEACTIVATE_CLIENT_CAR_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = UpdateClientCarData.serializer()
        )
    }

    // =========================================================================
    // Mappers (RN-19 / RN-24 safe)
    // =========================================================================

    fun mapProductDtoToPartItem(dto: ProductDto): PartItem {
        val isUniversal = dto.fitmentType.equals("UNIVERSAL", ignoreCase = true)
        val mappedCategory = PartCategory.fromSlugOrName(dto.category.slug, dto.category.name)

        val compatCars = dto.productCompatibilities.mapNotNull { it.car }
        val compatEngines = dto.productCompatibilities.mapNotNull { it.engine }

        val manufacturerName = dto.manufacturer?.name?.trim().orEmpty()

        val firstBrand = compatCars.firstOrNull()?.carModel?.carBrand?.name
            ?: manufacturerName
        val firstModel = compatCars.firstOrNull()?.carModel?.name
            ?: if (isUniversal) "Universal" else dto.category.name

        val yearsLabel = buildYearsLabel(compatCars, compatEngines, isUniversal, dto.technicalSpecs)

        val determinantVar = dto.category.determinantVariableName
        val determinantOpts = dto.productCompatibilities
            .mapNotNull { it.determinantVariableValue?.trim()?.takeIf { v -> v.isNotBlank() } }
            .distinct()

        val altCode = dto.productAlternateCodes.joinToString(" / ") { alt ->
            if (alt.brandReference.isNullOrBlank()) alt.alternateCode else "${alt.alternateCode} (${alt.brandReference})"
        }.ifBlank { dto.internalSku }

        val equiv = dto.productEquivalencesAsProduct.joinToString(", ") { eq ->
            "${eq.equivalentProduct.manufacturer?.name?.trim().orEmpty()} ${eq.equivalentProduct.oemCode}".trim()
        }.ifBlank {
            if (isUniversal) {
                formatTechnicalSpecsSummary(dto.technicalSpecs).ifBlank { "Aplicación universal" }
            } else if (manufacturerName.isNotBlank()) {
                "Repuesto $manufacturerName"
            } else {
                "Repuesto automotriz"
            }
        }

        val sources = buildList {
            dto.productCompatibilities.mapNotNull { it.technicalSource }.forEach { add("${it.title} v${it.version}") }
            dto.productAlternateCodes.mapNotNull { it.technicalSource }.forEach { add("${it.title} v${it.version}") }
            dto.productEquivalencesAsProduct.mapNotNull { it.technicalSource }.forEach { add("${it.title} v${it.version}") }
        }.distinct()
        val technicalSource = sources.firstOrNull() ?: "Catálogo Técnico Karsys 2026"

        val priceDecimal = dto.priceUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val quoteRequired = priceDecimal <= BigDecimal.ZERO
        val availableQty = (dto.qtyAvailable.toBigDecimalOrNull() ?: BigDecimal.ZERO)
            .subtract(dto.qtyReserved.toBigDecimalOrNull() ?: BigDecimal.ZERO)
        val isAvailable = availableQty > BigDecimal.ZERO

        val compatibleCarIds = compatCars.map { it.id }.distinct()
        val compatibleEngineIds = dto.productCompatibilities
            .filter { it.car == null }
            .mapNotNull { it.engine?.id }
            .distinct()
        val compatibleVehiclesLabel = buildList {
            compatCars.map { "${it.carModel.carBrand.name} ${it.carModel.name}" }.distinct().forEach { add(it) }
            if (isEmpty()) {
                compatEngines.map { "Motor ${it.displacementL}L ${it.code}" }.distinct().forEach { add(it) }
            }
        }.joinToString(" · ")
        val compatibleApplications = buildList {
            dto.productCompatibilities.forEach { compat ->
                val detSuffix = compat.determinantVariableValue?.trim()?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                val car = compat.car
                val engine = compat.engine
                if (car != null) {
                    val range = if (car.yearTo != null && car.yearTo != car.yearFrom) {
                        "${car.yearFrom}–${car.yearTo}"
                    } else if (car.yearTo == null) {
                        "${car.yearFrom}+"
                    } else {
                        "${car.yearFrom}"
                    }
                    val variant = formatCarVariantLabel(car)
                    add("${car.carModel.carBrand.name} ${car.carModel.name} ($range) · $variant$detSuffix")
                } else if (engine != null) {
                    add("Motor ${engine.displacementL}L ${engine.code}$detSuffix")
                }
            }
        }.distinct()

        val resolvedImageUrl = normalizeValidImageUrl(
            dto.imageUrl ?: extractImageUrlFromTechnicalSpecs(dto.technicalSpecs)
        )

        return PartItem(
            id = dto.publicId,
            publicId = dto.publicId,
            category = mappedCategory,
            brand = firstBrand,
            model = firstModel,
            yearsLabel = yearsLabel,
            isUniversal = isUniversal,
            name = dto.name,
            oemCode = dto.oemCode,
            alternateCode = altCode,
            equivalence = equiv,
            technicalSource = technicalSource,
            requiresVariant = determinantVar != null && determinantOpts.size > 1,
            priceUsd = priceDecimal.setScale(2, RoundingMode.HALF_UP).toPlainString(),
            isAvailable = isAvailable,
            backendId = dto.id,
            manufacturerBrand = manufacturerName,
            categorySlug = dto.category.slug,
            determinantVariableName = determinantVar,
            determinantOptions = determinantOpts,
            quoteRequired = quoteRequired,
            compatibleCarIds = compatibleCarIds,
            compatibleEngineIds = compatibleEngineIds,
            compatibleVehiclesLabel = compatibleVehiclesLabel,
            compatibleApplications = compatibleApplications,
            internalSku = dto.internalSku,
            hasExplicitCompatibilityData = true,
            imageUrl = resolvedImageUrl
        )
    }

    companion object {
        private fun formatCarVariantLabel(car: CarDto): String {
            val parts = buildList {
                if (car.engine.displacementL.isNotBlank()) add("${car.engine.displacementL}L")
                if (car.engine.code.isNotBlank()) add(car.engine.code)
                if (!car.transmission.isNullOrBlank()) add(car.transmission)
                if (!car.versionTrim.isNullOrBlank()) add(car.versionTrim)
            }
            return parts.joinToString(" · ")
        }

        private fun buildYearsLabel(
            cars: List<CarDto>,
            engines: List<EngineDto>,
            isUniversal: Boolean,
            specs: JsonElement?
        ): String {
            if (cars.isNotEmpty()) {
                val minY = cars.minOf { it.yearFrom }
                val maxY = cars.mapNotNull { it.yearTo }.maxOrNull()
                return if (maxY != null && maxY != minY) "$minY–$maxY" else "$minY+"
            }
            if (engines.isNotEmpty()) {
                return engines.map { "${it.displacementL}L ${it.code}" }.distinct().joinToString(" / ")
            }
            if (isUniversal) {
                return formatTechnicalSpecsSummary(specs).ifBlank { "Universal" }
            }
            return "Por código OEM"
        }

        private val IMAGE_SPEC_KEYS = setOf("imageurl", "image_url", "image", "photourl", "photo_url")

        internal fun normalizeValidImageUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            return if (parsed.scheme == "http" || parsed.scheme == "https") {
                parsed.toString()
            } else {
                null
            }
        }

        internal fun extractImageUrlFromTechnicalSpecs(specs: JsonElement?): String? {
            val obj = runCatching { specs?.jsonObject }.getOrNull() ?: return null
            for ((key, value) in obj.entries) {
                if (key.lowercase(Locale.ROOT) in IMAGE_SPEC_KEYS) {
                    val raw = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                    normalizeValidImageUrl(raw)?.let { return it }
                }
            }
            return null
        }

        private fun formatTechnicalSpecsSummary(specs: JsonElement?): String {
            val obj = runCatching { specs?.jsonObject }.getOrNull() ?: return ""
            return obj.entries
                .filterNot { (k, _) -> k.lowercase(Locale.ROOT) in IMAGE_SPEC_KEYS }
                .joinToString(" · ") { (k, v) ->
                    val valStr = runCatching { v.jsonPrimitive.content }.getOrElse { v.toString() }
                    "${k.replace('_', ' ')}: $valStr"
                }
        }

        private const val PRODUCT_CATEGORIES_QUERY = """
            query ProductCategories {
              productCategories(filter: { isActive: true }, take: 100) {
                id
                name
                slug
                sortOrder
                parentId
                determinantVariableName
              }
            }
        """

        private const val PRODUCTS_QUERY = """
            query Products(${"$"}filter: ProductFilter, ${"$"}take: Int) {
              products(filter: ${"$"}filter, take: ${"$"}take) {
                id
                publicId
                oemCode
                internalSku
                name
                manufacturer {
                  id
                  name
                }
                description
                fitmentType
                priceUsd
                qtyAvailable
                qtyReserved
                technicalSpecs
                category {
                  id
                  name
                  slug
                  sortOrder
                  parentId
                  determinantVariableName
                }
                productAlternateCodes {
                  alternateCode
                  brandReference
                  technicalSource {
                    title
                    version
                  }
                }
                productEquivalencesAsProduct {
                  equivalentProduct {
                    id
                    oemCode
                    manufacturer {
                      id
                      name
                    }
                    name
                  }
                  technicalSource {
                    title
                    version
                  }
                }
                productCompatibilities {
                  determinantVariableValue
                  car {
                    id
                    carModelId
                    yearFrom
                    yearTo
                    transmission
                    versionTrim
                    engine {
                      id
                      code
                      displacementL
                    }
                    carModel {
                      id
                      name
                      carBrand {
                        id
                        name
                      }
                    }
                  }
                  engine {
                    id
                    code
                    displacementL
                  }
                  technicalSource {
                    title
                    version
                  }
                }
              }
            }
        """

        private const val CLIENT_CARS_QUERY = """
            query ClientCars(${"$"}partnerId: BigInt!) {
              clientCars(where: { partnerId: ${"$"}partnerId, isActive: true }, take: 100) {
                id
                publicId
                partnerId
                carId
                alias
                licensePlate
                isActive
                car {
                  id
                  carModelId
                  yearFrom
                  yearTo
                  transmission
                  versionTrim
                  engine {
                    id
                    code
                    displacementL
                  }
                  carModel {
                    id
                    name
                    carBrand {
                      id
                      name
                    }
                  }
                }
              }
            }
        """

        private const val CREATE_CLIENT_CAR_MUTATION = """
            mutation CreateClientCar(${"$"}data: ClientCarCreateInput!) {
              createClientCar(data: ${"$"}data) {
                id
                publicId
                partnerId
                carId
                alias
                licensePlate
                isActive
                car {
                  id
                  carModelId
                  yearFrom
                  yearTo
                  transmission
                  versionTrim
                  engine {
                    id
                    code
                    displacementL
                  }
                  carModel {
                    id
                    name
                    carBrand {
                      id
                      name
                    }
                  }
                }
              }
            }
        """

        private const val DEACTIVATE_CLIENT_CAR_MUTATION = """
            mutation DeactivateClientCar(${"$"}id: BigInt!) {
              updateClientCar(id: ${"$"}id, data: { isActive: false }) {
                id
                publicId
                partnerId
                carId
                alias
                licensePlate
                isActive
                car {
                  id
                  carModelId
                  yearFrom
                  yearTo
                  transmission
                  versionTrim
                  engine {
                    id
                    code
                    displacementL
                  }
                  carModel {
                    id
                    name
                    carBrand {
                      id
                      name
                    }
                  }
                }
              }
            }
        """
    }
}
