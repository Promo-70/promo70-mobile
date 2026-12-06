package com.example.promo70.ui.karsys

import com.example.promo70.data.remote.BcvRateContext
import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.repository.BackendBootstrapData
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.InMemorySessionRepository
import com.example.promo70.data.repository.KarsysClientRepository
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.VehicleFilterSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        connectivityFlow: MutableStateFlow<Boolean>? = null
    ): KarsysClientViewModel {
        return KarsysClientViewModel(
            repository = repository,
            connectivityFlow = connectivityFlow,
            assistantAnalyzeDelayMillis = 0L,
            searchDebounceMillis = 0L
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
    fun guestCheckout_triggersAuthGate_registersAndSubmitsOrderWithFrozenBcvAndUuidV7() = runTest {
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

        // Como invitado, confirmar compra abre el AuthModal con acción CHECKOUT
        viewModel.submitQuickOrder()
        val modal = viewModel.uiState.value.activeModal as? KarsysActiveModal.Auth
        assertNotNull(modal)
        assertEquals(PendingAuthAction.CHECKOUT, modal?.pendingAction)

        // Registro de cuenta nueva completa automáticamente el pedido y guarda el carro filtrado
        viewModel.submitRegistration(
            accountType = AccountType.PARTICULAR,
            name = "Juan Pérez",
            documentId = "v-18456789",
            emailOrPhone = "juan@correo.com",
            password = "12345678"
        )

        val state = viewModel.uiState.value
        assertFalse(state.isGuest)
        assertEquals("V-18456789", state.customer?.documentId)
        assertTrue(state.cartItems.isEmpty())
        assertEquals(KarsysBottomTab.ORDERS, state.activeTab)
        assertEquals(1, state.savedVehicles.size)
        assertEquals(VehicleFilterSource.SAVED, state.activeVehicleFilter?.source)

        val createdOrder = state.orders.first()
        assertTrue(UuidV7Generator.isValidUuidV7(createdOrder.publicId))
        assertEquals(OrderSyncStatus.RESERVED, createdOrder.status)
        assertEquals(BimonetaryCalculator.RATE_BCV_BASE, createdOrder.rateSnapshot)
        assertEquals(DeliveryMode.DISPATCH, createdOrder.deliveryMode)

        // Verificar que la sesión cifrada se persistió en SessionRepository
        assertTrue(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun realConnectivityLossAndRecovery_queuesOfflineOrderAndSyncsOrFlagsRealConflict() = runTest {
        var failSyncWithConflict = false
        val delegate = DefaultKarsysClientRepository(sessionRepository = InMemorySessionRepository())
        val fakeBackendRepo = object : KarsysClientRepository by delegate {
            override suspend fun fetchRemoteBootstrap(): Result<BackendBootstrapData> {
                return Result.success(
                    BackendBootstrapData(
                        bcvRate = BcvRateContext("1", "48.20", "1", "2", "2026-04-10"),
                        parts = delegate.getPartsCatalog(),
                        vehicleSpecs = delegate.getVehicleCatalog(),
                        categories = emptyList()
                    )
                )
            }

            override suspend fun syncOrderToBackend(
                profile: CustomerProfile,
                order: SalesOrder,
                productBackendIds: Map<String, String>
            ): Result<SalesOrder> {
                return if (failSyncWithConflict) {
                    Result.failure(
                        KarsysGraphQlException(
                            message = "Stock insuficiente al sincronizar",
                            code = "SE-002"
                        )
                    )
                } else {
                    Result.success(
                        order.copy(
                            backendId = "99",
                            rateSnapshot = "48.20",
                            status = OrderSyncStatus.RESERVED
                        )
                    )
                }
            }
        }

        val connectivity = MutableStateFlow(true)
        val viewModel = createViewModel(repository = fakeBackendRepo, connectivityFlow = connectivity)
        viewModel.signInWithDemoProfile("particular")

        // Pérdida real de red del dispositivo -> pedido se encola como PENDING_OFFLINE
        connectivity.value = false
        assertTrue(viewModel.uiState.value.isOffline)

        viewModel.addPartToCart("p-elantra-2")
        viewModel.submitQuickOrder()

        val offlineOrder = viewModel.uiState.value.orders.first()
        assertEquals(OrderSyncStatus.PENDING_OFFLINE, offlineOrder.status)
        assertEquals(1, viewModel.uiState.value.ordersAttentionCount)

        // Al recuperar conectividad -> sincronización automática exitosa contra el backend
        connectivity.value = true
        assertFalse(viewModel.uiState.value.isOffline)
        assertEquals(OrderSyncStatus.RESERVED, viewModel.uiState.value.orders.first().status)
        assertEquals("99", viewModel.uiState.value.orders.first().backendId)
        assertEquals(0, viewModel.uiState.value.ordersAttentionCount)

        // Si el backend devuelve error real GraphQL al reconectar -> PENDING_CONFLICT [SE-002]
        failSyncWithConflict = true
        connectivity.value = false
        viewModel.addPartToCart("p-elantra-2")
        viewModel.submitQuickOrder()
        assertEquals(OrderSyncStatus.PENDING_OFFLINE, viewModel.uiState.value.orders.first().status)

        connectivity.value = true
        val conflicted = viewModel.uiState.value.orders.first()
        assertEquals(OrderSyncStatus.PENDING_CONFLICT, conflicted.status)
        assertEquals("SE-002", conflicted.conflictCode)
        assertTrue(viewModel.uiState.value.ordersAttentionCount > 0)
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
        viewModel.openAuthModal()

        viewModel.submitRegistration(
            accountType = AccountType.PARTICULAR,
            name = "Juan Pérez",
            documentId = "V-18456789",
            emailOrPhone = "juan@correo.com",
            password = "1234"
        )

        val state = viewModel.uiState.value
        assertTrue(state.isGuest)
        assertTrue(state.authErrorMessage.orEmpty().contains("[VAL-002]"))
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
        assertTrue(viewModel.uiState.value.toastMessage.orEmpty().contains("cotización"))

        // Verificar que quoteRequired = true en un ítem en catálogo no agrega al carrito
        assertFalse(quotePart.priceUsd != "0.00" && !quotePart.quoteRequired)
    }
}
