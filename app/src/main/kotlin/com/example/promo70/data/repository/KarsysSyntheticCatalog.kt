package com.example.promo70.data.repository

import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.AssistantResponseStatus
import com.example.promo70.model.CartItem
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleModelSpec

/**
 * Conjunto de datos sintéticos (`CAT`, `VEN`, `ACC`) alineados al prototipo interactivo de clientes
 * y al Manual de Software v1.1 de Karsys Motriz.
 */
object KarsysSyntheticCatalog {

    const val VOICE_SAMPLE_TRANSCRIPT: String =
        "Busco kit de correa de tiempo para Aveo 2011 motor 1.6..."

    val vehicleCatalog: List<VehicleModelSpec> = listOf(
        VehicleModelSpec(
            brand = "Chevrolet",
            model = "Aveo",
            years = listOf(2009, 2010, 2011, 2012, 2013, 2014),
            variantName = "Motorización",
            variants = listOf("1.6L DOHC", "1.4L SOHC")
        ),
        VehicleModelSpec(
            brand = "Toyota",
            model = "Corolla",
            years = listOf(2011, 2012, 2013, 2014, 2015, 2016),
            variantName = "Motorización",
            variants = listOf("1.8L", "1.6L")
        ),
        VehicleModelSpec(
            brand = "Ford",
            model = "Fiesta",
            years = listOf(2011, 2012, 2013, 2014, 2015),
            variantName = "Tipo de caja",
            variants = listOf("Automática", "Sincrónica")
        ),
        VehicleModelSpec(
            brand = "Hyundai",
            model = "Elantra",
            years = listOf(2014, 2015, 2016, 2017, 2018),
            variantName = null,
            variants = emptyList()
        )
    )

    fun findVehicleSpec(brand: String, model: String): VehicleModelSpec? {
        return vehicleCatalog.firstOrNull {
            it.brand.equals(brand, ignoreCase = true) && it.model.equals(model, ignoreCase = true)
        }
    }

    fun availableBrands(): List<String> = vehicleCatalog.map { it.brand }.distinct()

    fun modelsForBrand(brand: String): List<VehicleModelSpec> =
        vehicleCatalog.filter { it.brand == brand }

