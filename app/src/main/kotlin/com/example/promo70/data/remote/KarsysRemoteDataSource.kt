package com.example.promo70.data.remote

import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.AccountType
import com.example.promo70.model.CartItem
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleCarVariant
import com.example.promo70.model.VehicleModelSpec
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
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
    // Auth & Partner Linking
    // =========================================================================

    suspend fun login(
        baseUrl: String,
        login: String,
        password: String
    ): RemoteSessionBundle {
        val vars = buildJsonObject {
            put("input", buildJsonObject {
                put("login", login.trim())
                put("password", password)
            })
        }
        val payload = client.execute(
            baseUrl = baseUrl,
            query = LOGIN_MUTATION,
            variables = vars,
            deserializer = LoginMutationData.serializer()
        ).login

        val userRecord = findUserByPublicId(baseUrl, payload.user.id, payload.accessToken)
        var partner = userRecord?.partner
        if (partner == null && userRecord != null) {
            partner = findPartnerByEmail(baseUrl, payload.user.email, payload.accessToken)
            if (partner != null) {
                linkUserToPartner(baseUrl, userRecord.id, partner.id, payload.accessToken)
            }
        }

        return RemoteSessionBundle(
            accessToken = payload.accessToken,
            expiresInSeconds = payload.expiresIn,
            userPublicId = payload.user.id,
            userNumericId = userRecord?.id ?: "",
            username = payload.user.username,
            email = payload.user.email,
            fullName = payload.user.fullName,
            partnerId = partner?.id ?: userRecord?.partnerId,
            taxId = partner?.taxId,
            customerCategory = partner?.customerCategory
        )
    }

    suspend fun register(
        baseUrl: String,
        username: String,
        email: String,
        fullName: String,
        password: String,
        taxId: String,
        accountType: AccountType
    ): RemoteSessionBundle {
        val cleanTaxId = taxId.trim().uppercase()
        val cleanEmail = email.trim().lowercase()
        val cleanName = fullName.trim()
        val customerCategory = if (accountType == AccountType.WORKSHOP) {
            "WORKSHOP_MECHANIC"
        } else {
            "PARTICULAR"
        }

        val vars = buildJsonObject {
            put("input", buildJsonObject {
                put("username", username.trim().lowercase())
                put("email", cleanEmail)
                put("fullName", cleanName)
                put("password", password)
            })
        }

        val payload = client.execute(
            baseUrl = baseUrl,
            query = REGISTER_MUTATION,
            variables = vars,
            deserializer = RegisterMutationData.serializer()
        ).register

        val userRecord = findUserByPublicId(baseUrl, payload.user.id, payload.accessToken)
        val partner = ensurePartner(
            baseUrl = baseUrl,
            accessToken = payload.accessToken,
            name = cleanName,
            taxId = cleanTaxId,
            email = cleanEmail,
            customerCategory = customerCategory
        )

        if (userRecord != null && partner != null && userRecord.partnerId != partner.id) {
            linkUserToPartner(baseUrl, userRecord.id, partner.id, payload.accessToken)
        }

        return RemoteSessionBundle(
            accessToken = payload.accessToken,
            expiresInSeconds = payload.expiresIn,
            userPublicId = payload.user.id,
            userNumericId = userRecord?.id ?: "",
            username = payload.user.username,
            email = payload.user.email,
            fullName = payload.user.fullName,
            partnerId = partner?.id,
            taxId = partner?.taxId ?: cleanTaxId,
            customerCategory = partner?.customerCategory ?: customerCategory
        )
    }

    suspend fun ensurePartnerForAuthenticatedUser(
        baseUrl: String,
        accessToken: String,
        userPublicId: String,
        userNumericId: String?,
        name: String,
        taxId: String,
        email: String,
        accountType: AccountType
    ): PartnerDto? {
        val user = findUserByPublicId(baseUrl, userPublicId, accessToken)
        user?.partner?.let { return it }

        val customerCategory = if (accountType == AccountType.WORKSHOP) {
            "WORKSHOP_MECHANIC"
        } else {
            "PARTICULAR"
        }
        val normalizedTaxId = taxId.trim().uppercase().ifBlank {
            "V-${(user?.id ?: userNumericId ?: "0").padStart(8, '0')}"
        }
        val partner = ensurePartner(
            baseUrl = baseUrl,
            accessToken = accessToken,
            name = name.ifBlank { user?.fullName ?: "Cliente Karsys" },
            taxId = normalizedTaxId,
            email = email.ifBlank { user?.email ?: "" },
            customerCategory = customerCategory
        ) ?: return null

        val numericId = user?.id ?: userNumericId
        if (!numericId.isNullOrBlank() && user?.partnerId != partner.id) {
            linkUserToPartner(baseUrl, numericId, partner.id, accessToken)
        }
        return partner
    }

    private suspend fun findUserByPublicId(
        baseUrl: String,
        publicId: String,
        accessToken: String?
    ): UserRecordDto? {
        val vars = buildJsonObject { put("publicId", publicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = FIND_USER_BY_PUBLIC_ID_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = UsersQueryData.serializer()
        ).users.firstOrNull()
    }

    private suspend fun findPartnerByEmail(
        baseUrl: String,
        email: String,
        accessToken: String?
    ): PartnerDto? {
        if (email.isBlank()) return null
        val vars = buildJsonObject { put("email", email.trim().lowercase()) }
        return client.execute(
            baseUrl = baseUrl,
            query = FIND_PARTNER_BY_EMAIL_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = PartnersQueryData.serializer()
        ).partners.firstOrNull()
    }

    private suspend fun findPartnerByTaxId(
        baseUrl: String,
        taxId: String,
        accessToken: String?
    ): PartnerDto? {
        if (taxId.isBlank()) return null
        val vars = buildJsonObject { put("taxId", taxId.trim().uppercase()) }
        return client.execute(
            baseUrl = baseUrl,
            query = FIND_PARTNER_BY_TAX_ID_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = PartnersQueryData.serializer()
        ).partners.firstOrNull()
    }

    private suspend fun ensurePartner(
        baseUrl: String,
        accessToken: String?,
        name: String,
        taxId: String,
        email: String,
        customerCategory: String
    ): PartnerDto? {
        findPartnerByTaxId(baseUrl, taxId, accessToken)?.let { return it }
        val vars = buildJsonObject {
            put("data", buildJsonObject {
                put("publicId", UuidV7Generator.generate())
                put("name", name)
                put("taxId", taxId)
                put("partnerType", "CUSTOMER")
                put("customerCategory", customerCategory)
                if (email.isNotBlank()) put("email", email)
            })
        }
        return try {
            client.execute(
                baseUrl = baseUrl,
                query = CREATE_PARTNER_MUTATION,
                variables = vars,
                accessToken = accessToken,
                deserializer = CreatePartnerData.serializer()
            ).createPartner
        } catch (_: KarsysGraphQlException) {
            findPartnerByTaxId(baseUrl, taxId, accessToken)
        }
    }

    private suspend fun linkUserToPartner(
        baseUrl: String,
        userNumericId: String,
        partnerId: String,
        accessToken: String?
    ) {
        val vars = buildJsonObject {
            put("id", userNumericId)
            put("partnerId", partnerId)
        }
        runCatching {
            client.execute(
                baseUrl = baseUrl,
                query = LINK_USER_PARTNER_MUTATION,
                variables = vars,
                accessToken = accessToken,
                deserializer = UpdateUserData.serializer()
            )
        }
    }

    // =========================================================================
    // BCV Rate & Currencies
    // =========================================================================

    suspend fun fetchActiveBcvRate(
        baseUrl: String,
        accessToken: String? = null
    ): BcvRateContext? {
        val data = client.execute(
            baseUrl = baseUrl,
            query = RATES_AND_CURRENCIES_QUERY,
            accessToken = accessToken,
            deserializer = RatesAndCurrenciesData.serializer()
        )
        val usd = data.currencies.firstOrNull { it.code.equals("USD", ignoreCase = true) || it.isBase }
        val ves = data.currencies.firstOrNull { it.code.equals("VES", ignoreCase = true) }
        val usdId = usd?.id ?: return null
        val vesId = ves?.id ?: return null

        val matchingRates = data.rates.filter { rate ->
            (rate.fromCurrency?.code.equals("USD", ignoreCase = true) || rate.fromCurrencyId == usdId) &&
                (rate.toCurrency?.code.equals("VES", ignoreCase = true) || rate.toCurrencyId == vesId)
        }
        val latest = matchingRates.maxWithOrNull(
            compareBy<RateDto> { it.effectiveDate }.thenBy { it.id.toLongOrNull() ?: 0L }
        ) ?: return null

        return BcvRateContext(
            rateId = latest.id,
            rateValue = normalizeRateValue(latest.rateValue),
            usdCurrencyId = usdId,
            vesCurrencyId = vesId,
            effectiveDate = latest.effectiveDate
        )
    }

    // =========================================================================
    // Categories, Vehicles & Catalog Products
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

    suspend fun fetchVehicleSpecs(
        baseUrl: String,
        accessToken: String? = null
    ): List<VehicleModelSpec> {
        val data = client.execute(
            baseUrl = baseUrl,
            query = VEHICLE_CATALOG_QUERY,
            accessToken = accessToken,
            deserializer = VehicleCatalogQueryData.serializer()
        )
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val brandsById = (data.carBrands + data.vehicleBrands).associateBy { it.id }
        val modelsById = data.carModels.associateBy { it.id }
        val grouped = data.cars.groupBy { car ->
            val modelDto = modelsById[car.carModelId]
            val brandId = modelDto?.carBrand?.id ?: modelDto?.carBrandId ?: car.carModel.carBrand.id
            val brandName = brandsById[brandId]?.name
                ?: modelDto?.carBrand?.name
                ?: car.carModel.carBrand.name
            val modelName = modelDto?.name ?: car.carModel.name
            Triple(brandId, brandName, car.carModel.id) to modelName
        }
        return grouped.map { (key, cars) ->
            val (brandAndModelIds, modelName) = key
            val (brandId, brandName, modelId) = brandAndModelIds
            val years = cars.flatMap { car ->
                val end = (car.yearTo ?: currentYear).coerceAtLeast(car.yearFrom)
                (car.yearFrom..end).toList()
            }.distinct().sortedDescending()

            val carVariants = cars.map { car ->
                val label = formatCarVariantLabel(car)
                VehicleCarVariant(
                    carId = car.id,
                    label = label,
                    yearFrom = car.yearFrom,
                    yearTo = car.yearTo ?: currentYear,
                    engineId = car.engine.id,
                    engineCode = car.engine.code,
                    displacementL = car.engine.displacementL,
                    transmission = car.transmission.orEmpty(),
                    versionTrim = car.versionTrim.orEmpty()
                )
            }.sortedWith(compareByDescending<VehicleCarVariant> { it.yearTo }.thenBy { it.label })

            val variantLabels = carVariants.map { it.label }.distinct()
            VehicleModelSpec(
                brand = brandName,
                model = modelName,
                years = years,
                variantName = if (variantLabels.isNotEmpty()) "Variante / Motorización" else null,
                variants = variantLabels,
                brandId = brandId,
                modelId = modelId,
                carVariants = carVariants
            )
        }.sortedWith(compareBy<VehicleModelSpec> { it.brand }.thenBy { it.model })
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

    suspend fun searchByCode(
        baseUrl: String,
        code: String,
        accessToken: String? = null
    ): List<PartItem> {
        val vars = buildJsonObject { put("code", code.trim()) }
        val result = client.execute(
            baseUrl = baseUrl,
            query = SEARCH_BY_CODE_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = SearchByCodeData.serializer()
        ).searchByCode
        return result.items.map { mapPublicProductToPartItem(it) }
    }

    suspend fun searchByVehicle(
        baseUrl: String,
        brandId: String,
        modelId: String,
        year: Int,
        carId: String? = null,
        categoryId: String? = null,
        determinantValue: String? = null,
        accessToken: String? = null
    ): RemoteVehicleSearchOutcome {
        val input = buildJsonObject {
            put("brandId", brandId)
            put("modelId", modelId)
            put("year", year)
            if (!carId.isNullOrBlank()) put("carId", carId)
            if (!categoryId.isNullOrBlank()) put("categoryId", categoryId)
            if (!determinantValue.isNullOrBlank()) put("determinantValue", determinantValue)
        }
        val vars = buildJsonObject { put("input", input) }
        val union = client.execute(
            baseUrl = baseUrl,
            query = SEARCH_BY_VEHICLE_QUERY,
            variables = vars,
            accessToken = accessToken,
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
    // Sales & SaleLines ("Mis Pedidos")
    // =========================================================================

    suspend fun fetchSales(
        baseUrl: String,
        partnerId: String,
        accessToken: String? = null
    ): List<SalesOrder> {
        val vars = buildJsonObject { put("customerId", partnerId) }
        val sales = client.execute(
            baseUrl = baseUrl,
            query = SALES_BY_CUSTOMER_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = SalesQueryData.serializer()
        ).sales

        return sales.sortedByDescending { it.id.toLongOrNull() ?: 0L }
            .mapIndexed { idx, dto ->
                val seq = sales.size - idx
                mapSaleDtoToSalesOrder(dto, seq)
            }
    }

    suspend fun createSaleIdempotent(
        baseUrl: String,
        order: SalesOrder,
        partnerId: String,
        rateContext: BcvRateContext,
        productBackendIdsByPartId: Map<String, String>,
        accessToken: String? = null
    ): SalesOrder {
        // 1. Verificar idempotencia por publicId (UUIDv7)
        findSaleByPublicId(baseUrl, order.publicId, accessToken)?.let { existing ->
            return mapSaleDtoToSalesOrder(existing, order.sequenceNumber)
                .copy(vehicleReference = order.vehicleReference.ifBlank { "Pedido móvil" })
        }

        // 2. Resolver IDs numéricos de producto faltantes antes de crear la orden
        val resolvedLines = order.lines.map { line ->
            val backendProductId = line.productBackendId
                ?: productBackendIdsByPartId[line.partId]
                ?: findProductBackendIdByOem(baseUrl, line.oemCode, accessToken)
                ?: throw KarsysGraphQlException(
                    message = "No se encontró el identificador del repuesto ${line.oemCode} en el servidor.",
                    code = "NOT_FOUND"
                )
            line.copy(productBackendId = backendProductId)
        }

        val rateDecimal = rateContext.rateValue.toBigDecimalOrNull()
            ?: order.rateSnapshot.toBigDecimalOrNull()
            ?: BigDecimal(BimonetaryCalculator.RATE_BCV_BASE)

        val totalUsdDecimal = order.totalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val totalVesDecimal = totalUsdDecimal.multiply(rateDecimal).setScale(2, RoundingMode.HALF_UP)

        val orderNumber = order.orderNumber.ifBlank {
            "MOB-${order.publicId.takeLast(8).uppercase()}"
        }

        val saleData = buildJsonObject {
            put("publicId", order.publicId)
            put("orderNumber", orderNumber)
            put("customerId", partnerId)
            put("channel", "MOBILE")
            put("status", "CONFIRMED")
            put("fulfillmentStatus", "RECEIVED")
            put("currencyId", rateContext.usdCurrencyId)
            put("rateId", rateContext.rateId)
            put("exchangeRateVes", rateDecimal.setScale(6, RoundingMode.HALF_UP).toPlainString())
            put("subtotalUsd", totalUsdDecimal.setScale(2, RoundingMode.HALF_UP).toPlainString())
            put("totalUsd", totalUsdDecimal.setScale(2, RoundingMode.HALF_UP).toPlainString())
            put("totalVes", totalVesDecimal.toPlainString())
            put("deliveryType", if (order.deliveryMode == DeliveryMode.DISPATCH) "DELIVERY" else "PICKUP")
            if (order.deliveryMode == DeliveryMode.DISPATCH) {
                put("deliveryAddress", order.deliveryAddress.ifBlank { "Dirección por confirmar" })
            }
            put("confirmedAt", nowIsoUtc())
        }

        val createdSale = client.execute(
            baseUrl = baseUrl,
            query = CREATE_SALE_MUTATION,
            variables = buildJsonObject { put("data", saleData) },
            accessToken = accessToken,
            deserializer = CreateSaleData.serializer()
        ).createSale

        for (line in resolvedLines) {
            val unitUsd = line.unitPriceUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val qtyDecimal = BigDecimal(line.quantity)
            val lineSubUsd = unitUsd.multiply(qtyDecimal).setScale(2, RoundingMode.HALF_UP)
            val unitVes = unitUsd.multiply(rateDecimal).setScale(2, RoundingMode.HALF_UP)
            val lineSubVes = lineSubUsd.multiply(rateDecimal).setScale(2, RoundingMode.HALF_UP)

            val lineData = buildJsonObject {
                put("publicId", UuidV7Generator.generate())
                put("saleId", createdSale.id)
                put("productId", line.productBackendId!!)
                put("qty", qtyDecimal.toPlainString())
                put("unitPriceUsd", unitUsd.setScale(2, RoundingMode.HALF_UP).toPlainString())
                put("unitPriceVes", unitVes.toPlainString())
                put("subtotalUsd", lineSubUsd.toPlainString())
                put("subtotalVes", lineSubVes.toPlainString())
            }
            client.execute(
                baseUrl = baseUrl,
                query = CREATE_SALE_LINE_MUTATION,
                variables = buildJsonObject { put("data", lineData) },
                accessToken = accessToken,
                deserializer = CreateSaleLineData.serializer()
            )
        }

        return findSaleByPublicId(baseUrl, order.publicId, accessToken)?.let { full ->
            mapSaleDtoToSalesOrder(full, order.sequenceNumber).copy(
                vehicleReference = order.vehicleReference.ifBlank { "Pedido móvil" }
            )
        } ?: order.copy(
            backendId = createdSale.id,
            orderNumber = createdSale.orderNumber,
            rateSnapshot = normalizeRateValue(createdSale.exchangeRateVes),
            totalVes = createdSale.totalVes,
            status = OrderSyncStatus.RESERVED,
            conflictCode = "",
            conflictReason = "",
            lines = resolvedLines
        )
    }

    suspend fun cancelSale(
        baseUrl: String,
        saleBackendId: String,
        reason: String,
        accessToken: String? = null
    ): SaleDto {
        val vars = buildJsonObject {
            put("id", saleBackendId)
            put("data", buildJsonObject {
                put("status", "CANCELLED")
                put("fulfillmentStatus", "CANCELLED")
                put("cancelReason", reason.trim().ifBlank { "Cancelado por el cliente desde la app móvil" })
                put("cancelledAt", nowIsoUtc())
            })
        }
        return client.execute(
            baseUrl = baseUrl,
            query = UPDATE_SALE_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = UpdateSaleData.serializer()
        ).updateSale
    }

    private suspend fun findSaleByPublicId(
        baseUrl: String,
        publicId: String,
        accessToken: String?
    ): SaleDto? {
        val vars = buildJsonObject { put("publicId", publicId) }
        return client.execute(
            baseUrl = baseUrl,
            query = SALE_BY_PUBLIC_ID_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = SalesQueryData.serializer()
        ).sales.firstOrNull()
    }

    private suspend fun findProductBackendIdByOem(
        baseUrl: String,
        oemCode: String,
        accessToken: String?
    ): String? {
        val vars = buildJsonObject {
            put("filter", buildJsonObject {
                put("isActive", true)
                put("search", oemCode.trim())
            })
            put("take", 10)
        }
        val list = client.execute(
            baseUrl = baseUrl,
            query = PRODUCTS_QUERY,
            variables = vars,
            accessToken = accessToken,
            deserializer = ProductsQueryData.serializer()
        ).products
        return list.firstOrNull { it.oemCode.equals(oemCode, ignoreCase = true) }?.id
            ?: list.firstOrNull()?.id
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

    fun mapPublicProductToPartItem(
        dto: PublicProductDto,
        brandHint: String = "",
        modelHint: String = "",
        yearHint: Int? = null,
        existingPart: PartItem? = null
    ): PartItem {
        val isUniversal = dto.compatibility?.level == "UNIVERSAL" ||
            (existingPart?.isUniversal ?: dto.category.slug.startsWith("lubricantes")) ||
            dto.category.slug.startsWith("electrico") ||
            dto.category.slug.startsWith("iluminacion")
        val mappedCategory = PartCategory.fromSlugOrName(dto.category.slug, dto.category.name)

        val altCode = dto.alternateCodes.joinToString(" / ")
            .ifBlank { existingPart?.alternateCode.orEmpty() }
        val equiv = dto.equivalents.joinToString(", ") { "${it.manufacturerBrand} ${it.oemCode}".trim() }
            .ifBlank { existingPart?.equivalence ?: dto.description.orEmpty().ifBlank { "Repuesto ${dto.manufacturerBrand}" } }

        val sources = dto.compatibility?.sources.orEmpty().map { "${it.title} v${it.version}" }
        val technicalSource = sources.firstOrNull()
            ?: existingPart?.technicalSource
            ?: "Catálogo Técnico Karsys 2026"

        val priceDecimal = dto.price.usd?.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val quoteRequired = dto.price.quoteRequired || priceDecimal <= BigDecimal.ZERO
        val determinantVal = dto.compatibility?.determinantValue

        val resolvedImageUrl = normalizeValidImageUrl(
            dto.imageUrl
                ?: extractImageUrlFromTechnicalSpecs(dto.technicalSpecs)
                ?: existingPart?.imageUrl
        )

        return PartItem(
            id = dto.id,
            publicId = dto.id,
            category = mappedCategory,
            brand = brandHint.ifBlank { existingPart?.brand ?: dto.manufacturerBrand },
            model = modelHint.ifBlank { existingPart?.model ?: if (isUniversal) "Universal" else dto.category.name },
            yearsLabel = yearHint?.toString()
                ?: existingPart?.yearsLabel
                ?: formatTechnicalSpecsSummary(dto.technicalSpecs).ifBlank { "Universal" },
            isUniversal = isUniversal,
            name = dto.name,
            oemCode = dto.oemCode,
            alternateCode = altCode,
            equivalence = equiv,
            technicalSource = technicalSource,
            requiresVariant = existingPart?.requiresVariant ?: false,
            priceUsd = priceDecimal.setScale(2, RoundingMode.HALF_UP).toPlainString(),
            isAvailable = dto.availability == "AVAILABLE",
            backendId = existingPart?.backendId,
            manufacturerBrand = dto.manufacturerBrand,
            categorySlug = dto.category.slug,
            determinantVariableName = existingPart?.determinantVariableName,
            determinantOptions = listOfNotNull(determinantVal).ifEmpty { existingPart?.determinantOptions.orEmpty() },
            quoteRequired = quoteRequired,
            priceVesSnapshot = dto.price.ves,
            compatibilityLevel = dto.compatibility?.level,
            compatibleCarIds = existingPart?.compatibleCarIds.orEmpty(),
            compatibleEngineIds = existingPart?.compatibleEngineIds.orEmpty(),
            compatibleVehiclesLabel = existingPart?.compatibleVehiclesLabel.orEmpty(),
            compatibleApplications = existingPart?.compatibleApplications.orEmpty(),
            internalSku = existingPart?.internalSku.orEmpty(),
            hasExplicitCompatibilityData = existingPart?.hasExplicitCompatibilityData ?: true,
            imageUrl = resolvedImageUrl
        )
    }

    private fun mapSaleDtoToSalesOrder(dto: SaleDto, sequenceNumber: Int): SalesOrder {
        val status = when (dto.status.uppercase()) {
            "CANCELLED" -> OrderSyncStatus.CANCELLED
            else -> OrderSyncStatus.RESERVED
        }
        val deliveryMode = if (dto.deliveryType.equals("DELIVERY", ignoreCase = true)) {
            DeliveryMode.DISPATCH
        } else {
            DeliveryMode.STORE_PICKUP
        }
        val cartLines = dto.saleLines.map { line ->
            CartItem(
                partId = line.product?.publicId ?: line.productId,
                name = line.product?.name ?: "Repuesto #${line.productId}",
                oemCode = line.product?.oemCode.orEmpty(),
                compatibilityLabel = "Catálogo Karsys",
                unitPriceUsd = line.unitPriceUsd,
                quantity = line.qty.toBigDecimalOrNull()?.toInt()?.coerceAtLeast(1) ?: 1,
                productBackendId = line.productId
            )
        }
        val itemsSummary = if (cartLines.isNotEmpty()) {
            cartLines.joinToString(" + ") { "${it.name} (×${it.quantity})" }
        } else {
            dto.orderNumber
        }
        return SalesOrder(
            sequenceNumber = sequenceNumber,
            publicId = dto.publicId,
            label = if (dto.orderNumber.isNotBlank()) "Pedido ${dto.orderNumber}" else "Pedido #%02d".format(Locale.US, sequenceNumber),
            createdAtLabel = formatDisplayDate(dto.confirmedAt ?: dto.createdAt),
            vehicleReference = if (deliveryMode == DeliveryMode.DISPATCH && !dto.deliveryAddress.isNullOrBlank()) {
                dto.deliveryAddress
            } else {
                "Pedido ${dto.channel}"
            },
            deliveryMode = deliveryMode,
            itemsSummary = itemsSummary,
            totalUsd = dto.totalUsd.toBigDecimalOrNull()?.setScale(2, RoundingMode.HALF_UP)?.toPlainString() ?: dto.totalUsd,
            rateSnapshot = normalizeRateValue(dto.exchangeRateVes),
            status = status,
            cancelReason = dto.cancelReason.orEmpty(),
            backendId = dto.id,
            orderNumber = dto.orderNumber,
            deliveryAddress = dto.deliveryAddress.orEmpty(),
            totalVes = dto.totalVes,
            lines = cartLines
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

        private fun normalizeRateValue(raw: String): String {
            val decimal = raw.toBigDecimalOrNull() ?: return BimonetaryCalculator.RATE_BCV_BASE
            return decimal.setScale(2, RoundingMode.HALF_UP).toPlainString()
        }

        private fun formatDisplayDate(isoDate: String): String {
            return if (isoDate.length >= 16) {
                isoDate.substring(0, 10) + " · " + isoDate.substring(11, 16)
            } else {
                isoDate
            }
        }

        private fun nowIsoUtc(): String {
            val df = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            df.timeZone = TimeZone.getTimeZone("UTC")
            return df.format(Date())
        }

        private const val LOGIN_MUTATION = """
            mutation Login(${"$"}input: LoginInput!) {
              login(input: ${"$"}input) {
                accessToken
                expiresIn
                user {
                  id
                  username
                  email
                  fullName
                  emailVerified
                  roles
                }
              }
            }
        """

        private const val REGISTER_MUTATION = """
            mutation Register(${"$"}input: RegisterInput!) {
              register(input: ${"$"}input) {
                accessToken
                expiresIn
                user {
                  id
                  username
                  email
                  fullName
                  emailVerified
                  roles
                }
              }
            }
        """

        private const val FIND_USER_BY_PUBLIC_ID_QUERY = """
            query FindUserByPublicId(${"$"}publicId: String!) {
              users(where: { publicId: ${"$"}publicId }, take: 1) {
                id
                publicId
                username
                email
                fullName
                partnerId
                partner {
                  id
                  publicId
                  name
                  taxId
                  customerCategory
                  email
                  phone
                }
              }
            }
        """

        private const val FIND_PARTNER_BY_EMAIL_QUERY = """
            query FindPartnerByEmail(${"$"}email: String!) {
              partners(where: { email: ${"$"}email }, take: 1) {
                id
                publicId
                name
                taxId
                customerCategory
                email
                phone
              }
            }
        """

        private const val FIND_PARTNER_BY_TAX_ID_QUERY = """
            query FindPartnerByTaxId(${"$"}taxId: String!) {
              partners(where: { taxId: ${"$"}taxId }, take: 1) {
                id
                publicId
                name
                taxId
                customerCategory
                email
                phone
              }
            }
        """

        private const val CREATE_PARTNER_MUTATION = """
            mutation CreatePartner(${"$"}data: PartnerCreateInput!) {
              createPartner(data: ${"$"}data) {
                id
                publicId
                name
                taxId
                customerCategory
                email
                phone
              }
            }
        """

        private const val LINK_USER_PARTNER_MUTATION = """
            mutation LinkUserPartner(${"$"}id: BigInt!, ${"$"}partnerId: BigInt!) {
              updateUser(id: ${"$"}id, data: { partnerId: ${"$"}partnerId }) {
                id
                publicId
                username
                email
                fullName
                partnerId
              }
            }
        """

        private const val RATES_AND_CURRENCIES_QUERY = """
            query RatesAndCurrencies {
              currencies(where: { isActive: true }, take: 20) {
                id
                code
                isBase
                symbol
              }
              rates(take: 50) {
                id
                rateValue
                effectiveDate
                fromCurrencyId
                toCurrencyId
                fromCurrency { code }
                toCurrency { code }
              }
            }
        """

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

        private const val VEHICLE_CATALOG_QUERY = """
            query VehicleCatalog {
              carBrands(where: { isActive: true }, take: 100) {
                id
                name
              }
              carModels(where: { isActive: true }, take: 200) {
                id
                name
                carBrandId
                carBrand {
                  id
                  name
                }
              }
              cars(where: { isActive: true }, take: 500) {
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

        private const val SEARCH_BY_CODE_QUERY = """
            query SearchByCode(${"$"}code: String) {
              searchByCode(code: ${"$"}code) {
                total
                emptyMessage {
                  code
                  text
                }
                items {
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
                    quoteRequired
                    rateDate
                    usd
                    ves
                  }
                  equivalents {
                    id
                    oemCode
                    name
                    manufacturerBrand
                    availability
                    price {
                      quoteRequired
                      rateDate
                      usd
                      ves
                    }
                  }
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
                      quoteRequired
                      rateDate
                      usd
                      ves
                    }
                    compatibility {
                      level
                      determinantValue
                      sources {
                        title
                        version
                      }
                    }
                    equivalents {
                      id
                      oemCode
                      name
                      manufacturerBrand
                      availability
                      price {
                        quoteRequired
                        rateDate
                        usd
                        ves
                      }
                    }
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

        private const val SALES_BY_CUSTOMER_QUERY = """
            query SalesByCustomer(${"$"}customerId: BigInt!) {
              sales(where: { customerId: ${"$"}customerId }, take: 100) {
                id
                publicId
                orderNumber
                customerId
                channel
                status
                fulfillmentStatus
                deliveryType
                deliveryAddress
                exchangeRateVes
                subtotalUsd
                totalUsd
                totalVes
                cancelReason
                createdAt
                confirmedAt
                saleLines {
                  id
                  publicId
                  productId
                  qty
                  unitPriceUsd
                  unitPriceVes
                  subtotalUsd
                  subtotalVes
                  product {
                    id
                    publicId
                    name
                    oemCode
                  }
                }
              }
            }
        """

        private const val SALE_BY_PUBLIC_ID_QUERY = """
            query SaleByPublicId(${"$"}publicId: String!) {
              sales(where: { publicId: ${"$"}publicId }, take: 1) {
                id
                publicId
                orderNumber
                customerId
                channel
                status
                fulfillmentStatus
                deliveryType
                deliveryAddress
                exchangeRateVes
                subtotalUsd
                totalUsd
                totalVes
                cancelReason
                createdAt
                confirmedAt
                saleLines {
                  id
                  publicId
                  productId
                  qty
                  unitPriceUsd
                  unitPriceVes
                  subtotalUsd
                  subtotalVes
                  product {
                    id
                    publicId
                    name
                    oemCode
                  }
                }
              }
            }
        """

        private const val CREATE_SALE_MUTATION = """
            mutation CreateSale(${"$"}data: SaleCreateInput!) {
              createSale(data: ${"$"}data) {
                id
                publicId
                orderNumber
                customerId
                channel
                status
                fulfillmentStatus
                deliveryType
                deliveryAddress
                exchangeRateVes
                subtotalUsd
                totalUsd
                totalVes
                cancelReason
                createdAt
                confirmedAt
              }
            }
        """

        private const val CREATE_SALE_LINE_MUTATION = """
            mutation CreateSaleLine(${"$"}data: SaleLineCreateInput!) {
              createSaleLine(data: ${"$"}data) {
                id
                publicId
                productId
                qty
                unitPriceUsd
                unitPriceVes
                subtotalUsd
                subtotalVes
              }
            }
        """

        private const val UPDATE_SALE_MUTATION = """
            mutation UpdateSale(${"$"}id: BigInt!, ${"$"}data: SaleUpdateInput!) {
              updateSale(id: ${"$"}id, data: ${"$"}data) {
                id
                publicId
                orderNumber
                customerId
                channel
                status
                fulfillmentStatus
                deliveryType
                deliveryAddress
                exchangeRateVes
                subtotalUsd
                totalUsd
                totalVes
                cancelReason
                createdAt
                confirmedAt
              }
            }
        """
    }
}
