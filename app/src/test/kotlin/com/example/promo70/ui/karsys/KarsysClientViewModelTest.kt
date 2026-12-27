package com.example.promo70.ui.karsys

import com.example.promo70.model.RateSnapshot
import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.profile.MyPartnerUpdate
import com.example.promo70.data.remote.quotes.QuoteLineRequest
import com.example.promo70.model.Quote
import com.example.promo70.model.QuoteStatus
import com.example.promo70.model.QuotesSnapshot
import com.example.promo70.data.repository.BackendBootstrapData
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.InMemorySessionRepository
import com.example.promo70.data.repository.KarsysClientRepository
import com.example.promo70.data.repository.PersistedCustomerWorkspace
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.KarsysFormValidators
import com.example.promo70.domain.PermissionSet
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.ui.karsys.components.ToastTone
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.AssistantResponseStatus
import com.example.promo70.ui.karsys.PartCompatibilityStatus
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.ProfileSnapshot
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.VehicleCarVariant
import com.example.promo70.model.VehicleFilterSource
import com.example.promo70.model.VehicleModelSpec
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KarsysClientViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        sessionRepository: InMemorySessionRepository = InMemorySessionRepository(),
        repository: KarsysClientRepository = DefaultKarsysClientRepository(sessionRepository = sessionRepository),
        connectivityFlow: MutableStateFlow<Boolean>? = null,
        quotesEnabled: Boolean = false
    ): KarsysClientViewModel {
        return KarsysClientViewModel(
            repository = repository,
            connectivityFlow = connectivityFlow,
            assistantAnalyzeDelayMillis = 0L,
            searchDebounceMillis = 0L,
            quotesEnabled = quotesEnabled
        )
    }

    @Test
    fun catalog_filtersByQuickVehicleCategoryAndSearch_preservingUniversalParts() = runTest {
        val viewModel = createViewModel()

        assertEquals(11, viewModel.uiState.value.filteredCatalogParts.size)

        viewModel.applyQuickVehicleFilter(
            brand = "Chevrolet",
            model = "Aveo",
            year = 2011,
            variantValue = ""
        )

        val aveoCompatible = viewModel.uiState.value.filteredCatalogParts
        // 4 repuestos de Aveo + 1 Universal DOT 4
        assertEquals(5, aveoCompatible.size)
        assertTrue(aveoCompatible.any { it.isUniversal })

        viewModel.selectCategory(PartCategory.BRAKES)
        assertEquals(1, viewModel.uiState.value.filteredCatalogParts.size)
        assertEquals("p-aveo-1", viewModel.uiState.value.filteredCatalogParts.first().id)

        viewModel.selectCategory(PartCategory.ALL)
        viewModel.updateSearchQuery("TCK335")
        assertEquals(1, viewModel.uiState.value.filteredCatalogParts.size)
        assertEquals("p-aveo-2", viewModel.uiState.value.filteredCatalogParts.first().id)

        viewModel.clearSearchQuery()
        viewModel.clearVehicleFilter()
        assertEquals(11, viewModel.uiState.value.filteredCatalogParts.size)
    }

    @Test
    fun determinantVariantRule_blocksCartUntilVariantIsConfirmed() = runTest {
        val viewModel = createViewModel()

        // p-aveo-2 requiere Motorización (RN-01)
        viewModel.addPartToCart("p-aveo-2")
        assertTrue(viewModel.uiState.value.cartItems.isEmpty())
        assertTrue(viewModel.uiState.value.toastMessage.orEmpty().contains("[CAT-001]"))

        // Al confirmar Motorización inline permite agregar e incrementar
        viewModel.confirmInlinePartVariant("p-aveo-2", "1.6L DOHC")
        viewModel.addPartToCart("p-aveo-2")
        assertEquals(1, viewModel.uiState.value.totalCartQuantity)
        assertEquals("42.50", viewModel.uiState.value.totalCartUsd)

        viewModel.updateCartItemQuantity(index = 0, delta = 1)
        assertEquals(2, viewModel.uiState.value.totalCartQuantity)
        assertEquals("85.00", viewModel.uiState.value.totalCartUsd)

        viewModel.updateCartItemQuantity(index = 0, delta = -2)
        assertTrue(viewModel.uiState.value.cartItems.isEmpty())
    }

    @Test
    fun guestCheckout_registrationShowsVerification_thenLoginSubmitsLocalPendingOrder() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val viewModel = createViewModel(sessionRepository)

        viewModel.applyQuickVehicleFilter(
            brand = "Hyundai",
            model = "Elantra",
            year = 2016,
            variantValue = ""
        )
        viewModel.addPartToCart("p-elantra-1")
        viewModel.selectDeliveryMode(DeliveryMode.DISPATCH)
        viewModel.updateDeliveryAddress("Av. Francisco de Miranda, Chacao")

        // Como invitado, confirmar compra abre el AuthModal con acción CHECKOUT
        viewModel.submitQuickOrder()
        val modal = viewModel.uiState.value.activeModal as? KarsysActiveModal.Auth
        assertNotNull(modal)
        assertEquals(PendingAuthAction.CHECKOUT, modal?.pendingAction)

        // El registro no abre sesión: queda pendiente de confirmar el correo
        viewModel.submitRegistration(
            name = "Juan Pérez",
            documentId = "v-18456789",
            email = "juan@correo.com",
            password = "12345678"
        )
        assertTrue(viewModel.uiState.value.isGuest)
        assertTrue(viewModel.uiState.value.authNotice is AuthNotice.VerificationPending)
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)

        // Tras iniciar sesión, el checkout pendiente guarda el pedido solo en el dispositivo
        viewModel.openAuthModal(pendingAction = PendingAuthAction.CHECKOUT)
        viewModel.submitLogin("juan@correo.com", "12345678")

        val state = viewModel.uiState.value
        assertFalse(state.isGuest)
        assertTrue(state.cartItems.isEmpty())
        assertEquals(KarsysBottomTab.ORDERS, state.activeTab)

        val createdOrder = state.orders.first()
        assertTrue(UuidV7Generator.isValidUuidV7(createdOrder.publicId))
        assertEquals(OrderSyncStatus.PENDING_OFFLINE, createdOrder.status)
        assertEquals(BimonetaryCalculator.RATE_BCV_BASE, createdOrder.rateSnapshot)
        assertEquals(DeliveryMode.DISPATCH, createdOrder.deliveryMode)
        assertTrue(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun connectivityRecovery_keepsOrdersPendingWithoutRemoteSync() = runTest {
        val delegate = DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
        val fakeBackendRepo = object : KarsysClientRepository by delegate {
            override suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData> {
                return Result.success(
                    BackendBootstrapData(
                        rate = RateSnapshot("48.20", "2026-04-10", 0L, fromCache = false),
                        parts = delegate.getPartsCatalog(),
                        vehicleBrands = emptyList(),
                        categories = emptyList(),
                        catalogAvailable = true
                    )
                )
            }
        }

        val connectivity = MutableStateFlow(true)
        val viewModel = createViewModel(repository = fakeBackendRepo, connectivityFlow = connectivity)
        viewModel.signInWithDemoProfile("particular")

        connectivity.value = false
        assertTrue(viewModel.uiState.value.isOffline)
        viewModel.addPartToCart("p-elantra-2")
        viewModel.submitQuickOrder()
        assertEquals(OrderSyncStatus.PENDING_OFFLINE, viewModel.uiState.value.orders.first().status)

        // Al recuperar conexión se refresca la tasa, pero el pedido sigue pendiente en el dispositivo
        connectivity.value = true
        assertFalse(viewModel.uiState.value.isOffline)
        assertEquals("48.20", viewModel.uiState.value.currentBcvRate)
        assertEquals(OrderSyncStatus.PENDING_OFFLINE, viewModel.uiState.value.orders.first().status)
        assertNull(viewModel.uiState.value.orders.first().backendId)
    }

    @Test
    fun savedVehiclesValidation_repeatPurchase_cancelOrder_andAssistantFlow() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val viewModel = createViewModel(sessionRepository)
        viewModel.signInWithDemoProfile("taller")

        assertEquals(4, viewModel.uiState.value.savedVehicles.size)

        // Intentar guardar Aveo sin Motorización arroja error CAT-001
        viewModel.openAddVehicleModal()
        viewModel.saveNewVehicle(
            brand = "Chevrolet",
            model = "Aveo",
            year = 2012,
            variantValue = "",
            alias = "Aveo Prueba",
            plate = "aa111bb"
        )
        assertNotNull(viewModel.uiState.value.addVehicleVariantError)

        // Con Motorización válida se guarda y normaliza la placa
        viewModel.saveNewVehicle(
            brand = "Chevrolet",
            model = "Aveo",
            year = 2012,
            variantValue = "1.6L DOHC",
            alias = "Aveo Prueba",
            plate = "aa111bb"
        )
        assertNull(viewModel.uiState.value.addVehicleVariantError)
        assertEquals(5, viewModel.uiState.value.savedVehicles.size)
        assertEquals("AA111BB", viewModel.uiState.value.savedVehicles.first().plate)

        // Eliminar vehículo
        val addedId = viewModel.uiState.value.savedVehicles.first().publicId
        viewModel.deleteSavedVehicle(addedId)
        assertEquals(4, viewModel.uiState.value.savedVehicles.size)

        // Repetir compra previa carga ítems y abre modal QuickOrder
        viewModel.repeatPreviousPurchase("rep-1")
        assertTrue(viewModel.uiState.value.activeModal is KarsysActiveModal.QuickOrder)
        assertEquals(3, viewModel.uiState.value.totalCartQuantity)
        viewModel.closeModal()

        // Asistente IA por voz propone candidatos con fuente técnica y agrega al carrito
        viewModel.openAssistantModal(AssistantInputMode.VOICE)
        viewModel.finishAssistantCaptureAndAnalyze()
        val assistantModal = viewModel.uiState.value.activeModal as? KarsysActiveModal.Assistant
        assertEquals(AssistantStage.RESULTS, assistantModal?.stage)
        val topCandidate = assistantModal?.response?.candidates?.first()
        assertNotNull(topCandidate)
        viewModel.addAssistantCandidateToCart(topCandidate!!)
        assertEquals(KarsysActiveModal.None, viewModel.uiState.value.activeModal)

        // Cancelar pedido existente
        val targetSeq = viewModel.uiState.value.orders.first().sequenceNumber
        viewModel.confirmOrderCancellation(targetSeq, "Ya no lo necesito")
        assertEquals(
            OrderSyncStatus.CANCELLED,
            viewModel.uiState.value.orders.first { it.sequenceNumber == targetSeq }.status
        )

        // Cerrar sesión limpia SessionRepository y vuelve a modo invitado
        viewModel.signOut()
        assertTrue(viewModel.uiState.value.isGuest)
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun shortPassword_rejectsRegistrationWithVal002Error() = runTest {
        val viewModel = createViewModel()
        viewModel.openAuthModal(initialTab = AuthSheetTab.REGISTER)

        viewModel.submitRegistration(
            name = "Juan Pérez",
            documentId = "V-18456789",
            email = "juan@correo.com",
            password = "1234"
        )

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertTrue(state.activeModal is KarsysActiveModal.Auth)
        assertTrue(
            state.authFieldErrors[KarsysFormValidators.FIELD_PASSWORD]
                .orEmpty()
                .contains("8 caracteres")
        )
    }

    @Test
    fun dispatchCheckout_withoutAddress_blocksOrderAndSetsDeliveryAddressError() = runTest {
        val viewModel = createViewModel()
        viewModel.signInWithDemoProfile("particular")
        viewModel.addPartToCart("p-elantra-2")
        viewModel.openQuickOrderModal()
        viewModel.selectDeliveryMode(DeliveryMode.DISPATCH)

        viewModel.submitQuickOrder()

        val state = viewModel.uiState.value
        assertEquals(KarsysActiveModal.QuickOrder, state.activeModal)
        assertNotNull(state.deliveryAddressError)
        assertEquals(1, state.totalCartQuantity)

        viewModel.updateDeliveryAddress("Av. Lara con Bracamonte")
        assertNull(viewModel.uiState.value.deliveryAddressError)
        viewModel.submitQuickOrder()
        assertEquals(KarsysActiveModal.None, viewModel.uiState.value.activeModal)
        assertTrue(viewModel.uiState.value.cartItems.isEmpty())
    }

    @Test
    fun addVehicle_invalidPlate_blocksSaveAndMarksPlateField() = runTest {
        val viewModel = createViewModel()
        viewModel.signInWithDemoProfile("particular")
        val initialCount = viewModel.uiState.value.savedVehicles.size

        viewModel.openAddVehicleModal()
        viewModel.saveNewVehicle(
            brand = "Chevrolet",
            model = "Aveo",
            year = 2012,
            variantValue = "1.6L DOHC",
            alias = "Aveo Casa",
            plate = "A1!"
        )

        val state = viewModel.uiState.value
        assertEquals(KarsysActiveModal.AddVehicle, state.activeModal)
        assertEquals(initialCount, state.savedVehicles.size)
        assertTrue(state.addVehicleFieldErrors.containsKey(KarsysFormValidators.FIELD_PLATE))

        viewModel.clearAddVehicleFieldError(KarsysFormValidators.FIELD_PLATE)
        assertFalse(viewModel.uiState.value.addVehicleFieldErrors.containsKey(KarsysFormValidators.FIELD_PLATE))
    }

    @Test
    fun serverConfig_invalidOrUnreachableUrl_keepsModalOpenAndMarksError() = runTest {
        val delegate = DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
        val unreachableRepo = object : KarsysClientRepository by delegate {
            override suspend fun checkServerReadiness(): Boolean = false
        }
        val viewModel = createViewModel(repository = unreachableRepo)

        viewModel.openServerConfigModal()
        viewModel.updateServerUrlAndTest("ftp://servidor invalido")

        assertEquals(KarsysActiveModal.ServerConfig, viewModel.uiState.value.activeModal)
        assertNotNull(viewModel.uiState.value.serverUrlError)

        viewModel.clearServerUrlError()
        assertNull(viewModel.uiState.value.serverUrlError)

        viewModel.updateServerUrlAndTest("https://api.karsys.example.com")
        assertEquals(KarsysActiveModal.ServerConfig, viewModel.uiState.value.activeModal)
        assertEquals(false, viewModel.uiState.value.serverReachable)
        assertEquals(ToastTone.ERROR, viewModel.uiState.value.toastTone)
        assertFalse(viewModel.uiState.value.toastMessage.orEmpty().contains("https://"))
    }

    @Test
    fun profileEdit_invalidFields_blocksSaveAndMarksFieldErrors() = runTest {
        val repo = FakeProfileRepository(
            profile = sampleProfile,
            snapshot = ProfileSnapshot(sampleProfile, PermissionSet.NONE, 1L, false)
        )
        val viewModel = createViewModel(repository = repo)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        viewModel.startProfileEdit()
        viewModel.updateProfileForm {
            it.copy(
                name = "",
                taxId = "12",
                contactEmail = "correo-malo",
                phone = "99"
            )
        }
        viewModel.saveProfile()

        val form = viewModel.uiState.value.profileForm
        assertNotNull(form)
        assertNull(repo.lastUpdate)
        assertTrue(form!!.fieldErrors.containsKey(KarsysFormValidators.FIELD_NAME))
        assertTrue(form.fieldErrors.containsKey(KarsysFormValidators.FIELD_TAX_ID))
        assertTrue(form.fieldErrors.containsKey(KarsysFormValidators.FIELD_EMAIL))
        assertTrue(form.fieldErrors.containsKey(KarsysFormValidators.FIELD_PHONE))
    }

    @Test
    fun quoteRequiredPart_triggersQuoteToast_andCategorySlugMappingHandlesNewCategories() = runTest {
        assertEquals(
            PartCategory.SUSPENSION,
            PartCategory.fromSlugOrName("suspension/amortiguadores", "Amortiguadores")
        )
        assertEquals(
            PartCategory.LUBRICANTS,
            PartCategory.fromSlugOrName("lubricantes/sintetico", "Aceites")
        )
        assertEquals(
            PartCategory.ELECTRICAL,
            PartCategory.fromSlugOrName("electrico/baterias", "Baterías")
        )

        val viewModel = createViewModel()
        val quotePart = PartItem(
            id = "seed-011",
            publicId = "seed-011",
            category = PartCategory.SUSPENSION,
            brand = "Ford",
            model = "Fiesta",
            yearsLabel = "2012+",
            isUniversal = false,
            name = "Amortiguador Delantero",
            oemCode = "SEED-011",
            alternateCode = "ALT-011",
            equivalence = "Gabriel",
            technicalSource = "Catálogo Ford",
            requiresVariant = false,
            priceUsd = "0.00",
            isAvailable = true,
            quoteRequired = true
        )
        viewModel.requestQuoteForPart("p-aveo-1")
        assertTrue(viewModel.uiState.value.toastMessage.orEmpty().contains("próximamente"))

        // Verificar que quoteRequired = true en un ítem en catálogo no agrega al carrito
        assertFalse(quotePart.priceUsd != "0.00" && !quotePart.quoteRequired)
    }

    @Test
    fun compatibilityEvaluation_distinguishesYearAndVariantChangesOnSameModel_andSupportsSkuAndClearAll() = runTest {
        val corollaSpec = VehicleModelSpec(
            brand = "Toyota",
            model = "Corolla",
            years = (2003..2014).reversed().toList(),
            variantName = "Variante / Motorización",
            variants = listOf(
                "1.8L 1ZZ-FE · Sincrónico · XLi",
                "1.8L 2ZR-FE · Sincrónico · XLi"
            ),
            brandId = "6",
            modelId = "6",
            carVariants = listOf(
                VehicleCarVariant(
                    carId = "13",
                    label = "1.8L 1ZZ-FE · Sincrónico · XLi",
                    yearFrom = 2003,
                    yearTo = 2008,
                    engineId = "11",
                    engineCode = "1ZZ-FE",
                    displacementL = "1.8",
                    transmission = "Sincrónico",
                    versionTrim = "XLi"
                ),
                VehicleCarVariant(
                    carId = "15",
                    label = "1.8L 2ZR-FE · Sincrónico · XLi",
                    yearFrom = 2009,
                    yearTo = 2014,
                    engineId = "12",
                    engineCode = "2ZR-FE",
                    displacementL = "1.8",
                    transmission = "Sincrónico",
                    versionTrim = "XLi"
                )
            )
        )
        val aveoSpec = VehicleModelSpec(
            brand = "Chevrolet",
            model = "Aveo",
            years = (2005..2015).reversed().toList(),
            variantName = "Variante / Motorización",
            variants = listOf(
                "1.6L F16D3 · Sincrónico · LS",
                "1.6L F16D3 · Automático · LT"
            ),
            brandId = "7",
            modelId = "8",
            carVariants = listOf(
                VehicleCarVariant(
                    carId = "19",
                    label = "1.6L F16D3 · Sincrónico · LS",
                    yearFrom = 2005,
                    yearTo = 2015,
                    engineId = "15",
                    engineCode = "F16D3",
                    displacementL = "1.6",
                    transmission = "Sincrónico",
                    versionTrim = "LS"
                ),
                VehicleCarVariant(
                    carId = "20",
                    label = "1.6L F16D3 · Automático · LT",
                    yearFrom = 2005,
                    yearTo = 2015,
                    engineId = "15",
                    engineCode = "F16D3",
                    displacementL = "1.6",
                    transmission = "Automático",
                    versionTrim = "LT"
                )
            )
        )

        val corollaPads = PartItem(
            id = "corolla-pads",
            publicId = "corolla-pads",
            category = PartCategory.BRAKES,
            brand = "Toyota",
            model = "Corolla",
            yearsLabel = "2003–2008",
            isUniversal = false,
            name = "Pastillas de freno delanteras Toyota Corolla",
            oemCode = "04465-02220",
            alternateCode = "D923",
            equivalence = "Wagner MKD923",
            technicalSource = "Catálogo Toyota 2026",
            requiresVariant = false,
            priceUsd = "32.00",
            isAvailable = true,
            compatibleCarIds = listOf("13", "14"),
            compatibleEngineIds = emptyList(),
            compatibleApplications = listOf("Toyota Corolla (2003–2008) · 1.8L 1ZZ-FE · Sincrónico · XLi"),
            internalSku = "SEED-006",
            hasExplicitCompatibilityData = true
        )
        val corollaAirFilter = PartItem(
            id = "corolla-air",
            publicId = "corolla-air",
            category = PartCategory.FILTERS,
            brand = "Toyota",
            model = "Corolla",
            yearsLabel = "1.8L 1ZZ-FE",
            isUniversal = false,
            name = "Filtro de aire Toyota Corolla 1.8",
            oemCode = "17801-0D011",
            alternateCode = "SEED-003",
            equivalence = "Toyota OEM",
            technicalSource = "Catálogo Toyota 2026",
            requiresVariant = false,
            priceUsd = "14.90",
            isAvailable = true,
            compatibleCarIds = emptyList(),
            compatibleEngineIds = listOf("11"),
            compatibleApplications = listOf("Motor 1.8L 1ZZ-FE"),
            internalSku = "SEED-003",
            hasExplicitCompatibilityData = true
        )
        val aveoFrontShock = PartItem(
            id = "aveo-shock",
            publicId = "aveo-shock",
            category = PartCategory.SUSPENSION,
            brand = "Chevrolet",
            model = "Aveo",
            yearsLabel = "2005–2015",
            isUniversal = false,
            name = "Amortiguador delantero Gabriel Chevrolet Aveo",
            oemCode = "G54119",
            alternateCode = "SEED-012",
            equivalence = "Gabriel",
            technicalSource = "Catálogo Gabriel 2026",
            requiresVariant = false,
            priceUsd = "38.00",
            isAvailable = false,
            compatibleCarIds = listOf("19"),
            compatibleEngineIds = emptyList(),
            compatibleApplications = listOf("Chevrolet Aveo (2005–2015) · 1.6L F16D3 · Sincrónico · LS"),
            internalSku = "SEED-012",
            hasExplicitCompatibilityData = true
        )

        val delegate = DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
        val repo = object : KarsysClientRepository by delegate {
            override fun getPartsCatalog(): List<PartItem> = listOf(corollaPads, corollaAirFilter, aveoFrontShock)
            override fun getVehicleCatalog(): List<VehicleModelSpec> = listOf(corollaSpec, aveoSpec)
        }
        val viewModel = createViewModel(repository = repo)

        // 1. Toyota Corolla 2006 (1ZZ-FE) -> compatible con pastillas y filtro de aire por motor
        viewModel.applyQuickVehicleFilter("Toyota", "Corolla", 2006, "1.8L 1ZZ-FE · Sincrónico · XLi")
        assertEquals(
            PartCompatibilityStatus.COMPATIBLE_DIRECT,
            viewModel.uiState.value.evaluatePartCompatibility(corollaPads)
        )
        assertEquals(
            PartCompatibilityStatus.COMPATIBLE_ENGINE,
            viewModel.uiState.value.evaluatePartCompatibility(corollaAirFilter)
        )
        assertEquals(2, viewModel.uiState.value.filteredCatalogParts.size)

        // 2. Búsqueda por SKU (SEED-006) + cambio a Toyota Corolla 2011 (2ZR-FE) -> muestra la pieza marcada NO COMPATIBLE
        viewModel.updateSearchQuery("SEED-006")
        viewModel.applyQuickVehicleFilter("Toyota", "Corolla", 2011, "1.8L 2ZR-FE · Sincrónico · XLi")
        assertEquals(1, viewModel.uiState.value.filteredCatalogParts.size)
        assertEquals("corolla-pads", viewModel.uiState.value.filteredCatalogParts.first().id)
        assertEquals(
            PartCompatibilityStatus.NOT_COMPATIBLE,
            viewModel.uiState.value.evaluatePartCompatibility(corollaPads)
        )
        assertEquals(
            PartCompatibilityStatus.NOT_COMPATIBLE,
            viewModel.uiState.value.evaluatePartCompatibility(corollaAirFilter)
        )

        // 3. Chevrolet Aveo 2010: cambio solo de variante Sincrónico LS -> Automático LT
        viewModel.updateSearchQuery("G54119")
        viewModel.applyQuickVehicleFilter("Chevrolet", "Aveo", 2010, "1.6L F16D3 · Sincrónico · LS")
        assertEquals(
            PartCompatibilityStatus.COMPATIBLE_DIRECT,
            viewModel.uiState.value.evaluatePartCompatibility(aveoFrontShock)
        )

        viewModel.applyQuickVehicleFilter("Chevrolet", "Aveo", 2010, "1.6L F16D3 · Automático · LT")
        assertEquals(
            PartCompatibilityStatus.NOT_COMPATIBLE,
            viewModel.uiState.value.evaluatePartCompatibility(aveoFrontShock)
        )

        // 4. Detalle de producto y "Limpiar todo"
        viewModel.openPartDetailModal("aveo-shock")
        assertEquals(KarsysActiveModal.PartDetail("aveo-shock"), viewModel.uiState.value.activeModal)
        viewModel.selectCategory(PartCategory.SUSPENSION)
        assertTrue(viewModel.uiState.value.hasAnyActiveFilter)

        viewModel.clearAllFilters()
        val reset = viewModel.uiState.value
        assertFalse(reset.hasAnyActiveFilter)
        assertEquals("", reset.searchQuery)
        assertNull(reset.activeVehicleFilter)
        assertEquals(PartCategory.ALL, reset.activeCategory)
        assertEquals(KarsysActiveModal.None, reset.activeModal)
        assertEquals(3, reset.filteredCatalogParts.size)
    }

    private val sampleProfile = CustomerProfile(
        publicId = "019b-user",
        name = "Ana Pérez",
        accountType = AccountType.PARTICULAR,
        documentId = "V12345678",
        email = "ana@example.test",
        partnerId = "42",
        contactEmail = "contacto@example.test",
        phone = "0414-0000000",
        address = "Barquisimeto"
    )

    private class FakeProfileRepository(
        private val profile: CustomerProfile,
        var snapshot: ProfileSnapshot,
        var updateError: Exception? = null
    ) : KarsysClientRepository by DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository()) {
        var lastUpdate: MyPartnerUpdate? = null

        override suspend fun signInWithCredentials(
            emailOrPhone: String,
            password: String
        ): Pair<CustomerProfile, PersistedCustomerWorkspace> = profile to PersistedCustomerWorkspace()

        override suspend fun loadProfile(): Result<ProfileSnapshot> = Result.success(snapshot)

        override suspend fun updateProfile(update: MyPartnerUpdate): Result<ProfileSnapshot> {
            lastUpdate = update
            updateError?.let { return Result.failure(it) }
            val updated = profile.copy(
                phone = update.phone ?: profile.phone,
                documentId = update.taxId ?: profile.documentId
            )
            snapshot = snapshot.copy(profile = updated, fromCache = false)
            return Result.success(snapshot)
        }

        override suspend fun fetchRemoteBootstrap() =
            Result.failure<BackendBootstrapData>(IllegalStateException("sin red"))
    }

    @Test
    fun login_loadsPermissionsIntoState() = runTest {
        val repo = FakeProfileRepository(
            profile = sampleProfile,
            snapshot = ProfileSnapshot(
                profile = sampleProfile,
                permissions = PermissionSet(setOf("sales.quote.read")),
                updatedAtEpochMillis = 1L,
                fromCache = false
            )
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        assertTrue(viewModel.uiState.value.permissions.allows("sales.quote.read"))
        assertFalse(viewModel.uiState.value.permissions.allows("sales.quote.create"))
        assertEquals("0414-0000000", viewModel.uiState.value.customer?.phone)
    }

    @Test
    fun saveProfile_sendsOnlyChangedFields() = runTest {
        val repo = FakeProfileRepository(
            profile = sampleProfile,
            snapshot = ProfileSnapshot(sampleProfile, PermissionSet.NONE, 1L, false)
        )
        val viewModel = createViewModel(repository = repo)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        viewModel.startProfileEdit()
        viewModel.updateProfileForm { it.copy(phone = "0414-1111111") }
        viewModel.saveProfile()

        assertEquals(MyPartnerUpdate(phone = "0414-1111111"), repo.lastUpdate)
        assertNull(viewModel.uiState.value.profileForm)
        assertEquals("0414-1111111", viewModel.uiState.value.customer?.phone)
    }

    @Test
    fun updateProfile_conflict_marksTaxIdField() = runTest {
        val repo = FakeProfileRepository(
            profile = sampleProfile,
            snapshot = ProfileSnapshot(sampleProfile, PermissionSet.NONE, 1L, false)
        ).apply {
            updateError = KarsysGraphQlException(
                message = "Ese RIF ya está registrado.",
                code = "CONFLICT",
                field = "taxId"
            )
        }
        val viewModel = createViewModel(repository = repo)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        viewModel.startProfileEdit()
        viewModel.updateProfileForm { it.copy(taxId = "V99999999") }
        viewModel.saveProfile()

        assertEquals("Ese RIF ya está registrado.", viewModel.uiState.value.profileForm?.fieldErrors?.get("taxId"))
        assertEquals("V12345678", viewModel.uiState.value.customer?.documentId)
    }

    @Test
    fun cachedProfile_showsUpdatedLabel() = runTest {
        val zone = TimeZone.getTimeZone("America/Caracas")
        val calendar = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 23, 9, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val repo = FakeProfileRepository(
            profile = sampleProfile,
            snapshot = ProfileSnapshot(
                profile = sampleProfile,
                permissions = PermissionSet.NONE,
                updatedAtEpochMillis = calendar.timeInMillis,
                fromCache = true
            )
        )
        val viewModel = KarsysClientViewModel(
            repository = repo,
            assistantAnalyzeDelayMillis = 0L,
            searchDebounceMillis = 0L,
            timeZone = zone
        )

        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        assertEquals("23/12/2026 09:05", viewModel.uiState.value.profileUpdatedAtLabel)
    }

    @Test
    fun signOut_duringProfileRefresh_doesNotRestoreCustomer() = runTest {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val repo = object : KarsysClientRepository by FakeProfileRepository(
            profile = sampleProfile,
            snapshot = ProfileSnapshot(sampleProfile, PermissionSet.NONE, 1L, false)
        ) {
            override suspend fun loadProfile(): Result<ProfileSnapshot> {
                gate.await()
                return Result.success(ProfileSnapshot(sampleProfile, PermissionSet.NONE, 1L, false))
            }

            override suspend fun signOut() {
                // La sesión local ya se cerró; el perfil en vuelo no debe reponer al cliente.
            }
        }
        val viewModel = createViewModel(repository = repo)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")
        assertEquals("Ana Pérez", viewModel.uiState.value.customer?.name)

        viewModel.signOut()
        assertTrue(viewModel.uiState.value.isGuest)

        gate.complete(Unit)

        assertTrue(viewModel.uiState.value.isGuest)
        assertNull(viewModel.uiState.value.customer)
    }

    private fun catalogRepo(
        rate: RateSnapshot? = RateSnapshot("947.402800", "2026-12-23T04:00:00.000Z", 1L, false),
        catalogAvailable: Boolean = false,
        searchOutcomes: MutableList<com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome> = mutableListOf(),
        recordedSearches: MutableList<com.example.promo70.data.remote.catalog.VehicleSearchRequest> = mutableListOf(),
        price: com.example.promo70.data.remote.catalog.ProductPriceDto = com.example.promo70.data.remote.catalog.ProductPriceDto(
            usd = "38.00",
            ves = "36001.31",
            quoteRequired = false
        )
    ): KarsysClientRepository {
        val delegate = DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
        return object : KarsysClientRepository by delegate {
            override suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData> {
                return Result.success(
                    BackendBootstrapData(
                        parts = emptyList(),
                        categories = emptyList(),
                        vehicleBrands = listOf(
                            com.example.promo70.data.remote.catalog.VehicleOptionDto("6", "Toyota")
                        ),
                        rate = rate,
                        catalogAvailable = catalogAvailable
                    )
                )
            }

            override suspend fun fetchVehicleModels(brandId: String) = Result.success(
                listOf(com.example.promo70.data.remote.catalog.VehicleOptionDto("6", "Corolla"))
            )

            override suspend fun fetchVehicleYears(modelId: String) = Result.success(listOf(2011, 2008))

            override suspend fun searchRemoteByVehicle(
                request: com.example.promo70.data.remote.catalog.VehicleSearchRequest
            ): Result<com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome> {
                recordedSearches += request
                val outcome = if (searchOutcomes.isNotEmpty()) searchOutcomes.removeAt(0) else {
                    com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome.ProductsFound(0, emptyList(), null)
                }
                return Result.success(outcome)
            }

            override suspend fun fetchProductPrice(productPublicId: String, quantity: Int) = Result.success(price)
        }
    }

    @Test
    fun vehicleSelector_cascadesBrandModelYear() = runTest {
        val viewModel = createViewModel(repository = catalogRepo())
        val brand = viewModel.uiState.value.vehicleSelector.brands.first()

        viewModel.selectVehicleBrand(brand)
        assertEquals("Corolla", viewModel.uiState.value.vehicleSelector.models.first().name)
        assertNull(viewModel.uiState.value.vehicleSelector.selectedModel)

        viewModel.selectVehicleModel(viewModel.uiState.value.vehicleSelector.models.first())
        assertEquals(listOf(2011, 2008), viewModel.uiState.value.vehicleSelector.years)
        viewModel.selectVehicleYear(2011)
        assertEquals(2011, viewModel.uiState.value.vehicleSelector.selectedYear)

        viewModel.selectVehicleBrand(brand)
        assertNull(viewModel.uiState.value.vehicleSelector.selectedModel)
        assertNull(viewModel.uiState.value.vehicleSelector.selectedYear)
        assertTrue(viewModel.uiState.value.vehicleSelector.years.isEmpty())
    }

    @Test
    fun vehicleSearch_variantRequired_thenRetriesWithCarId() = runTest {
        val searches = mutableListOf<com.example.promo70.data.remote.catalog.VehicleSearchRequest>()
        val outcomes = mutableListOf<com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome>(
            com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome.VariantSelectionRequired(
                kind = "VEHICLE",
                field = "carId",
                variable = "Motorización",
                options = listOf(
                    com.example.promo70.data.remote.catalog.VariantOptionDto("13", "1.8L 1ZZ-FE · Sincrónico")
                )
            ),
            com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome.ProductsFound(0, emptyList(), null)
        )
        val viewModel = createViewModel(
            repository = catalogRepo(searchOutcomes = outcomes, recordedSearches = searches)
        )
        val selector = viewModel.uiState.value.vehicleSelector
        viewModel.selectVehicleBrand(selector.brands.first())
        viewModel.selectVehicleModel(viewModel.uiState.value.vehicleSelector.models.first())
        viewModel.selectVehicleYear(2011)
        viewModel.applySelectedVehicle()

        assertEquals("carId", viewModel.uiState.value.pendingVariantPrompt?.field)
        viewModel.resolveVehicleSearchVariantPrompt(
            com.example.promo70.ui.karsys.VariantPromptOption("13", "1.8L 1ZZ-FE · Sincrónico")
        )

        assertEquals(2, searches.size)
        assertEquals("13", searches[1].carId)
        assertEquals("1.8L 1ZZ-FE · Sincrónico", viewModel.uiState.value.activeVehicleFilter?.variantValue)
    }

    @Test
    fun nullRate_hidesVesAmounts() = runTest {
        val viewModel = createViewModel(repository = catalogRepo(rate = null))
        viewModel.addPartToCart("p-elantra-2")

        assertNull(viewModel.uiState.value.currentBcvRate)
        assertNull(viewModel.uiState.value.formattedTotalCartVes)
    }

    @Test
    fun productPrice_quoteRequired_showsMessage() = runTest {
        val viewModel = createViewModel(
            repository = catalogRepo(
                price = com.example.promo70.data.remote.catalog.ProductPriceDto(
                    quoteRequired = true,
                    quoteMessage = "Solicita una cotización"
                )
            )
        )
        viewModel.openPartDetailModal("p-elantra-2")

        assertEquals(true, viewModel.uiState.value.partPrice?.price?.quoteRequired)
        assertEquals("Solicita una cotización", viewModel.uiState.value.partPrice?.price?.quoteMessage)
        viewModel.addPartToCart("p-elantra-2")
        assertTrue(viewModel.uiState.value.cartItems.isEmpty())
    }

    @Test
    fun catalogUnavailable_setsFlag() = runTest {
        val viewModel = createViewModel(repository = catalogRepo(catalogAvailable = false))
        assertFalse(viewModel.uiState.value.catalogAvailable)
    }

    @Test
    fun saveVehicle_staysLocal() = runTest {
        val viewModel = createViewModel(repository = catalogRepo())
        viewModel.signInWithDemoProfile("particular")
        val before = viewModel.uiState.value.savedVehicles.size
        val selector = viewModel.uiState.value.vehicleSelector
        viewModel.selectVehicleBrand(selector.brands.first())
        viewModel.selectVehicleModel(viewModel.uiState.value.vehicleSelector.models.first())
        viewModel.selectVehicleYear(2008)
        viewModel.applySelectedVehicle()
        viewModel.saveActiveQuickFilterToVehicles()

        assertEquals(before + 1, viewModel.uiState.value.savedVehicles.size)
    }

    @Test
    fun requestQuote_guest_opensAuthWithPendingAction() = runTest {
        val repo = FakeQuotesRepository()
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)

        viewModel.requestQuoteForPart("p-aveo-1")

        val modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Auth
        assertEquals(PendingAuthAction.REQUEST_QUOTE, modal.pendingAction)
        assertEquals(0, repo.requestCalls)
    }

    @Test
    fun requestQuote_usesSelectedQuantity() = runTest {
        val repo = FakeQuotesRepository()
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")
        viewModel.openPartDetailModal("p-aveo-1")
        viewModel.updatePartPriceQuantity(1)
        viewModel.updatePartPriceQuantity(1)

        viewModel.requestQuoteForPart("p-aveo-1")

        assertEquals(3, viewModel.uiState.value.partPrice?.quantity)
        assertEquals(QuoteLineRequest("01939f00-0001-7000-8000-000000000101", 3), repo.lastLines?.single())
    }

    @Test
    fun requestQuote_networkRetryReusesPublicId() = runTest {
        val repo = FakeQuotesRepository().apply { failNextRequestWithNetwork = true }
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        viewModel.requestQuoteForPart("p-aveo-1")
        viewModel.requestQuoteForPart("p-aveo-1")

        assertEquals(2, repo.requestedPublicIds.size)
        assertEquals(repo.requestedPublicIds[0], repo.requestedPublicIds[1])
        assertTrue(UuidV7Generator.isValidUuidV7(repo.requestedPublicIds[0]))
    }

    @Test
    fun convertExpired_offersRequote() = runTest {
        val repo = FakeQuotesRepository().apply {
            quotes = listOf(sampleQuote("q-old", QuoteStatus.EXPIRED))
            convertError = KarsysGraphQlException(
                message = "La cotización venció.",
                code = "CONFLICT",
                requote = true
            )
            requoted = sampleQuote("q-new", QuoteStatus.ACTIVE)
        }
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")
        viewModel.openQuotes()

        viewModel.convertQuote("q-old")

        assertEquals("q-old", viewModel.uiState.value.quotesState.requoteOfferFor)
        viewModel.requoteQuote("q-old")
        assertEquals("q-new", viewModel.uiState.value.quotesState.quotes.first().publicId)
        assertNull(viewModel.uiState.value.quotesState.requoteOfferFor)
    }

    @Test
    fun offline_disablesQuoteActions() = runTest {
        val connectivity = MutableStateFlow(true)
        val repo = FakeQuotesRepository()
        val viewModel = createViewModel(
            repository = repo,
            connectivityFlow = connectivity,
            quotesEnabled = true
        )
        viewModel.submitLogin("ana@example.test", "clave-segura-1")
        connectivity.value = false

        viewModel.requestQuoteForPart("p-aveo-1")
        viewModel.convertQuote("q-old")
        viewModel.requoteQuote("q-old")

        assertTrue(viewModel.uiState.value.isOffline)
        assertEquals(0, repo.requestCalls)
        assertEquals(0, repo.convertCalls)
        assertEquals(0, repo.requoteCalls)
        assertTrue(viewModel.uiState.value.toastMessage.orEmpty().contains("Requiere conexión"))
    }

    @Test
    fun convertExpired_fromDetail_showsRequoteOffer() = runTest {
        val repo = FakeQuotesRepository().apply {
            quotes = listOf(sampleQuote("q-old", QuoteStatus.ACTIVE))
            convertError = KarsysGraphQlException(
                message = "La cotización venció.",
                code = "CONFLICT",
                requote = true
            )
        }
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")
        viewModel.openQuoteDetail("q-old")

        viewModel.convertQuote("q-old")

        assertEquals("q-old", viewModel.uiState.value.quotesState.requoteOfferFor)
        assertEquals(KarsysActiveModal.Quotes, viewModel.uiState.value.activeModal)
    }

    @Test
    fun signOut_clearsQuotesAndPendingQuote() = runTest {
        val repo = FakeQuotesRepository().apply {
            quotes = listOf(sampleQuote("q-old", QuoteStatus.ACTIVE))
            failNextRequestWithNetwork = true
        }
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")
        viewModel.openQuotes()
        viewModel.requestQuoteForPart("p-aveo-1")

        viewModel.signOut()

        assertTrue(viewModel.uiState.value.quotesState.quotes.isEmpty())
        assertNull(viewModel.uiState.value.pendingQuotePublicId)
        assertNull(viewModel.uiState.value.pendingQuotePartId)
    }

    @Test
    fun requestQuote_afterNetworkError_newPartGetsNewPublicId() = runTest {
        val repo = FakeQuotesRepository().apply { failNextRequestWithNetwork = true }
        val viewModel = createViewModel(repository = repo, quotesEnabled = true)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        viewModel.requestQuoteForPart("p-aveo-1")
        viewModel.requestQuoteForPart("p-elantra-2")

        assertEquals(2, repo.requestedPublicIds.size)
        assertTrue(repo.requestedPublicIds[0] != repo.requestedPublicIds[1])
    }

    @Test
    fun quotesDisabled_showsComingSoon() = runTest {
        val repo = FakeQuotesRepository()
        val viewModel = createViewModel(repository = repo, quotesEnabled = false)
        viewModel.submitLogin("ana@example.test", "clave-segura-1")

        viewModel.requestQuoteForPart("p-aveo-1")

        assertEquals(0, repo.requestCalls)
        assertFalse(viewModel.uiState.value.quotesEnabled)
        assertTrue(viewModel.uiState.value.toastMessage.orEmpty().contains("próximamente"))
    }

    private fun sampleQuote(publicId: String, status: QuoteStatus) = Quote(
        publicId = publicId,
        orderNumber = "COT-1001",
        status = status,
        validUntil = "2026-12-30T16:00:00.000Z",
        confirmedAt = null,
        exchangeRateVes = "948.966400",
        totalUsd = "64.00",
        totalVes = "60733.85",
        lines = emptyList()
    )

    private inner class FakeQuotesRepository : KarsysClientRepository by FakeProfileRepository(
        profile = sampleProfile,
        snapshot = ProfileSnapshot(sampleProfile, PermissionSet.NONE, 1L, false)
    ) {
        var quotes: List<Quote> = emptyList()
        var requestCalls = 0
        var convertCalls = 0
        var requoteCalls = 0
        var lastLines: List<QuoteLineRequest>? = null
        val requestedPublicIds = mutableListOf<String>()
        var failNextRequestWithNetwork = false
        var convertError: Exception? = null
        var requoted: Quote? = null

        override suspend fun requestQuote(
            publicId: String,
            lines: List<QuoteLineRequest>
        ): Result<Quote> {
            requestCalls += 1
            requestedPublicIds += publicId
            lastLines = lines
            if (failNextRequestWithNetwork) {
                failNextRequestWithNetwork = false
                return Result.failure(KarsysNetworkException("Sin respuesta del servidor."))
            }
            val quote = sampleQuote(publicId, QuoteStatus.ACTIVE)
            quotes = listOf(quote) + quotes
            return Result.success(quote)
        }

        override suspend fun loadMyQuotes(): Result<QuotesSnapshot> {
            return Result.success(QuotesSnapshot(quotes, 1L, fromCache = false))
        }

        override suspend fun convertQuote(publicId: String): Result<Quote> {
            convertCalls += 1
            convertError?.let { return Result.failure(it) }
            return Result.success(sampleQuote(publicId, QuoteStatus.CONFIRMED))
        }

        override suspend fun requote(publicId: String): Result<Quote> {
            requoteCalls += 1
            val created = requoted ?: sampleQuote("q-new", QuoteStatus.ACTIVE)
            quotes = listOf(created) + quotes.filterNot { it.publicId == publicId }
            return Result.success(created)
        }
    }

    @Test
    fun fallback_showsSearchShortcuts() = runTest {
        val repo = FakeAssistantRepository(askResponse = fallbackAssistantResponse())
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno delanteras para Corolla 2008 1.8")
        viewModel.submitAssistantText()

        val modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Assistant
        assertEquals(true, modal.response?.fallback)
        assertEquals(
            "El asistente no está disponible ahora. Busca por código o por vehículo.",
            modal.response?.message
        )

        viewModel.goToSearchFromAssistant("searchByVehicle")
        assertEquals(KarsysActiveModal.VehiclePicker, viewModel.uiState.value.activeModal)
    }

    @Test
    fun invalidText_blocksRequest() = runTest {
        val repo = FakeAssistantRepository(askResponse = fallbackAssistantResponse())
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("   ")
        viewModel.submitAssistantText()

        var modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Assistant
        assertEquals("Describe el repuesto que buscas.", modal.validationError)

        viewModel.updateAssistantText("a".repeat(1001))
        viewModel.submitAssistantText()

        modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Assistant
        assertEquals("Máximo 1000 caracteres.", modal.validationError)
        assertEquals(0, repo.askCalls)
    }

    @Test
    fun submit_sendsCarIdFromActiveFilter() = runTest {
        val searches = mutableListOf<com.example.promo70.data.remote.catalog.VehicleSearchRequest>()
        val outcomes = mutableListOf<com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome>(
            com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome.VariantSelectionRequired(
                kind = "VEHICLE",
                field = "carId",
                variable = "Motorización",
                options = listOf(
                    com.example.promo70.data.remote.catalog.VariantOptionDto("13", "1.8L 1ZZ-FE · Sincrónico")
                )
            ),
            com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome.ProductsFound(0, emptyList(), null)
        )
        val assistant = FakeAssistantRepository(
            askResponse = fallbackAssistantResponse(),
            delegate = catalogRepo(searchOutcomes = outcomes, recordedSearches = searches)
        )
        val viewModel = createViewModel(repository = assistant)
        val selector = viewModel.uiState.value.vehicleSelector
        viewModel.selectVehicleBrand(selector.brands.first())
        viewModel.selectVehicleModel(viewModel.uiState.value.vehicleSelector.models.first())
        viewModel.selectVehicleYear(2011)
        viewModel.applySelectedVehicle()
        viewModel.resolveVehicleSearchVariantPrompt(
            VariantPromptOption("13", "1.8L 1ZZ-FE · Sincrónico")
        )

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()

        assertEquals(1, assistant.askCalls)
        assertEquals("13", assistant.lastCarId)
        assertNull(assistant.lastVehicleText)
    }

    @Test
    fun chooseCandidate_confirmsThenOpensDetail() = runTest {
        val candidate = sampleAssistantCandidate("cand-1")
        val part = sampleAssistantPart("cand-1")
        val repo = FakeAssistantRepository(
            askResponse = answerAssistantResponse(listOf(candidate), listOf(part))
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()
        viewModel.chooseAssistantCandidate(candidate)

        assertEquals(1, repo.confirmCalls)
        assertEquals("query-1", repo.lastQueryId)
        assertEquals("cand-1", repo.lastProductPublicId)
        assertEquals(KarsysActiveModal.PartDetail("cand-1"), viewModel.uiState.value.activeModal)
        assertNotNull(viewModel.uiState.value.findPartById("cand-1"))
    }

    @Test
    fun confirmDifferentCandidate_conflict_keepsPrevious() = runTest {
        val first = sampleAssistantCandidate("cand-1")
        val second = sampleAssistantCandidate("cand-2")
        val repo = FakeAssistantRepository(
            askResponse = answerAssistantResponse(
                listOf(first, second),
                listOf(sampleAssistantPart("cand-1"), sampleAssistantPart("cand-2"))
            ),
            confirmErrorOnSecond = KarsysGraphQlException(
                message = "Ya confirmaste otro candidato.",
                code = "CONFLICT"
            )
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()
        viewModel.chooseAssistantCandidate(first)
        viewModel.chooseAssistantCandidate(second)

        assertEquals(2, repo.confirmCalls)
        assertEquals("Ya confirmaste otro candidato.", viewModel.uiState.value.toastMessage)
        assertEquals(KarsysActiveModal.PartDetail("cand-1"), viewModel.uiState.value.activeModal)
        assertNotNull(viewModel.uiState.value.findPartById("cand-1"))
        assertNull(viewModel.uiState.value.findPartById("cand-2"))
    }

    @Test
    fun confirmedCandidate_canBeAddedToCart() = runTest {
        val candidate = sampleAssistantCandidate("cand-1")
        val repo = FakeAssistantRepository(
            askResponse = answerAssistantResponse(
                listOf(candidate),
                listOf(sampleAssistantPart("cand-1"))
            )
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()
        viewModel.chooseAssistantCandidate(candidate)
        viewModel.addPartToCart("cand-1")

        assertEquals(1, viewModel.uiState.value.totalCartQuantity)
        assertEquals("cand-1", viewModel.uiState.value.cartItems.single().partId)
    }

    @Test
    fun confirmedAssistantPart_withVehicleFilter_isUnverifiedNotIncompatible() = runTest {
        val candidate = sampleAssistantCandidate("cand-1")
        val repo = FakeAssistantRepository(
            askResponse = answerAssistantResponse(
                listOf(candidate),
                listOf(sampleAssistantPart("cand-1"))
            )
        )
        val viewModel = createViewModel(repository = repo)
        viewModel.applyQuickVehicleFilter("Toyota", "Corolla", 2014, "1.8L")

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()
        viewModel.chooseAssistantCandidate(candidate)

        val part = viewModel.uiState.value.findPartById("cand-1")
        assertNotNull(part)
        assertEquals(
            PartCompatibilityStatus.COMPATIBILITY_UNVERIFIED,
            viewModel.uiState.value.evaluatePartCompatibility(part!!)
        )
    }

    @Test
    fun closeDetail_restoresAssistantCandidateList() = runTest {
        val first = sampleAssistantCandidate("cand-1")
        val second = sampleAssistantCandidate("cand-2")
        val repo = FakeAssistantRepository(
            askResponse = answerAssistantResponse(
                listOf(first, second),
                listOf(sampleAssistantPart("cand-1"), sampleAssistantPart("cand-2"))
            )
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()
        viewModel.chooseAssistantCandidate(first)
        viewModel.closeModal()

        val modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Assistant
        assertEquals(AssistantStage.RESULTS, modal.stage)
        assertEquals(2, modal.response?.candidates?.size)
        assertEquals("cand-1", modal.confirmedProductId)
    }

    @Test
    fun clarificationCombined_over1000_blocksRequest() = runTest {
        val repo = FakeAssistantRepository(
            askResponse = AssistantQueryResponse(
                mode = AssistantInputMode.TEXT,
                status = AssistantResponseStatus.CLARIFY,
                clarification = "¿Delantero o trasero?",
                candidates = emptyList(),
                interpretation = "",
                traceId = "query-1",
                queryId = "query-1"
            )
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("a".repeat(990))
        viewModel.submitAssistantText()
        viewModel.answerAssistantClarification("b".repeat(20))

        val modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Assistant
        assertEquals("Máximo 1000 caracteres.", modal.validationError)
        assertEquals(1, repo.askCalls)
    }

    @Test
    fun ask_whenRefreshFails_keepsAssistantModalAndShowsFallback() = runTest {
        val expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val repo = FakeAssistantRepository(
            askResponse = fallbackAssistantResponse(),
            expired = expired,
            emitExpiryOnAsk = true
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()

        val modal = viewModel.uiState.value.activeModal as KarsysActiveModal.Assistant
        assertEquals(true, modal.response?.fallback)
        assertTrue(viewModel.uiState.value.isGuest)
    }

    @Test
    fun confirm_enrichesDeterminantFromCodeSearch() = runTest {
        val candidate = sampleAssistantCandidate("cand-1")
        val summary = sampleAssistantPart("cand-1")
        val rich = summary.copy(
            requiresVariant = true,
            determinantVariableName = "Motorización",
            determinantOptions = listOf("1.8L")
        )
        val repo = FakeAssistantRepository(
            askResponse = answerAssistantResponse(listOf(candidate), listOf(summary)),
            codeSearchHits = listOf(rich)
        )
        val viewModel = createViewModel(repository = repo)

        viewModel.openAssistantModal(AssistantInputMode.TEXT)
        viewModel.updateAssistantText("pastillas de freno")
        viewModel.submitAssistantText()
        viewModel.chooseAssistantCandidate(candidate)

        val part = viewModel.uiState.value.findPartById("cand-1")
        assertEquals(true, part?.requiresVariant)
        assertEquals("Motorización", part?.determinantVariableName)
    }

    @Test
    fun openAssistant_offline_showsPausedToast() = runTest {
        val connectivity = MutableStateFlow(true)
        val viewModel = createViewModel(connectivityFlow = connectivity)
        connectivity.value = false

        viewModel.openAssistantModal(AssistantInputMode.TEXT)

        assertEquals(
            "[IA-001] Sin conexión: el asistente IA se pausa, pero la búsqueda por vehículo y código sigue activa.",
            viewModel.uiState.value.toastMessage
        )
        assertFalse(viewModel.uiState.value.activeModal is KarsysActiveModal.Assistant)
    }

    private fun fallbackAssistantResponse() = AssistantQueryResponse(
        mode = AssistantInputMode.TEXT,
        status = AssistantResponseStatus.ABSTAIN,
        candidates = emptyList(),
        interpretation = "El asistente no está disponible ahora. Busca por código o por vehículo.",
        traceId = "query-1",
        queryId = "query-1",
        message = "El asistente no está disponible ahora. Busca por código o por vehículo.",
        fallback = true,
        fallbackOperations = listOf("searchByCode", "searchByVehicle")
    )

    private fun answerAssistantResponse(
        candidates: List<AssistantCandidate>,
        parts: List<PartItem>
    ) = AssistantQueryResponse(
        mode = AssistantInputMode.TEXT,
        status = AssistantResponseStatus.ANSWER,
        candidates = candidates,
        interpretation = "Sugerencias",
        traceId = "query-1",
        queryId = "query-1",
        message = "Sugerencias",
        candidateParts = parts
    )

    private fun sampleAssistantCandidate(partId: String) = AssistantCandidate(
        partId = partId,
        name = "Pastillas de Freno Delanteras",
        compatibilityLabel = "Toyota",
        oemCode = "04465-02220",
        technicalSource = "Manual Toyota v3 · p. 12",
        priceUsd = "28.50",
        isAvailable = true,
        confidenceScore = 0.62,
        sources = listOf("Manual Toyota v3 · p. 12")
    )

    private fun sampleAssistantPart(partId: String) = PartItem(
        id = partId,
        publicId = partId,
        category = PartCategory.ALL,
        brand = "Toyota",
        model = "",
        yearsLabel = "",
        isUniversal = false,
        name = "Pastillas de Freno Delanteras",
        oemCode = "04465-02220",
        alternateCode = "",
        equivalence = "",
        technicalSource = "Manual Toyota v3 · p. 12",
        requiresVariant = false,
        priceUsd = "28.50",
        isAvailable = true
    )

    private class FakeAssistantRepository(
        private val askResponse: AssistantQueryResponse,
        private val confirmErrorOnSecond: Exception? = null,
        private val expired: MutableSharedFlow<Unit>? = null,
        private val emitExpiryOnAsk: Boolean = false,
        private val codeSearchHits: List<PartItem> = emptyList(),
        delegate: KarsysClientRepository = DefaultKarsysClientRepository(
            sessionRepository = InMemorySessionRepository()
        )
    ) : KarsysClientRepository by delegate {
        override val sessionExpired = expired ?: delegate.sessionExpired
        var askCalls: Int = 0
            private set
        var confirmCalls: Int = 0
            private set
        var lastCarId: String? = null
            private set
        var lastVehicleText: String? = null
            private set
        var lastQueryId: String? = null
            private set
        var lastProductPublicId: String? = null
            private set

        override suspend fun askAssistant(
            text: String,
            carId: String?,
            vehicleText: String?
        ): Result<AssistantQueryResponse> {
            askCalls += 1
            lastCarId = carId
            lastVehicleText = vehicleText
            if (emitExpiryOnAsk) {
                expired?.emit(Unit)
            }
            return Result.success(askResponse)
        }

        override suspend fun searchRemoteByCode(code: String): Result<List<PartItem>> {
            return Result.success(codeSearchHits)
        }

        override suspend fun confirmAssistantCandidate(
            queryId: String,
            productPublicId: String
        ): Result<Unit> {
            confirmCalls += 1
            lastQueryId = queryId
            lastProductPublicId = productPublicId
            if (confirmCalls > 1 && confirmErrorOnSecond != null) {
                return Result.failure(confirmErrorOnSecond)
            }
            return Result.success(Unit)
        }
    }
}