    val partsCatalog: List<PartItem> = listOf(
        PartItem(
            id = "p-aveo-1",
            publicId = "01939f00-0001-7000-8000-000000000101",
            category = PartCategory.BRAKES,
            brand = "Chevrolet",
            model = "Aveo",
            yearsLabel = "2009–2014",
            isUniversal = false,
            name = "Pastillas de Freno Delanteras",
            oemCode = "96475176",
            alternateCode = "D1035",
            equivalence = "Brembo P10025",
            technicalSource = "Catálogo Brembo 2025",
            requiresVariant = false,
            priceUsd = "28.50",
            isAvailable = true
        ),
        PartItem(
            id = "p-aveo-2",
            publicId = "01939f00-0002-7000-8000-000000000102",
            category = PartCategory.ENGINE,
            brand = "Chevrolet",
            model = "Aveo",
            yearsLabel = "2009–2014",
            isUniversal = false,
            name = "Kit de Correa de Tiempo + Tensor",
            oemCode = "93744703",
            alternateCode = "TCK335",
            equivalence = "Gates TCK335",
            technicalSource = "Catálogo Gates Distribución 2025",
            requiresVariant = true,
            priceUsd = "42.50",
            isAvailable = true
        ),
        PartItem(
            id = "p-aveo-3",
            publicId = "01939f00-0003-7000-8000-000000000103",
            category = PartCategory.ENGINE,
            brand = "Chevrolet",
            model = "Aveo",
            yearsLabel = "2009–2014",
            isUniversal = false,
            name = "Bomba de Agua con Empacadura",
            oemCode = "96352650",
            alternateCode = "AW5091",
            equivalence = "Aisin WPG-018",
            technicalSource = "Manual Técnico Aisin 2025",
            requiresVariant = true,
            priceUsd = "34.00",
            isAvailable = true
        ),
        PartItem(
            id = "p-aveo-4",
            publicId = "01939f00-0004-7000-8000-000000000104",
            category = PartCategory.FILTERS,
            brand = "Chevrolet",
            model = "Aveo",
            yearsLabel = "2009–2014",
            isUniversal = false,
            name = "Filtro de Aceite Sellado",
            oemCode = "96395221",
            alternateCode = "PH3387A",
            equivalence = "ACDelco PF47",
            technicalSource = "Catálogo ACDelco 2025",
            requiresVariant = false,
            priceUsd = "8.50",
            isAvailable = false
        ),
        PartItem(
            id = "p-corolla-1",
            publicId = "01939f00-0005-7000-8000-000000000105",
            category = PartCategory.FILTERS,
            brand = "Toyota",
            model = "Corolla",
            yearsLabel = "2011–2016",
            isUniversal = false,
            name = "Filtro de Aceite Tipo Elemento",
            oemCode = "04152-YZZA6",
            alternateCode = "OX414D1",
            equivalence = "Denso 150-2000",
            technicalSource = "Catálogo Toyota OEM 2025",
            requiresVariant = false,
            priceUsd = "11.50",
            isAvailable = true
        ),
        PartItem(
            id = "p-corolla-2",
            publicId = "01939f00-0006-7000-8000-000000000106",
            category = PartCategory.ENGINE,
            brand = "Toyota",
            model = "Corolla",
            yearsLabel = "2011–2016",
            isUniversal = false,
            name = "Juego de Bujías Iridium (x4)",
            oemCode = "90919-01253",
            alternateCode = "SC20HR11",
            equivalence = "Denso SC20HR11",
            technicalSource = "Catálogo Denso Encendido 2025",
            requiresVariant = true,
            priceUsd = "36.00",
            isAvailable = true
        ),
        PartItem(
            id = "p-fiesta-1",
            publicId = "01939f00-0007-7000-8000-000000000107",
            category = PartCategory.TRANSMISSION,
            brand = "Ford",
            model = "Fiesta",
            yearsLabel = "2011–2015",
            isUniversal = false,
            name = "Base / Soporte de Caja",
            oemCode = "8V5Z-6068-A",
            alternateCode = "EM-4140",
            equivalence = "Anchor 3214",
            technicalSource = "Catálogo Ford 2025",
            requiresVariant = true,
            priceUsd = "44.00",
            isAvailable = true
        ),
        PartItem(
            id = "p-fiesta-2",
            publicId = "01939f00-0008-7000-8000-000000000108",
            category = PartCategory.BRAKES,
            brand = "Ford",
            model = "Fiesta",
            yearsLabel = "2011–2015",
            isUniversal = false,
            name = "Pastillas de Freno Delanteras",
            oemCode = "BE8Z-2001-A",
            alternateCode = "D1454",
            equivalence = "TRW GDB1862",
            technicalSource = "Catálogo TRW 2025",
            requiresVariant = false,
            priceUsd = "29.00",
            isAvailable = true
        ),
        PartItem(
            id = "p-elantra-1",
            publicId = "01939f00-0009-7000-8000-000000000109",
            category = PartCategory.BRAKES,
            brand = "Hyundai",
            model = "Elantra",
            yearsLabel = "2014–2018",
            isUniversal = false,
            name = "Pastillas de Freno Delanteras",
            oemCode = "58101-3XA10",
            alternateCode = "D1543",
            equivalence = "Hi-Q SP1399",
            technicalSource = "Catálogo Sangsin Hi-Q 2025",
            requiresVariant = false,
            priceUsd = "31.00",
            isAvailable = true
        ),
        PartItem(
            id = "p-elantra-2",
            publicId = "01939f00-0010-7000-8000-000000000110",
            category = PartCategory.FILTERS,
            brand = "Hyundai",
            model = "Elantra",
            yearsLabel = "2014–2018",
            isUniversal = false,
            name = "Filtro de Aire de Motor",
            oemCode = "28113-3X000",
            alternateCode = "CA11116",
            equivalence = "Wix 49019",
            technicalSource = "Catálogo Wix 2025",
            requiresVariant = false,
            priceUsd = "13.00",
            isAvailable = true
        ),
        PartItem(
            id = "p-univ-1",
            publicId = "01939f00-0011-7000-8000-000000000111",
            category = PartCategory.UNIVERSAL,
            brand = "Universal",
            model = "Todos",
            yearsLabel = "Todos",
            isUniversal = true,
            name = "Líquido de Frenos Sintético DOT 4 (500 ml)",
            oemCode = "UNIV-DOT4-500",
            alternateCode = "BF-DOT4",
            equivalence = "Bosch ENV4",
            technicalSource = "Norma FMVSS 116 DOT 4 · Universal verificado",
            requiresVariant = false,
            priceUsd = "9.50",
            isAvailable = true
        )
    )

