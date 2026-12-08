package com.example.promo70.ui.karsys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.data.remote.RemoteVehicleSearchOutcome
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
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleFilterSource
import com.example.promo70.model.VehicleModelSpec
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel principal de la experiencia móvil de clientes Karsys Motriz (MVVM + UDF).
 *
 * Implementa las reglas de negocio del Manual de Software v1.1 conectadas al backend NestJS + GraphQL:
 * - Economía bimonetaria exacta y congelamiento de tasa BCV al confirmar/reservar (RN-04, RN-05).
 * - Exigencia de variable técnica determinante cuando aplica (RN-01, RN-02, RN-03).
 * - Encolamiento local offline con `UUIDv7` (`publicId` / idempotencia, RNF-01) y conciliación
 *   ante conflictos `PENDING_CONFLICT` (`SE-002`, RN-17, RNF-04).
 * - Persistencia segura de sesión en Jetpack DataStore cifrado con Android Keystore.
 */
class KarsysClientViewModel(
    private val repository: KarsysClientRepository = DefaultKarsysClientRepository(),
    private val connectivityFlow: Flow<Boolean>? = null,
    private val assistantAnalyzeDelayMillis: Long = DEFAULT_ASSISTANT_ANALYZE_MILLIS,
    private val searchDebounceMillis: Long = DEFAULT_SEARCH_DEBOUNCE_MILLIS
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        KarsysClientUiState(
            partsCatalog = repository.getPartsCatalog(),
            vehicleCatalog = repository.getVehicleCatalog()
        )
    )
    val uiState: StateFlow<KarsysClientUiState> = _uiState.asStateFlow()

    private var remoteSearchJob: Job? = null
    private var vehicleSearchJob: Job? = null

    init {
        observeDeviceConnectivity()
        loadServerUrlAndBootstrap()
        restoreSessionIfAvailable()
    }

    private fun observeDeviceConnectivity() {
        val flow = connectivityFlow ?: return
        viewModelScope.launch {
            flow.collect { connected ->
                onConnectivityChanged(connected)
            }
        }
    }

    private fun loadServerUrlAndBootstrap() {
        viewModelScope.launch {
            val baseUrl = repository.getServerBaseUrl()
            _uiState.update { it.copy(serverBaseUrl = baseUrl) }
            refreshBackendBootstrap()
        }
    }

    fun refreshBackendBootstrap() {
        if (_uiState.value.isOffline) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCatalog = true) }
            val result = repository.fetchRemoteBootstrap()
            result.onSuccess { bootstrap ->
                val mappedCategories = bootstrap.categories.map { cat ->
                    BackendCategoryRef(
                        id = cat.id,
                        name = cat.name,
                        slug = cat.slug,
                        determinantVariableName = cat.determinantVariableName
                    )
                }
                val syncTime = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                _uiState.update { state ->
                    state.copy(
                        isLoadingCatalog = false,
                        serverReachable = true,
                        lastSyncedAtLabel = syncTime,
                        partsCatalog = bootstrap.parts.ifEmpty { state.partsCatalog },
                        vehicleCatalog = bootstrap.vehicleSpecs.ifEmpty { state.vehicleCatalog },
                        backendCategories = mappedCategories,
                        currentBcvRate = bootstrap.bcvRate?.rateValue ?: state.currentBcvRate
                    )
                }
            }.onFailure {
                _uiState.update { state ->
                    state.copy(
                        isLoadingCatalog = false,
                        serverReachable = false
                    )
                }
            }
        }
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
        _uiState.update {
            it.copy(
                searchQuery = query,
                remoteCodeSearchParts = if (query.isBlank()) null else it.remoteCodeSearchParts
            )
        }
        remoteSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 3 || _uiState.value.isOffline || _uiState.value.serverReachable != true) {
            if (trimmed.isEmpty()) {
                _uiState.update { it.copy(remoteCodeSearchParts = null) }
            }
            return
        }

        remoteSearchJob = viewModelScope.launch {
            if (searchDebounceMillis > 0L) {
                delay(searchDebounceMillis)
            }
            val codeHits = repository.searchRemoteByCode(trimmed).getOrNull().orEmpty()
            val catalogHits = repository.searchRemoteCatalog(trimmed).getOrNull().orEmpty()
            val enriched = enrichPartsWithBackendIds(
                items = (codeHits + catalogHits).distinctBy { it.publicId },
                catalog = _uiState.value.partsCatalog
            )
            if (_uiState.value.searchQuery.trim() == trimmed) {
                _uiState.update { it.copy(remoteCodeSearchParts = enriched) }
            }
        }
    }

    fun clearSearchQuery() {
        remoteSearchJob?.cancel()
        _uiState.update { it.copy(searchQuery = "", remoteCodeSearchParts = null) }
    }

    /**
     * Reinicia búsqueda, filtro vehicular y categoría de catálogo para comenzar una nueva consulta.
     */
    fun clearAllFilters() {
        remoteSearchJob?.cancel()
        vehicleSearchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                remoteCodeSearchParts = null,
                activeVehicleFilter = null,
                vehicleSearchParts = null,
                pendingVariantPrompt = null,
                activeCategory = PartCategory.ALL,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Filtros reiniciados · Mostrando todo el catálogo"
            )
        }
    }

    fun openPartDetailModal(partId: String) {
        if (findPartByIdInState(partId) == null) return
        _uiState.update { it.copy(activeModal = KarsysActiveModal.PartDetail(partId)) }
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
    // Configuración de Servidor Backend (/ready)
    // =========================================================================

    fun openServerConfigModal() {
        _uiState.update { it.copy(activeModal = KarsysActiveModal.ServerConfig) }
    }

    fun updateServerUrlAndTest(rawUrl: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingServer = true) }
            val normalized = repository.setServerBaseUrl(rawUrl)
            val reachable = repository.checkServerReadiness()
            _uiState.update {
                it.copy(
                    serverBaseUrl = normalized,
                    serverReachable = reachable,
                    isCheckingServer = false,
                    activeModal = KarsysActiveModal.None,
                    toastMessage = if (reachable) {
                        "Servidor conectado: $normalized"
                    } else {
                        DomainErrorCode.BACKEND_UNAVAILABLE.formatWithDetail("No responde $normalized/ready")
                    }
                )
            }
            if (reachable) {
                syncPendingOrdersAndRefresh()
            }
        }
    }

    // =========================================================================
    // Conectividad Real del Dispositivo y Sincronización Idempotente (RN-17, RNF-04)
    // =========================================================================

    fun onConnectivityChanged(isConnected: Boolean) {
        val wasConnected = _uiState.value.isNetworkConnected
        if (!isConnected) {
            if (wasConnected) {
                _uiState.update {
                    it.copy(
                        isNetworkConnected = false,
                        serverReachable = false,
                        toastMessage = "Sin conexión a internet"
                    )
                }
            }
            return
        }

        _uiState.update { it.copy(isNetworkConnected = true) }
        val hasPending = !_uiState.value.isGuest && _uiState.value.orders.any {
            it.status == OrderSyncStatus.PENDING_OFFLINE
        }
        if (!wasConnected || hasPending) {
            viewModelScope.launch {
                syncPendingOrdersAndRefresh()
            }
        }
    }

    suspend fun syncPendingOrdersAndRefresh() {
        val currentState = _uiState.value
        if (!currentState.isNetworkConnected) return

        val hasOrdersToSync = !currentState.isGuest && currentState.orders.any {
            it.status == OrderSyncStatus.PENDING_OFFLINE
        }
        if (hasOrdersToSync) {
            _uiState.update { it.copy(isSyncingOrders = true) }
        }

        val bootstrapResult = repository.fetchRemoteBootstrap()
        val remoteBootstrap = bootstrapResult.getOrNull()
        val remoteAvailable = remoteBootstrap != null
        val activeParts = remoteBootstrap?.parts?.ifEmpty { currentState.partsCatalog } ?: currentState.partsCatalog
        val mappedCategories = remoteBootstrap?.categories?.map { cat ->
            BackendCategoryRef(
                id = cat.id,
                name = cat.name,
                slug = cat.slug,
                determinantVariableName = cat.determinantVariableName
            )
        }
        val backendIdMap = buildProductBackendIdMap(activeParts)

        var syncedCount = 0
        var conflictDetected = false
        val latestState = _uiState.value
        val updatedOrders = if (latestState.isGuest || !hasOrdersToSync) {
            latestState.orders
        } else {
            val customer = latestState.customer
            latestState.orders.map { order ->
                if (order.status == OrderSyncStatus.PENDING_OFFLINE && customer != null) {
                    if (remoteAvailable) {
                        val syncRes = repository.syncOrderToBackend(customer, order, backendIdMap)
                        syncRes.fold(
                            onSuccess = { syncedOrder ->
                                syncedCount += 1
                                syncedOrder
                            },
                            onFailure = { err ->
                                if (err is KarsysGraphQlException) {
                                    conflictDetected = true
                                    order.copy(
                                        status = OrderSyncStatus.PENDING_CONFLICT,
                                        conflictCode = err.code ?: DomainErrorCode.SYNC_STOCK_OR_RATE_CONFLICT.code,
                                        conflictReason = err.message
                                    )
                                } else {
                                    order
                                }
                            }
                        )
                    } else {
                        order
                    }
                } else {
                    order
                }
            }
        }

        val syncTime = if (remoteAvailable) {
            SimpleDateFormat("HH:mm", Locale.US).format(Date())
        } else {
            latestState.lastSyncedAtLabel
        }

        _uiState.update { state ->
            state.copy(
                isSyncingOrders = false,
                isLoadingCatalog = false,
                serverReachable = remoteAvailable,
                lastSyncedAtLabel = syncTime,
                partsCatalog = activeParts,
                vehicleCatalog = remoteBootstrap?.vehicleSpecs?.ifEmpty { state.vehicleCatalog } ?: state.vehicleCatalog,
                backendCategories = mappedCategories ?: state.backendCategories,
                currentBcvRate = remoteBootstrap?.bcvRate?.rateValue ?: state.currentBcvRate,
                orders = updatedOrders,
                activeTab = if (syncedCount > 0 || conflictDetected) KarsysBottomTab.ORDERS else state.activeTab,
                toastMessage = when {
                    conflictDetected -> "[${DomainErrorCode.SYNC_STOCK_OR_RATE_CONFLICT.code}] Conflicto al sincronizar pedido con el servidor"
                    syncedCount > 0 -> "$syncedCount pedido(s) sincronizado(s)"
                    else -> state.toastMessage
                }
            )
        }
        if (syncedCount > 0 || conflictDetected) {
            persistCurrentCustomerWorkspace()
        }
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
        val spec = findVehicleSpecInState(brand, model)
        val yearCandidates = spec?.variantsForYear(year).orEmpty()
        val matchedCar = yearCandidates.firstOrNull {
            variantValue.isNotBlank() && it.label == variantValue
        } ?: spec?.carVariants?.firstOrNull {
            variantValue.isNotBlank() && it.label == variantValue
        } ?: if (yearCandidates.size == 1) {
            yearCandidates.first()
        } else if (spec?.carVariants?.size == 1) {
            spec.carVariants.first()
        } else {
            null
        }

        val resolvedVariantLabel = when {
            matchedCar != null -> matchedCar.label
            spec?.variantName != null -> variantValue
            else -> ""
        }

        val filter = ActiveVehicleFilter(
            source = VehicleFilterSource.QUICK,
            brand = brand,
            model = model,
            year = year,
            variantName = spec?.variantName,
            variantValue = resolvedVariantLabel,
            brandId = spec?.brandId,
            modelId = spec?.modelId,
            carId = matchedCar?.carId,
            engineId = matchedCar?.engineId?.takeIf { it.isNotBlank() }
        )
        _uiState.update {
            it.copy(
                activeVehicleFilter = filter,
                vehicleSearchParts = null,
                pendingVariantPrompt = null,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Filtrando para ${filter.fullReferenceLabel}"
            )
        }
        triggerRemoteVehicleSearch(filter = filter, determinantValue = null)
    }

    fun selectSavedVehicleFilter(vehiclePublicId: String) {
        val saved = _uiState.value.savedVehicles.firstOrNull { it.publicId == vehiclePublicId } ?: return
        val spec = findVehicleSpecInState(saved.brand, saved.model)
        val matchedCar = spec?.carVariants?.firstOrNull {
            (!saved.carId.isNullOrBlank() && it.carId == saved.carId) ||
                (saved.variantValue.isNotBlank() && it.label == saved.variantValue && it.matchesYear(saved.year)) ||
                (saved.variantValue.isNotBlank() && it.label == saved.variantValue)
        }

        val filter = ActiveVehicleFilter(
            id = saved.publicId,
            source = VehicleFilterSource.SAVED,
            brand = saved.brand,
            model = saved.model,
            year = saved.year,
            variantName = saved.variantName,
            variantValue = saved.variantValue,
            alias = saved.alias,
            plate = saved.plate,
            brandId = spec?.brandId,
            modelId = spec?.modelId,
            carId = saved.carId ?: matchedCar?.carId,
            engineId = matchedCar?.engineId?.takeIf { it.isNotBlank() }
        )
        _uiState.update {
            it.copy(
                activeVehicleFilter = filter,
                vehicleSearchParts = null,
                pendingVariantPrompt = null,
                activeTab = KarsysBottomTab.CATALOG,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Filtrando por ${saved.brand} ${saved.model} ${saved.year}"
            )
        }
        triggerRemoteVehicleSearch(filter = filter, determinantValue = null)
    }

    fun resolveVehicleSearchVariantPrompt(option: VariantPromptOption) {
        val currentFilter = _uiState.value.activeVehicleFilter ?: return
        val prompt = _uiState.value.pendingVariantPrompt ?: return

        if (prompt.field == "carId") {
            val spec = findVehicleSpecInState(currentFilter.brand, currentFilter.model)
            val matchedCar = spec?.carVariants?.firstOrNull { it.carId == option.value }
            val updatedFilter = currentFilter.copy(
                carId = option.value,
                variantValue = option.label,
                engineId = matchedCar?.engineId?.takeIf { it.isNotBlank() } ?: currentFilter.engineId
            )
            _uiState.update {
                it.copy(
                    activeVehicleFilter = updatedFilter,
                    pendingVariantPrompt = null
                )
            }
            triggerRemoteVehicleSearch(filter = updatedFilter, determinantValue = null)
        } else {
            _uiState.update { it.copy(pendingVariantPrompt = null) }
            triggerRemoteVehicleSearch(filter = currentFilter, determinantValue = option.value)
        }
    }

    private fun triggerRemoteVehicleSearch(
        filter: ActiveVehicleFilter,
        determinantValue: String?
    ) {
        val state = _uiState.value
        val brandId = filter.brandId ?: return
        val modelId = filter.modelId ?: return
        if (state.isOffline || state.serverReachable != true) return

        vehicleSearchJob?.cancel()
        vehicleSearchJob = viewModelScope.launch {
            val outcome = repository.searchRemoteByVehicle(
                brandId = brandId,
                modelId = modelId,
                year = filter.year,
                carId = filter.carId,
                categoryId = null,
                determinantValue = determinantValue
            ).getOrNull() ?: return@launch

            when (outcome) {
                is RemoteVehicleSearchOutcome.VariantSelectionRequired -> {
                    _uiState.update { current ->
                        current.copy(
                            pendingVariantPrompt = VariantPromptState(
                                kind = outcome.kind,
                                field = outcome.field,
                                variable = outcome.variable,
                                options = outcome.options.map {
                                    VariantPromptOption(value = it.value, label = it.label)
                                }
                            )
                        )
                    }
                }
                is RemoteVehicleSearchOutcome.ProductsFound -> {
                    val dataSource = KarsysRemoteDataSource()
                    val mapped = outcome.items.map { dto ->
                        val existing = _uiState.value.partsCatalog.firstOrNull { it.publicId == dto.id }
                        dataSource.mapPublicProductToPartItem(
                            dto = dto,
                            brandHint = filter.brand,
                            modelHint = filter.model,
                            yearHint = filter.year,
                            existingPart = existing
                        )
                    }
                    _uiState.update { current ->
                        current.copy(
                            pendingVariantPrompt = null,
                            vehicleSearchParts = mapped
                        )
                    }
                }
            }
        }
    }

    fun clearVehicleFilter() {
        vehicleSearchJob?.cancel()
        _uiState.update {
            it.copy(
                activeVehicleFilter = null,
                vehicleSearchParts = null,
                pendingVariantPrompt = null,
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
            val spec = findVehicleSpecInState(filter.brand, filter.model)
            val resolvedCarId = filter.carId
                ?: spec?.carVariants?.firstOrNull {
                    filter.variantValue.isNotBlank() && it.label == filter.variantValue
                }?.carId
                ?: spec?.carVariants?.firstOrNull()?.carId

            val newVehicle = SavedVehicle(
                publicId = UuidV7Generator.generate(),
                brand = filter.brand,
                model = filter.model,
                year = filter.year,
                variantName = filter.variantName,
                variantValue = filter.variantValue,
                alias = "",
                plate = "",
                carId = resolvedCarId
            )
            val syncedVehicle = if (!current.isOffline && current.serverReachable == true && current.customer != null) {
                repository.createRemoteVehicle(current.customer, newVehicle).getOrDefault(newVehicle)
            } else {
                newVehicle
            }

            _uiState.update { state ->
                val updatedVehicles = listOf(syncedVehicle) + state.savedVehicles
                state.copy(
                    savedVehicles = updatedVehicles,
                    activeVehicleFilter = ActiveVehicleFilter(
                        id = syncedVehicle.publicId,
                        source = VehicleFilterSource.SAVED,
                        brand = syncedVehicle.brand,
                        model = syncedVehicle.model,
                        year = syncedVehicle.year,
                        variantName = syncedVehicle.variantName,
                        variantValue = syncedVehicle.variantValue,
                        brandId = spec?.brandId,
                        modelId = spec?.modelId,
                        carId = syncedVehicle.carId
                    ),
                    toastMessage = "${syncedVehicle.brand} ${syncedVehicle.model} guardado en Mis Vehículos"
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
        val spec = findVehicleSpecInState(brand, model) ?: return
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

        val resolvedCarId = spec.carVariants.firstOrNull {
            variantValue.isNotBlank() && it.label == variantValue
        }?.carId ?: spec.carVariants.firstOrNull()?.carId

        viewModelScope.launch {
            val localVehicle = SavedVehicle(
                publicId = UuidV7Generator.generate(),
                brand = brand,
                model = model,
                year = year,
                variantName = spec.variantName,
                variantValue = if (spec.variantName != null) variantValue else (spec.carVariants.firstOrNull()?.label ?: ""),
                alias = alias.trim(),
                plate = plate.trim().uppercase(),
                carId = resolvedCarId
            )

            val current = _uiState.value
            val saved = if (!current.isOffline && current.serverReachable == true && current.customer != null) {
                repository.createRemoteVehicle(current.customer, localVehicle).getOrDefault(localVehicle)
            } else {
                localVehicle
            }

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
                        plate = saved.plate,
                        brandId = spec.brandId,
                        modelId = spec.modelId,
                        carId = saved.carId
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
        val target = _uiState.value.savedVehicles.firstOrNull { it.publicId == vehiclePublicId }
        viewModelScope.launch {
            if (target != null && !_uiState.value.isOffline && _uiState.value.serverReachable == true) {
                repository.deleteRemoteVehicle(target)
            }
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
                    vehicleSearchParts = if (updatedFilter == null) null else state.vehicleSearchParts,
                    toastMessage = "Eliminado de Mis Vehículos"
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    fun confirmInlinePartVariant(partId: String, variantValue: String) {
        if (variantValue.isBlank()) return
        val part = findPartByIdInState(partId) ?: return

        viewModelScope.launch {
            _uiState.update { state ->
                val updatedInline = state.inlinePartVariants + (partId to variantValue)
                val currentFilter = state.activeVehicleFilter
                val matchesActiveFilter = currentFilter != null &&
                    currentFilter.brand == part.brand &&
                    currentFilter.model == part.model &&
                    part.determinantVariableName == null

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

    fun requestQuoteForPart(partId: String) {
        val part = findPartByIdInState(partId) ?: return
        _uiState.update {
            it.copy(
                toastMessage = "Solicitud de cotización registrada para ${part.name} (${part.oemCode})"
            )
        }
    }

    fun addPartToCart(partId: String) {
        val state = _uiState.value
        val part = findPartByIdInState(partId) ?: return
        if (!part.isAvailable) return
        if (part.quoteRequired) {
            requestQuoteForPart(partId)
            return
        }

        val spec = if (!part.isUniversal) {
            findVehicleSpecInState(part.brand, part.model)
        } else {
            null
        }
        val requiredVarName = part.determinantVariableName ?: spec?.variantName
        val chosenVariant = if (part.determinantVariableName != null) {
            state.inlinePartVariants[part.id].orEmpty()
        } else {
            state.resolvedVariantForPart(part)
        }
        if (part.requiresVariant && requiredVarName != null && chosenVariant.isBlank()) {
            _uiState.update {
                it.copy(
                    toastMessage = DomainErrorCode.DETERMINANT_VARIANT_REQUIRED.formatWithDetail(
                        "Elige $requiredVarName antes de agregar."
                    )
                )
            }
            return
        }

        val resolvedBackendId = part.backendId
            ?: state.partsCatalog.firstOrNull { it.publicId == part.publicId }?.backendId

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
                    quantity = 1,
                    productBackendId = resolvedBackendId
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

    fun updateDeliveryAddress(address: String) {
        _uiState.update { it.copy(deliveryAddress = address) }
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
        val customer = current.customer ?: return
        if (current.cartItems.isEmpty()) return

        val nextSeq = (current.orders.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
        val orderPublicId = UuidV7Generator.generate()
        val orderNumber = "MOB-${orderPublicId.takeLast(8).uppercase()}"
        val orderLabel = "Pedido #%02d".format(Locale.US, nextSeq)
        val timeFormatter = SimpleDateFormat("HH:mm", Locale.US)
        val createdAt = "Hoy, ${timeFormatter.format(Date())}"
        val itemsSummary = current.cartItems.joinToString(" + ") { "${it.name} (×${it.quantity})" }
        val totalUsd = current.totalCartUsd
        val rateDecimal = current.currentBcvRate.toBigDecimalOrNull() ?: BigDecimal(BimonetaryCalculator.RATE_BCV_BASE)
        val totalVes = (totalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO)
            .multiply(rateDecimal)
            .setScale(2, RoundingMode.HALF_UP)
            .toPlainString()

        val isOffline = current.isOffline
        val initialOrder = SalesOrder(
            sequenceNumber = nextSeq,
            publicId = orderPublicId,
            label = orderLabel,
            createdAtLabel = createdAt,
            vehicleReference = current.cartContextLabel,
            deliveryMode = current.selectedDeliveryMode,
            itemsSummary = itemsSummary,
            totalUsd = totalUsd,
            rateSnapshot = current.currentBcvRate,
            status = if (isOffline) OrderSyncStatus.PENDING_OFFLINE else OrderSyncStatus.RESERVED,
            orderNumber = orderNumber,
            deliveryAddress = current.deliveryAddress.trim(),
            totalVes = totalVes,
            lines = current.cartItems
        )

        val finalOrder = if (!isOffline && current.serverReachable == true) {
            val backendIdMap = buildProductBackendIdMap(current.partsCatalog)
            val syncRes = repository.syncOrderToBackend(customer, initialOrder, backendIdMap)
            syncRes.fold(
                onSuccess = { synced -> synced },
                onFailure = { err ->
                    when (err) {
                        is KarsysGraphQlException -> initialOrder.copy(
                            status = OrderSyncStatus.PENDING_CONFLICT,
                            conflictCode = err.code ?: DomainErrorCode.BACKEND_REQUEST_FAILED.code,
                            conflictReason = err.message
                        )
                        else -> initialOrder.copy(status = OrderSyncStatus.PENDING_OFFLINE)
                    }
                }
            )
        } else {
            initialOrder
        }

        val newRepeat = RepeatPurchaseRecord(
            id = "rep-${orderPublicId.takeLast(8)}",
            dateLabel = "Hoy",
            vehicleLabel = current.cartContextLabel,
            items = current.cartItems
        )

        val toast = when (finalOrder.status) {
            OrderSyncStatus.PENDING_OFFLINE -> "$orderLabel guardado como pendiente"
            OrderSyncStatus.PENDING_CONFLICT -> "[${finalOrder.conflictCode}] ${finalOrder.conflictReason}"
            else -> "¡Compra confirmada! ${finalOrder.label} reservado"
        }

        _uiState.update { state ->
            state.copy(
                orders = listOf(finalOrder) + state.orders,
                repeatHistory = listOf(newRepeat) + state.repeatHistory,
                cartItems = emptyList(),
                deliveryAddress = "",
                activeModal = KarsysActiveModal.None,
                activeTab = KarsysBottomTab.ORDERS,
                toastMessage = toast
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
        val targetOrder = _uiState.value.orders.firstOrNull { it.sequenceNumber == sequenceNumber }
        viewModelScope.launch {
            if (targetOrder != null && !_uiState.value.isOffline && _uiState.value.serverReachable == true) {
                repository.cancelRemoteOrder(targetOrder, reason)
            }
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
            try {
                val (profile, workspace) = repository.signInDemoAccount(demoKey)
                completeAuthenticationFlow(
                    profile = profile,
                    workspace = workspace,
                    pendingAction = pendingAction,
                    isNewAccount = false
                )
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(authErrorMessage = formatAuthException(err))
                }
            }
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
            try {
                val (profile, workspace) = repository.signInWithCredentials(emailOrPhone, password)
                completeAuthenticationFlow(
                    profile = profile,
                    workspace = workspace,
                    pendingAction = pendingAction,
                    isNewAccount = false
                )
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(authErrorMessage = formatAuthException(err))
                }
            }
        }
    }

    fun submitRegistration(
        accountType: AccountType,
        name: String,
        documentId: String,
        emailOrPhone: String,
        password: String,
        username: String = ""
    ) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.formatWithDetail())
            }
            return
        }
        if (name.isBlank() || documentId.isBlank() || emailOrPhone.isBlank() || password.trim().length < 8) {
            _uiState.update {
                it.copy(authErrorMessage = DomainErrorCode.INVALID_REGISTRATION_FIELDS.formatWithDetail())
            }
            return
        }

        val pendingAction = (_uiState.value.activeModal as? KarsysActiveModal.Auth)?.pendingAction
        viewModelScope.launch {
            try {
                val (profile, workspace) = repository.registerAccount(
                    name = name,
                    documentId = documentId,
                    emailOrPhone = emailOrPhone,
                    accountType = accountType,
                    password = password,
                    username = username
                )
                completeAuthenticationFlow(
                    profile = profile,
                    workspace = workspace,
                    pendingAction = pendingAction,
                    isNewAccount = true
                )
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(authErrorMessage = formatAuthException(err))
                }
            }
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
                    val spec = findVehicleSpecInState(currentFilter.brand, currentFilter.model)
                    val resolvedCarId = currentFilter.carId ?: spec?.carVariants?.firstOrNull()?.carId
                    val localAutoSaved = SavedVehicle(
                        publicId = UuidV7Generator.generate(),
                        brand = currentFilter.brand,
                        model = currentFilter.model,
                        year = currentFilter.year,
                        variantName = currentFilter.variantName,
                        variantValue = currentFilter.variantValue,
                        alias = "Mi vehículo",
                        plate = "",
                        carId = resolvedCarId
                    )
                    val syncedAutoSaved = if (!_uiState.value.isOffline && _uiState.value.serverReachable == true) {
                        repository.createRemoteVehicle(profile, localAutoSaved).getOrDefault(localAutoSaved)
                    } else {
                        localAutoSaved
                    }
                    _uiState.update { state ->
                        state.copy(
                            savedVehicles = listOf(syncedAutoSaved) + state.savedVehicles,
                            activeVehicleFilter = ActiveVehicleFilter(
                                id = syncedAutoSaved.publicId,
                                source = VehicleFilterSource.SAVED,
                                brand = syncedAutoSaved.brand,
                                model = syncedAutoSaved.model,
                                year = syncedAutoSaved.year,
                                variantName = syncedAutoSaved.variantName,
                                variantValue = syncedAutoSaved.variantValue,
                                alias = syncedAutoSaved.alias,
                                brandId = spec?.brandId,
                                modelId = spec?.modelId,
                                carId = syncedAutoSaved.carId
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
                    vehicleSearchParts = if (nextFilter == null) null else state.vehicleSearchParts,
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

    private fun findVehicleSpecInState(brand: String, model: String): VehicleModelSpec? {
        return _uiState.value.vehicleCatalog.firstOrNull {
            it.brand.equals(brand, ignoreCase = true) && it.model.equals(model, ignoreCase = true)
        } ?: KarsysSyntheticCatalog.findVehicleSpec(brand, model)
    }

    private fun findPartByIdInState(partId: String): PartItem? {
        val state = _uiState.value
        return state.partsCatalog.firstOrNull { it.id == partId || it.publicId == partId }
            ?: state.vehicleSearchParts?.firstOrNull { it.id == partId || it.publicId == partId }
            ?: state.remoteCodeSearchParts?.firstOrNull { it.id == partId || it.publicId == partId }
    }

    private fun enrichPartsWithBackendIds(
        items: List<PartItem>,
        catalog: List<PartItem>
    ): List<PartItem> {
        val byPublicId = catalog.associateBy { it.publicId }
        return items.map { item ->
            val match = byPublicId[item.publicId]
            if (match != null) {
                item.copy(
                    backendId = item.backendId ?: match.backendId,
                    determinantVariableName = item.determinantVariableName ?: match.determinantVariableName,
                    determinantOptions = item.determinantOptions.ifEmpty { match.determinantOptions },
                    requiresVariant = item.requiresVariant || match.requiresVariant,
                    compatibleCarIds = item.compatibleCarIds.ifEmpty { match.compatibleCarIds },
                    compatibleEngineIds = item.compatibleEngineIds.ifEmpty { match.compatibleEngineIds },
                    compatibleVehiclesLabel = item.compatibleVehiclesLabel.ifBlank { match.compatibleVehiclesLabel },
                    compatibleApplications = item.compatibleApplications.ifEmpty { match.compatibleApplications },
                    internalSku = item.internalSku.ifBlank { match.internalSku },
                    hasExplicitCompatibilityData = item.hasExplicitCompatibilityData || match.hasExplicitCompatibilityData,
                    imageUrl = item.imageUrl ?: match.imageUrl
                )
            } else {
                item
            }
        }
    }

    private fun buildProductBackendIdMap(catalog: List<PartItem>): Map<String, String> {
        return buildMap {
            catalog.forEach { part ->
                if (!part.backendId.isNullOrBlank()) {
                    put(part.id, part.backendId)
                    put(part.publicId, part.backendId)
                }
            }
        }
    }

    private fun resolveBackendCategoryId(
        activeCategory: PartCategory,
        backendCategories: List<BackendCategoryRef>
    ): String? {
        if (activeCategory == PartCategory.ALL || activeCategory == PartCategory.UNIVERSAL) return null
        val slugPrefix = when (activeCategory) {
            PartCategory.BRAKES -> "frenos"
            PartCategory.ENGINE -> "motor"
            PartCategory.FILTERS -> "motor/filtros"
            PartCategory.SUSPENSION -> "suspension"
            PartCategory.LUBRICANTS -> "lubricantes"
            PartCategory.ELECTRICAL -> "electrico"
            PartCategory.TRANSMISSION -> "transmision"
            PartCategory.ALL,
            PartCategory.UNIVERSAL -> return null
        }
        return backendCategories.firstOrNull { it.slug == slugPrefix }?.id
            ?: backendCategories.firstOrNull { it.slug.startsWith(slugPrefix) }?.id
    }

    private fun formatAuthException(err: Throwable): String {
        return when (err) {
            is KarsysGraphQlException -> {
                val code = err.code ?: "AUTH"
                "[$code] ${err.message}"
            }
            is KarsysNetworkException -> {
                DomainErrorCode.BACKEND_UNAVAILABLE.formatWithDetail(err.message)
            }
            else -> DomainErrorCode.BACKEND_REQUEST_FAILED.formatWithDetail(err.message)
        }
    }

    companion object {
        private const val DEFAULT_ASSISTANT_ANALYZE_MILLIS = 750L
        private const val DEFAULT_SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
