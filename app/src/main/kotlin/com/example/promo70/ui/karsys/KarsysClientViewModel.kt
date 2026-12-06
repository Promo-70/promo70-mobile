package com.example.promo70.ui.karsys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.KarsysClientRepository
import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.data.repository.PersistedCustomerWorkspace
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.DomainErrorCode
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.AccountType
import com.example.promo70.model.ActiveVehicleFilter
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.CartItem
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.NetworkSimulationMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleFilterSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel principal de la experiencia móvil de clientes Karsys Motriz (MVVM + UDF).
 *
 * Implementa las reglas de negocio inquebrantables del Manual de Software v1.1:
 * - Economía bimonetaria exacta y congelamiento de tasa BCV al confirmar/reservar (RN-04, RN-05).
 * - Exigencia de variable técnica determinante cuando aplica (RN-01, RN-02, RN-03).
 * - Encolamiento local offline con `UUIDv7` (`Idempotency-Key`, RNF-01) y conciliación
 *   ante conflictos `PENDING_CONFLICT` (`SE-002`, RN-17, RNF-04).
 * - Persistencia segura de sesión en Jetpack DataStore cifrado con Android Keystore.
 */
class KarsysClientViewModel(
    private val repository: KarsysClientRepository = DefaultKarsysClientRepository(),
    private val syncDelayMillis: Long = DEFAULT_SYNC_DELAY_MILLIS,
    private val assistantAnalyzeDelayMillis: Long = DEFAULT_ASSISTANT_ANALYZE_MILLIS
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        KarsysClientUiState(partsCatalog = repository.getPartsCatalog())
    )
    val uiState: StateFlow<KarsysClientUiState> = _uiState.asStateFlow()

    init {
        restoreSessionIfAvailable()
    }

    private fun restoreSessionIfAvailable() {
        viewModelScope.launch {
            val existingSession = repository.sessionFlow.first()
            if (existingSession.isAuthenticated) {
                val restored = repository.restoreAuthenticatedWorkspace(existingSession)
                if (restored != null) {
                    val (profile, workspace) = restored
                    _uiState.update {
                        it.copy(
                            customer = profile,
                            savedVehicles = workspace.vehicles,
                            repeatHistory = workspace.repeatHistory,
                            orders = workspace.orders
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: KarsysBottomTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearSearchQuery() {
        _uiState.update { it.copy(searchQuery = "") }
    }

    fun selectCategory(category: PartCategory) {
        _uiState.update { it.copy(activeCategory = category) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun closeModal() {
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.None,
                authErrorMessage = null,
                addVehicleVariantError = null
            )
        }
    }

    // =========================================================================
    // Simulación de Conectividad y Sincronización Idempotente (RN-17, RNF-04)
    // =========================================================================

    fun simulateNetwork(mode: NetworkSimulationMode) {
        if (mode == NetworkSimulationMode.OFFLINE) {
            _uiState.update {
                it.copy(
                    networkMode = NetworkSimulationMode.OFFLINE,
                    currentBcvRate = BimonetaryCalculator.RATE_BCV_BASE,
                    toastMessage = "Modo sin conexión activado"
                )
            }
            return
        }

        viewModelScope.launch {
            val currentState = _uiState.value
            val hasOrdersToSync = !currentState.isGuest && currentState.orders.any { order ->
                order.status == OrderSyncStatus.PENDING_OFFLINE ||
                    order.status == OrderSyncStatus.PENDING_CONFLICT ||
                    (mode == NetworkSimulationMode.ONLINE_CONFLICT && order.status == OrderSyncStatus.RESERVED)
            }

            if (hasOrdersToSync && syncDelayMillis > 0L) {
                _uiState.update { it.copy(isSyncingOrders = true) }
                delay(syncDelayMillis)
            }

            when (mode) {
                NetworkSimulationMode.ONLINE_OK -> reconcileOnlineOk()
                NetworkSimulationMode.ONLINE_CONFLICT -> reconcileOnlineConflict()
                NetworkSimulationMode.OFFLINE -> Unit
            }
        }
    }

    private suspend fun reconcileOnlineOk() {
        var syncedCount = 0
        _uiState.update { state ->
            val updatedOrders = if (state.isGuest) {
                state.orders
            } else {
                state.orders.map { order ->
                    if (order.status == OrderSyncStatus.PENDING_OFFLINE ||
                        order.status == OrderSyncStatus.PENDING_CONFLICT
                    ) {
                        syncedCount += 1
                        order.copy(
                            status = OrderSyncStatus.RESERVED,
                            rateSnapshot = BimonetaryCalculator.RATE_BCV_BASE,
                            conflictCode = "",
                            conflictReason = ""
                        )
                    } else {
                        order
                    }
                }
            }
            state.copy(
                networkMode = NetworkSimulationMode.ONLINE_OK,
                isSyncingOrders = false,
                currentBcvRate = BimonetaryCalculator.RATE_BCV_BASE,
                orders = updatedOrders,
                activeTab = if (syncedCount > 0) KarsysBottomTab.ORDERS else state.activeTab,
                toastMessage = if (syncedCount > 0) {
                    "$syncedCount pedido(s) sincronizado(s)"
                } else {
                    "En línea · Conexión activa"
                }
            )
        }
        persistCurrentCustomerWorkspace()
    }

    private suspend fun reconcileOnlineConflict() {
        var affectedCount = 0
        val conflictError = DomainErrorCode.SYNC_STOCK_OR_RATE_CONFLICT
        _uiState.update { state ->
            val updatedOrders = if (state.isGuest) {
                state.orders
            } else {
                state.orders.map { order ->
                    if (order.status == OrderSyncStatus.PENDING_OFFLINE ||
                        order.status == OrderSyncStatus.RESERVED
                    ) {
                        affectedCount += 1
                        order.copy(
                            status = OrderSyncStatus.PENDING_CONFLICT,
                            conflictCode = conflictError.code,
                            conflictReason = conflictError.defaultMessage
                        )
                    } else {
                        order
                    }
                }
            }
            state.copy(
                networkMode = NetworkSimulationMode.ONLINE_CONFLICT,
                isSyncingOrders = false,
                currentBcvRate = BimonetaryCalculator.RATE_BCV_CONFLICT,
                orders = updatedOrders,
                activeTab = if (affectedCount > 0) KarsysBottomTab.ORDERS else state.activeTab,
                toastMessage = if (affectedCount > 0) {
                    "[${conflictError.code}] Conflicto detectado al sincronizar pedido"
                } else {
                    "Tasa BCV actualizada a 48,20 Bs/$"
                }
            )
        }
        persistCurrentCustomerWorkspace()
    }

    // =========================================================================
    // Filtrado Vehicular y Gestión de "Mis Vehículos" (RN-01)
    // =========================================================================

    fun openVehiclePickerModal() {
        _uiState.update { it.copy(activeModal = KarsysActiveModal.VehiclePicker) }
    }

    fun applyQuickVehicleFilter(
        brand: String,
        model: String,
        year: Int,
        variantValue: String
    ) {
        val spec = KarsysSyntheticCatalog.findVehicleSpec(brand, model)
        val filter = ActiveVehicleFilter(
            source = VehicleFilterSource.QUICK,
            brand = brand,
            model = model,
            year = year,
            variantName = spec?.variantName,
            variantValue = if (spec?.variantName != null) variantValue else ""
        )
        _uiState.update {
            it.copy(
                activeVehicleFilter = filter,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Filtrando para $brand $model $year"
            )
        }
    }

    fun selectSavedVehicleFilter(vehiclePublicId: String) {
        val saved = _uiState.value.savedVehicles.firstOrNull { it.publicId == vehiclePublicId } ?: return
        val filter = ActiveVehicleFilter(
            id = saved.publicId,
            source = VehicleFilterSource.SAVED,
            brand = saved.brand,
            model = saved.model,
            year = saved.year,
            variantName = saved.variantName,
            variantValue = saved.variantValue,
            alias = saved.alias,
            plate = saved.plate
        )
        _uiState.update {
            it.copy(
                activeVehicleFilter = filter,
                activeTab = KarsysBottomTab.CATALOG,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Filtrando por ${saved.brand} ${saved.model} ${saved.year}"
            )
        }
    }

    fun clearVehicleFilter() {
        _uiState.update {
            it.copy(
                activeVehicleFilter = null,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Mostrando todos los productos"
            )
        }
    }

    fun saveActiveQuickFilterToVehicles() {
        val current = _uiState.value
        val filter = current.activeVehicleFilter ?: return
        if (current.isGuest) {
            openAuthModal(
                pendingAction = PendingAuthAction.SAVE_FILTER_VEHICLE,
                initialTab = AuthSheetTab.LOGIN
            )
            return
        }

        viewModelScope.launch {
            val newVehicle = SavedVehicle(
                publicId = UuidV7Generator.generate(),
                brand = filter.brand,
                model = filter.model,
                year = filter.year,
                variantName = filter.variantName,
                variantValue = filter.variantValue,
                alias = "",
                plate = ""
            )
            _uiState.update { state ->
                val updatedVehicles = listOf(newVehicle) + state.savedVehicles
                state.copy(
                    savedVehicles = updatedVehicles,
                    activeVehicleFilter = ActiveVehicleFilter(
                        id = newVehicle.publicId,
                        source = VehicleFilterSource.SAVED,
                        brand = newVehicle.brand,
                        model = newVehicle.model,
                        year = newVehicle.year,
                        variantName = newVehicle.variantName,
                        variantValue = newVehicle.variantValue
                    ),
                    toastMessage = "${newVehicle.brand} ${newVehicle.model} guardado en Mis Vehículos"
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    fun openAddVehicleModal() {
        if (_uiState.value.isGuest) {
            openAuthModal(
                pendingAction = PendingAuthAction.ADD_NEW_VEHICLE,
                initialTab = AuthSheetTab.LOGIN
            )
            return
        }
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.AddVehicle,
                addVehicleVariantError = null
            )
        }
    }

    fun saveNewVehicle(
        brand: String,
        model: String,
        year: Int,
        variantValue: String,
        alias: String,
        plate: String
    ) {
        val spec = KarsysSyntheticCatalog.findVehicleSpec(brand, model) ?: return
        if (spec.variantName != null && variantValue.isBlank()) {
            _uiState.update {
                it.copy(
                    addVehicleVariantError = DomainErrorCode.DETERMINANT_VARIANT_REQUIRED.formatWithDetail(
                        "Selecciona ${spec.variantName} para guardar este vehículo."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            val saved = SavedVehicle(
                publicId = UuidV7Generator.generate(),
                brand = brand,
                model = model,
                year = year,
                variantName = spec.variantName,
                variantValue = if (spec.variantName != null) variantValue else "",
                alias = alias.trim(),
                plate = plate.trim().uppercase()
            )
            _uiState.update { state ->
                state.copy(
                    savedVehicles = listOf(saved) + state.savedVehicles,
                    activeVehicleFilter = ActiveVehicleFilter(
                        id = saved.publicId,
                        source = VehicleFilterSource.SAVED,
                        brand = saved.brand,
                        model = saved.model,
                        year = saved.year,
                        variantName = saved.variantName,
                        variantValue = saved.variantValue,
                        alias = saved.alias,
                        plate = saved.plate
                    ),
                    activeModal = KarsysActiveModal.None,
                    addVehicleVariantError = null,
                    toastMessage = "$brand $model $year guardado en Mis Vehículos"
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    fun clearAddVehicleVariantError() {
        _uiState.update { it.copy(addVehicleVariantError = null) }
    }

    fun deleteSavedVehicle(vehiclePublicId: String) {
        viewModelScope.launch {
            _uiState.update { state ->
                val remaining = state.savedVehicles.filterNot { it.publicId == vehiclePublicId }
                val updatedFilter = if (state.activeVehicleFilter?.id == vehiclePublicId) {
                    null
                } else {
                    state.activeVehicleFilter
                }
                state.copy(
                    savedVehicles = remaining,
                    activeVehicleFilter = updatedFilter,
                    toastMessage = "Eliminado de Mis Vehículos"
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    fun confirmInlinePartVariant(partId: String, variantValue: String) {
        if (variantValue.isBlank()) return
        val part = _uiState.value.partsCatalog.firstOrNull { it.id == partId } ?: return

        viewModelScope.launch {
            _uiState.update { state ->
                val updatedInline = state.inlinePartVariants + (partId to variantValue)
                val currentFilter = state.activeVehicleFilter
                val matchesActiveFilter = currentFilter != null &&
                    currentFilter.brand == part.brand &&
                    currentFilter.model == part.model

                val updatedFilter = if (matchesActiveFilter) {
                    currentFilter.copy(variantValue = variantValue)
                } else {
                    currentFilter
                }

                val updatedSaved = if (matchesActiveFilter &&
                    currentFilter.source == VehicleFilterSource.SAVED &&
                    currentFilter.id != null
                ) {
                    state.savedVehicles.map { veh ->
                        if (veh.publicId == currentFilter.id) {
                            veh.copy(variantValue = variantValue)
                        } else {
                            veh
                        }
                    }
                } else {
                    state.savedVehicles
                }

                state.copy(
                    inlinePartVariants = updatedInline,
                    activeVehicleFilter = updatedFilter,
                    savedVehicles = updatedSaved,
                    toastMessage = "Variante confirmada: $variantValue"
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    // =========================================================================
    // Carrito, Recompra Rápida y Confirmación de Pedidos (RN-04, RN-05, RNF-01)
    // =========================================================================

    fun addPartToCart(partId: String) {
        val state = _uiState.value
        val part = state.partsCatalog.firstOrNull { it.id == partId } ?: return
        if (!part.isAvailable) return

        val spec = if (!part.isUniversal) {
            KarsysSyntheticCatalog.findVehicleSpec(part.brand, part.model)
        } else {
            null
        }
        val chosenVariant = state.resolvedVariantForPart(part)
        if (part.requiresVariant && spec?.variantName != null && chosenVariant.isBlank()) {
            _uiState.update {
                it.copy(
                    toastMessage = DomainErrorCode.DETERMINANT_VARIANT_REQUIRED.formatWithDetail(
                        "Elige ${spec.variantName} antes de agregar."
                    )
                )
            }
            return
        }

        _uiState.update { current ->
            val existingIndex = current.cartItems.indexOfFirst {
                it.partId == part.id && it.variantLabel == chosenVariant
            }
            val updatedItems = if (existingIndex >= 0) {
                current.cartItems.mapIndexed { idx, item ->
                    if (idx == existingIndex) item.copy(quantity = item.quantity + 1) else item
                }
            } else {
                current.cartItems + CartItem(
                    partId = part.id,
                    name = part.name,
                    oemCode = part.oemCode,
                    compatibilityLabel = if (part.isUniversal) {
                        "Universal"
                    } else {
                        "${part.brand} ${part.model}"
                    },
                    variantLabel = chosenVariant,
                    unitPriceUsd = part.priceUsd,
                    quantity = 1
                )
            }

            val contextLabel = current.activeVehicleFilter?.fullReferenceLabel
                ?: KarsysClientUiState.DEFAULT_CART_CONTEXT

            current.copy(
                cartItems = updatedItems,
                cartContextLabel = contextLabel,
                toastMessage = "Agregado: ${part.name}"
            )
        }
    }

    fun updateCartItemQuantity(index: Int, delta: Int) {
        _uiState.update { current ->
            if (index !in current.cartItems.indices) return@update current
            val target = current.cartItems[index]
            val newQty = target.quantity + delta
            val updatedList = if (newQty <= 0) {
                current.cartItems.filterIndexed { idx, _ -> idx != index }
            } else {
                current.cartItems.mapIndexed { idx, item ->
                    if (idx == index) item.copy(quantity = newQty) else item
                }
            }
            val nextModal = if (updatedList.isEmpty() && current.activeModal is KarsysActiveModal.QuickOrder) {
                KarsysActiveModal.None
            } else {
                current.activeModal
            }
            current.copy(
                cartItems = updatedList,
                activeModal = nextModal
            )
        }
    }

    fun openQuickOrderModal() {
        if (_uiState.value.cartItems.isEmpty()) return
        _uiState.update { it.copy(activeModal = KarsysActiveModal.QuickOrder) }
    }

    fun selectDeliveryMode(mode: DeliveryMode) {
        _uiState.update { it.copy(selectedDeliveryMode = mode) }
    }

    fun submitQuickOrder() {
        val current = _uiState.value
        if (current.cartItems.isEmpty()) return
        if (current.isGuest) {
            openAuthModal(
                pendingAction = PendingAuthAction.CHECKOUT,
                initialTab = AuthSheetTab.LOGIN
            )
            return
        }
        viewModelScope.launch {
            executeOrderSubmissionInternal()
        }
    }

    fun repeatPreviousPurchase(repeatRecordId: String) {
        val record = _uiState.value.repeatHistory.firstOrNull { it.id == repeatRecordId } ?: return
        _uiState.update {
            it.copy(
                cartItems = record.items.map { item ->
                    item.copy(
                        compatibilityLabel = item.compatibilityLabel.ifBlank { "Historial" }
                    )
                },
                cartContextLabel = record.vehicleLabel,
                activeModal = KarsysActiveModal.QuickOrder
            )
        }
    }

    private suspend fun executeOrderSubmissionInternal() {
        val current = _uiState.value
        if (current.cartItems.isEmpty() || current.customer == null) return

        val nextSeq = (current.orders.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
        val orderLabel = "Pedido #%02d".format(Locale.US, nextSeq)
        val timeFormatter = SimpleDateFormat("HH:mm", Locale.US)
        val createdAt = "Hoy, ${timeFormatter.format(Date())}"
        val itemsSummary = current.cartItems.joinToString(" + ") { "${it.name} (×${it.quantity})" }
        val totalUsd = current.totalCartUsd
        val isOffline = current.isOffline

        val newOrder = SalesOrder(
            sequenceNumber = nextSeq,
            publicId = UuidV7Generator.generate(),
            label = orderLabel,
            createdAtLabel = createdAt,
            vehicleReference = current.cartContextLabel,
            deliveryMode = current.selectedDeliveryMode,
            itemsSummary = itemsSummary,
            totalUsd = totalUsd,
            rateSnapshot = current.currentBcvRate,
            status = if (isOffline) OrderSyncStatus.PENDING_OFFLINE else OrderSyncStatus.RESERVED
        )

        val newRepeat = RepeatPurchaseRecord(
            id = "rep-${UuidV7Generator.generate().take(8)}",
            dateLabel = "Hoy",
            vehicleLabel = current.cartContextLabel,
            items = current.cartItems
        )

        _uiState.update { state ->
            state.copy(
                orders = listOf(newOrder) + state.orders,
                repeatHistory = listOf(newRepeat) + state.repeatHistory,
                cartItems = emptyList(),
                activeModal = KarsysActiveModal.None,
                activeTab = KarsysBottomTab.ORDERS,
                toastMessage = if (isOffline) {
                    "$orderLabel guardado como pendiente"
                } else {
                    "¡Compra confirmada! $orderLabel reservado"
                }
            )
        }
        persistCurrentCustomerWorkspace()
    }

    fun openCancelOrderModal(sequenceNumber: Int) {
        _uiState.update {
            it.copy(activeModal = KarsysActiveModal.CancelOrder(sequenceNumber))
        }
    }

    fun confirmOrderCancellation(sequenceNumber: Int, reason: String) {
        viewModelScope.launch {
            _uiState.update { state ->
                val updated = state.orders.map { order ->
                    if (order.sequenceNumber == sequenceNumber) {
                        order.copy(
                            status = OrderSyncStatus.CANCELLED,
                            cancelReason = reason.trim()
                        )
                    } else {
                        order
                    }
                }
                state.copy(
                    orders = updated,
                    activeModal = KarsysActiveModal.None,
                    toastMessage = "Pedido cancelado"
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    // =========================================================================
    // Autenticación y Sesión Cifrada en Jetpack DataStore
    // =========================================================================

    fun onHeaderAccountClick() {
        if (_uiState.value.isGuest) {
            openAuthModal(pendingAction = null, initialTab = AuthSheetTab.LOGIN)
        } else {
            _uiState.update { it.copy(activeModal = KarsysActiveModal.AccountProfile) }
        }
    }

    fun openAuthModal(
        pendingAction: PendingAuthAction? = null,
        initialTab: AuthSheetTab = AuthSheetTab.LOGIN
    ) {
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.Auth(
                    pendingAction = pendingAction,
                    initialTab = initialTab
                ),
                authErrorMessage = null
            )
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authErrorMessage = null) }
    }

    fun signInWithDemoProfile(demoKey: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(toastMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.formatWithDetail())
            }
            return
        }
        val pendingAction = (_uiState.value.activeModal as? KarsysActiveModal.Auth)?.pendingAction
        viewModelScope.launch {
            val (profile, workspace) = repository.signInDemoAccount(demoKey)
            completeAuthenticationFlow(
                profile = profile,
                workspace = workspace,
                pendingAction = pendingAction,
                isNewAccount = false
            )
        }
    }

    fun submitLogin(emailOrPhone: String, password: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.formatWithDetail())
            }
            return
        }
        if (emailOrPhone.isBlank() || password.isBlank()) {
            _uiState.update {
                it.copy(authErrorMessage = DomainErrorCode.MISSING_LOGIN_CREDENTIALS.formatWithDetail())
            }
            return
        }

        val pendingAction = (_uiState.value.activeModal as? KarsysActiveModal.Auth)?.pendingAction
        viewModelScope.launch {
            val (profile, workspace) = repository.signInWithCredentials(emailOrPhone)
            completeAuthenticationFlow(
                profile = profile,
                workspace = workspace,
                pendingAction = pendingAction,
                isNewAccount = false
            )
        }
    }

    fun submitRegistration(
        accountType: AccountType,
        name: String,
        documentId: String,
        emailOrPhone: String,
        password: String
    ) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.formatWithDetail())
            }
            return
        }
        if (name.isBlank() || documentId.isBlank() || emailOrPhone.isBlank() || password.trim().length < 4) {
            _uiState.update {
                it.copy(authErrorMessage = DomainErrorCode.INVALID_REGISTRATION_FIELDS.formatWithDetail())
            }
            return
        }

        val pendingAction = (_uiState.value.activeModal as? KarsysActiveModal.Auth)?.pendingAction
        viewModelScope.launch {
            val (profile, workspace) = repository.registerAccount(
                name = name,
                documentId = documentId,
                emailOrPhone = emailOrPhone,
                accountType = accountType
            )
            completeAuthenticationFlow(
                profile = profile,
                workspace = workspace,
                pendingAction = pendingAction,
                isNewAccount = true
            )
        }
    }

    private suspend fun completeAuthenticationFlow(
        profile: CustomerProfile,
        workspace: PersistedCustomerWorkspace,
        pendingAction: PendingAuthAction?,
        isNewAccount: Boolean
    ) {
        _uiState.update { state ->
            state.copy(
                customer = profile,
                savedVehicles = workspace.vehicles,
                repeatHistory = workspace.repeatHistory,
                orders = workspace.orders,
                activeModal = KarsysActiveModal.None,
                authErrorMessage = null
            )
        }

        when (pendingAction) {
            PendingAuthAction.SAVE_FILTER_VEHICLE -> {
                saveActiveQuickFilterToVehicles()
            }
            PendingAuthAction.ADD_NEW_VEHICLE -> {
                _uiState.update {
                    it.copy(
                        activeModal = KarsysActiveModal.AddVehicle,
                        toastMessage = "Hola, ${profile.name}"
                    )
                }
            }
            PendingAuthAction.CHECKOUT -> {
                val currentFilter = _uiState.value.activeVehicleFilter
                if (isNewAccount && currentFilter != null && currentFilter.source == VehicleFilterSource.QUICK) {
                    val autoSaved = SavedVehicle(
                        publicId = UuidV7Generator.generate(),
                        brand = currentFilter.brand,
                        model = currentFilter.model,
                        year = currentFilter.year,
                        variantName = currentFilter.variantName,
                        variantValue = currentFilter.variantValue,
                        alias = "Mi vehículo",
                        plate = ""
                    )
                    _uiState.update { state ->
                        state.copy(
                            savedVehicles = listOf(autoSaved) + state.savedVehicles,
                            activeVehicleFilter = ActiveVehicleFilter(
                                id = autoSaved.publicId,
                                source = VehicleFilterSource.SAVED,
                                brand = autoSaved.brand,
                                model = autoSaved.model,
                                year = autoSaved.year,
                                variantName = autoSaved.variantName,
                                variantValue = autoSaved.variantValue,
                                alias = autoSaved.alias
                            )
                        )
                    }
                }
                executeOrderSubmissionInternal()
            }
            null -> {
                val prefix = if (isNewAccount) "Cuenta creada" else "Sesión iniciada"
                _uiState.update {
                    it.copy(toastMessage = "$prefix · Hola, ${profile.name}")
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            _uiState.update { state ->
                val nextFilter = if (state.activeVehicleFilter?.source == VehicleFilterSource.SAVED) {
                    null
                } else {
                    state.activeVehicleFilter
                }
                state.copy(
                    customer = null,
                    savedVehicles = emptyList(),
                    repeatHistory = emptyList(),
                    orders = emptyList(),
                    activeVehicleFilter = nextFilter,
                    activeModal = KarsysActiveModal.None,
                    activeTab = KarsysBottomTab.CATALOG,
                    toastMessage = "Sesión cerrada · Modo invitado activo"
                )
            }
        }
    }

    // =========================================================================
    // Asistente IA Multimodal: Voz y Foto de Pieza (RN-03, RNF-09)
    // =========================================================================

    fun openAssistantModal(mode: AssistantInputMode) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(toastMessage = DomainErrorCode.ASSISTANT_OFFLINE_PAUSED.formatWithDetail())
            }
            return
        }
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.Assistant(
                    mode = mode,
                    stage = AssistantStage.CAPTURING
                )
            )
        }
    }

    fun finishAssistantCaptureAndAnalyze() {
        val modal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return
        if (modal.stage != AssistantStage.CAPTURING) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    activeModal = modal.copy(stage = AssistantStage.ANALYZING)
                )
            }
            if (assistantAnalyzeDelayMillis > 0L) {
                delay(assistantAnalyzeDelayMillis)
            }
            val currentModal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return@launch
            val response = repository.queryAssistant(currentModal.mode)
            _uiState.update {
                it.copy(
                    activeModal = currentModal.copy(
                        stage = AssistantStage.RESULTS,
                        response = response
                    )
                )
            }
        }
    }

    fun addAssistantCandidateToCart(candidate: AssistantCandidate) {
        if (candidate.suggestedVariant.isNotBlank() &&
            _uiState.value.inlinePartVariants[candidate.partId].isNullOrBlank()
        ) {
            _uiState.update { state ->
                state.copy(
                    inlinePartVariants = state.inlinePartVariants + (candidate.partId to candidate.suggestedVariant)
                )
            }
        }
        addPartToCart(candidate.partId)
        _uiState.update { it.copy(activeModal = KarsysActiveModal.None) }
    }

    private suspend fun persistCurrentCustomerWorkspace() {
        val state = _uiState.value
        val user = state.customer ?: return
        repository.persistWorkspace(
            userId = user.publicId,
            workspace = PersistedCustomerWorkspace(
                vehicles = state.savedVehicles,
                repeatHistory = state.repeatHistory,
                orders = state.orders
            )
        )
    }

    companion object {
        private const val DEFAULT_SYNC_DELAY_MILLIS = 750L
        private const val DEFAULT_ASSISTANT_ANALYZE_MILLIS = 750L
    }
}