    data class DemoAccountSeed(
        val key: String,
        val profile: CustomerProfile,
        val vehicles: List<SavedVehicle>,
        val repeatHistory: List<RepeatPurchaseRecord>,
        val orders: List<SalesOrder>
    )

    val particularSeed = DemoAccountSeed(
        key = "particular",
        profile = CustomerProfile(
            publicId = "01939f00-0100-7000-8000-000000000201",
            name = "María Gómez",
            accountType = AccountType.PARTICULAR,
            documentId = "V-19842310",
            email = "maria.gomez@correo.com",
            demoKey = "particular"
        ),
        vehicles = listOf(
            SavedVehicle(
                publicId = "01939f00-0201-7000-8000-000000000301",
                brand = "Hyundai",
                model = "Elantra",
                year = 2016,
                variantName = null,
                variantValue = "",
                alias = "Mi Elantra",
                plate = "AE321JK"
            ),
            SavedVehicle(
                publicId = "01939f00-0202-7000-8000-000000000302",
                brand = "Chevrolet",
                model = "Aveo",
                year = 2011,
                variantName = "Motorización",
                variantValue = "1.6L DOHC",
                alias = "Aveo Familiar",
                plate = "AB123CD"
            )
        ),
        repeatHistory = listOf(
            RepeatPurchaseRecord(
                id = "rep-m1",
                dateLabel = "18/11/2026",
                vehicleLabel = "Hyundai Elantra 2016 · Mi Elantra",
                items = listOf(
                    CartItem(
                        partId = "p-elantra-1",
                        name = "Pastillas de Freno Delanteras",
                        oemCode = "58101-3XA10",
                        compatibilityLabel = "Hyundai Elantra",
                        unitPriceUsd = "31.00",
                        quantity = 1
                    ),
                    CartItem(
                        partId = "p-elantra-2",
                        name = "Filtro de Aire de Motor",
                        oemCode = "28113-3X000",
                        compatibilityLabel = "Hyundai Elantra",
                        unitPriceUsd = "13.00",
                        quantity = 1
                    )
                )
            )
        ),
        orders = listOf(
            SalesOrder(
                sequenceNumber = 1,
                publicId = "01939f00-0301-7000-8000-000000000401",
                label = "Pedido #01",
                createdAtLabel = "Ayer, 16:20",
                vehicleReference = "Hyundai Elantra 2016 · Mi Elantra",
                deliveryMode = DeliveryMode.STORE_PICKUP,
                itemsSummary = "Filtro de Aire de Motor (×1)",
                totalUsd = "13.00",
                rateSnapshot = BimonetaryCalculator.RATE_BCV_BASE,
                status = OrderSyncStatus.RESERVED
            )
        )
    )

    val workshopSeed = DemoAccountSeed(
        key = "taller",
        profile = CustomerProfile(
            publicId = "01939f00-0101-7000-8000-000000000202",
            name = "Taller Carlos",
            accountType = AccountType.WORKSHOP,
            documentId = "J-40291834-2",
            email = "compras@tallercarlos.com",
            demoKey = "taller"
        ),
        vehicles = listOf(
            SavedVehicle(
                publicId = "01939f00-0203-7000-8000-000000000303",
                brand = "Chevrolet",
                model = "Aveo",
                year = 2011,
                variantName = "Motorización",
                variantValue = "",
                alias = "Aveo Taxi Cliente",
                plate = "AB123CD"
            ),
            SavedVehicle(
                publicId = "01939f00-0204-7000-8000-000000000304",
                brand = "Toyota",
                model = "Corolla",
                year = 2014,
                variantName = "Motorización",
                variantValue = "1.8L",
                alias = "Corolla Flota Norte",
                plate = "AC456EF"
            ),
            SavedVehicle(
                publicId = "01939f00-0205-7000-8000-000000000305",
                brand = "Ford",
                model = "Fiesta",
                year = 2012,
                variantName = "Tipo de caja",
                variantValue = "Automática",
                alias = "Fiesta Bahía 2",
                plate = "AD789GH"
            ),
            SavedVehicle(
                publicId = "01939f00-0206-7000-8000-000000000306",
                brand = "Hyundai",
                model = "Elantra",
                year = 2016,
                variantName = null,
                variantValue = "",
                alias = "Elantra Particular",
                plate = "AE321JK"
            )
        ),
        repeatHistory = listOf(
            RepeatPurchaseRecord(
                id = "rep-1",
                dateLabel = "22/11/2026",
                vehicleLabel = "Toyota Corolla 2014 · Corolla Flota Norte",
                items = listOf(
                    CartItem(
                        partId = "p-corolla-1",
                        name = "Filtro de Aceite Tipo Elemento",
                        oemCode = "04152-YZZA6",
                        compatibilityLabel = "Toyota Corolla",
                        unitPriceUsd = "11.50",
                        quantity = 2
                    ),
                    CartItem(
                        partId = "p-corolla-2",
                        name = "Juego de Bujías Iridium (x4)",
                        oemCode = "90919-01253",
                        compatibilityLabel = "Toyota Corolla",
                        variantLabel = "1.8L",
                        unitPriceUsd = "36.00",
                        quantity = 1
                    )
                )
            ),
            RepeatPurchaseRecord(
                id = "rep-2",
                dateLabel = "15/11/2026",
                vehicleLabel = "Chevrolet Aveo 2011 · Aveo Taxi Cliente",
                items = listOf(
                    CartItem(
                        partId = "p-aveo-1",
                        name = "Pastillas de Freno Delanteras",
                        oemCode = "96475176",
                        compatibilityLabel = "Chevrolet Aveo",
                        unitPriceUsd = "28.50",
                        quantity = 1
                    )
                )
            )
        ),
        orders = listOf(
            SalesOrder(
                sequenceNumber = 1,
                publicId = "01939f00-0302-7000-8000-000000000402",
                label = "Pedido #01",
                createdAtLabel = "Hoy, 17:45",
                vehicleReference = "Toyota Corolla 2014 · Corolla Flota Norte",
                deliveryMode = DeliveryMode.STORE_PICKUP,
                itemsSummary = "Filtro de Aceite Tipo Elemento (×2)",
                totalUsd = "23.00",
                rateSnapshot = BimonetaryCalculator.RATE_BCV_BASE,
                status = OrderSyncStatus.RESERVED
            )
        )
    )

    fun buildVoiceAssistantResponse(): AssistantQueryResponse {
        return AssistantQueryResponse(
            mode = AssistantInputMode.VOICE,
            status = AssistantResponseStatus.ANSWER,
            clarification = VOICE_SAMPLE_TRANSCRIPT,
            interpretation = "Distribución Chevrolet Aveo 2011 · Motorización 1.6L DOHC",
            traceId = "trc-voice-7001",
            candidates = listOf(
                AssistantCandidate(
                    partId = "p-aveo-2",
                    name = "Kit de Correa de Tiempo + Tensor",
                    compatibilityLabel = "Chevrolet Aveo (1.6L DOHC)",
                    oemCode = "93744703",
                    technicalSource = "Catálogo Gates Distribución 2025 · Sec. 4",
                    priceUsd = "42.50",
                    isAvailable = true,
                    confidenceScore = 0.94,
                    suggestedVariant = "1.6L DOHC"
                ),
                AssistantCandidate(
                    partId = "p-aveo-3",
                    name = "Bomba de Agua con Empacadura",
                    compatibilityLabel = "Chevrolet Aveo",
                    oemCode = "96352650",
                    technicalSource = "Manual Técnico Aisin 2025 · Pág. 18",
                    priceUsd = "34.00",
                    isAvailable = true,
                    confidenceScore = 0.72,
                    suggestedVariant = "1.6L DOHC"
                )
            )
        )
    }

    fun buildPhotoAssistantResponse(): AssistantQueryResponse {
        return AssistantQueryResponse(
            mode = AssistantInputMode.PHOTO,
            status = AssistantResponseStatus.ANSWER,
            clarification = "Pastillas de freno delanteras",
            lowConfidence = true,
            interpretation = "Geometría de pastilla cerámica eje delantero",
            traceId = "trc-photo-7002",
            candidates = listOf(
                AssistantCandidate(
                    partId = "p-aveo-1",
                    name = "Pastillas de Freno Delanteras",
                    compatibilityLabel = "Chevrolet Aveo",
                    oemCode = "96475176",
                    technicalSource = "Catálogo Brembo 2025 · Pág. 42",
                    priceUsd = "28.50",
                    isAvailable = true,
                    confidenceScore = 0.91
                ),
                AssistantCandidate(
                    partId = "p-fiesta-2",
                    name = "Pastillas de Freno Delanteras",
                    compatibilityLabel = "Ford Fiesta",
                    oemCode = "BE8Z-2001-A",
                    technicalSource = "Catálogo TRW 2025 · Pág. 61",
                    priceUsd = "29.00",
                    isAvailable = true,
                    confidenceScore = 0.65
                )
            )
        )
    }
}
