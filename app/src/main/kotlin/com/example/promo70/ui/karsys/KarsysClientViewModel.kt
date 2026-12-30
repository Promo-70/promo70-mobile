package com.example.promo70.ui.karsys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.catalog.RemoteVehicleSearchOutcome
import com.example.promo70.data.remote.catalog.VehicleOptionDto
import com.example.promo70.data.remote.catalog.VehicleSearchRequest
import com.example.promo70.data.remote.catalog.toPartItem
import com.example.promo70.data.remote.orders.OrderLineInputRequest
import com.example.promo70.data.remote.orders.PlaceOrderRequest
import com.example.promo70.data.remote.profile.MyPartnerUpdate
import com.example.promo70.data.repository.DefaultKarsysClientRepository
import com.example.promo70.data.repository.KarsysClientRepository
import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.data.repository.PersistedCustomerWorkspace
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.DomainErrorCode
import com.example.promo70.domain.KarsysErrorMapper
import com.example.promo70.domain.KarsysFormValidators
import com.example.promo70.domain.PermissionSet
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.AccountType
import com.example.promo70.model.ActiveVehicleFilter
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.CartItem
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.ProfileSnapshot
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.data.remote.quotes.QuoteLineRequest
import com.example.promo70.model.PartItem
import com.example.promo70.model.PurchaseHistoryItem
import com.example.promo70.model.Quote
import com.example.promo70.model.QuotesSnapshot
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleFilterSource
import com.example.promo70.model.VehicleModelSpec
import com.example.promo70.ui.karsys.components.ToastTone
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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
    private val searchDebounceMillis: Long = DEFAULT_SEARCH_DEBOUNCE_MILLIS,
    private val timeZone: TimeZone = TimeZone.getDefault(),
    private val quotesEnabled: Boolean = com.example.promo70.BuildConfig.FEATURE_QUOTES
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        KarsysClientUiState(
            partsCatalog = repository.getPartsCatalog(),
            vehicleCatalog = repository.getVehicleCatalog(),
            quotesEnabled = quotesEnabled
        )
    )
    val uiState: StateFlow<KarsysClientUiState> = _uiState.asStateFlow()

    private var remoteSearchJob: Job? = null
    private var vehicleSearchJob: Job? = null
    private var lastAssistantQueryText: String = ""
    private var lastAssistantResponse: AssistantQueryResponse? = null
    private var confirmedAssistantProductId: String? = null

    init {
        observeDeviceConnectivity()
        observeSessionExpiration()
        loadServerUrlAndBootstrap()
        restoreSessionIfAvailable()
    }

    private fun observeSessionExpiration() {
        viewModelScope.launch {
            repository.sessionExpired.collect {
                clearCustomerState(
                    toast = KarsysErrorMapper.MESSAGE_SESSION_EXPIRED,
                    tone = ToastTone.ERROR
                )
            }
        }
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
                        partsCatalog = if (bootstrap.catalogAvailable) {
                            bootstrap.parts.ifEmpty { state.partsCatalog }
                        } else {
                            state.partsCatalog
                        },
                        backendCategories = mappedCategories,
                        catalogAvailable = bootstrap.catalogAvailable,
                        vehicleSelector = state.vehicleSelector.copy(
                            brands = bootstrap.vehicleBrands,
                            models = emptyList(),
                            years = emptyList(),
                            selectedBrand = null,
                            selectedModel = null,
                            selectedYear = null
                        ),
                        currentBcvRate = bootstrap.rate?.rateValue,
                        rateEffectiveDateLabel = bootstrap.rate?.effectiveDate?.let(::formatRateDate),
                        rateFromCache = bootstrap.rate?.fromCache == true
                    )
                }
            }.onFailure {
                viewModelScope.launch {
                    val cached = repository.cachedRate()
                    _uiState.update { state ->
                        state.copy(
                            isLoadingCatalog = false,
                            serverReachable = false,
                            currentBcvRate = cached?.rateValue ?: state.currentBcvRate,
                            rateEffectiveDateLabel = cached?.effectiveDate?.let(::formatRateDate)
                                ?: state.rateEffectiveDateLabel,
                            rateFromCache = cached != null
                        )
                    }
                }
            }
        }
    }

    private fun restoreSessionIfAvailable() {
        viewModelScope.launch {
            val existingSession = repository.sessionFlow.first()
            if (existingSession.isAuthenticated) {
                val restored = repository.restoreAuthenticatedWorkspace(existingSession)
                if (restored == null) {
                    clearCustomerState(
                        toast = KarsysErrorMapper.MESSAGE_SESSION_EXPIRED,
                        tone = ToastTone.ERROR
                    )
                } else {
                    val (profile, workspace) = restored
                    _uiState.update {
                        it.copy(
                            customer = profile,
                            savedVehicles = workspace.vehicles,
                            repeatHistory = workspace.repeatHistory,
                            orders = workspace.orders
                        )
                    }
                    refreshProfileIntoState()
                    launch { refreshRemoteOrdersInternal(silent = true) }
                    launch { refreshRemotePurchaseHistoryInternal(silent = true) }
                }
            }
        }
    }

    fun selectTab(tab: KarsysBottomTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (!_uiState.value.isGuest) {
            when (tab) {
                KarsysBottomTab.ORDERS -> refreshRemoteOrders(silent = true)
                KarsysBottomTab.REPEAT -> refreshRemotePurchaseHistory(silent = true)
                else -> Unit
            }
        }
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
            val enriched = enrichPartsWithBackendIds(
                items = codeHits.distinctBy { it.publicId },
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
                toastMessage = "Filtros reiniciados · Mostrando todo el catálogo",
                toastTone = ToastTone.INFO
            )
        }
    }

    fun openPartDetailModal(partId: String) {
        val part = findPartByIdInState(partId) ?: return
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.PartDetail(partId),
                partPrice = PartPriceState(partId = partId, quantity = 1, isLoading = true)
            )
        }
        refreshPartPrice(part.publicId.ifBlank { part.id }, 1)
    }

    fun updatePartPriceQuantity(delta: Int) {
        val current = _uiState.value.partPrice ?: return
        val next = (current.quantity + delta).coerceAtLeast(1)
        if (next == current.quantity) return
        _uiState.update { it.copy(partPrice = current.copy(quantity = next, isLoading = true)) }
        val part = findPartByIdInState(current.partId) ?: return
        refreshPartPrice(part.publicId.ifBlank { part.id }, next)
    }

    private fun refreshPartPrice(productPublicId: String, quantity: Int) {
        viewModelScope.launch {
            val result = repository.fetchProductPrice(productPublicId, quantity)
            _uiState.update { state ->
                val current = state.partPrice ?: return@update state
                result.fold(
                    onSuccess = { price ->
                        state.copy(partPrice = current.copy(price = price, isLoading = false, errorMessage = null))
                    },
                    onFailure = { error ->
                        state.copy(
                            partPrice = current.copy(
                                isLoading = false,
                                errorMessage = KarsysErrorMapper.formatUserMessage(error, timeZone)
                            )
                        )
                    }
                )
            }
        }
    }

    fun selectCategory(category: PartCategory) {
        _uiState.update { it.copy(activeCategory = category) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toastMessage = null, toastTone = ToastTone.INFO) }
    }

    fun closeModal() {
        val restoredAssistant = restoredAssistantModalAfterDetail()
        _uiState.update {
            it.copy(
                activeModal = restoredAssistant ?: KarsysActiveModal.None,
                authErrorMessage = null,
                authFieldErrors = emptyMap(),
                authNotice = null,
                addVehicleVariantError = null,
                addVehicleFieldErrors = emptyMap(),
                deliveryAddressError = null,
                serverUrlError = null,
                profileForm = null,
                orderDetailState = null,
                repeatDraftCheckout = null,
                quoteConvertCheckout = null
            )
        }
    }

    private fun restoredAssistantModalAfterDetail(): KarsysActiveModal.Assistant? {
        val current = _uiState.value.activeModal as? KarsysActiveModal.PartDetail ?: return null
        val response = lastAssistantResponse ?: return null
        val belongsToAssistant = _uiState.value.assistantParts.any {
            it.id == current.partId || it.publicId == current.partId
        }
        if (!belongsToAssistant) return null
        return KarsysActiveModal.Assistant(
            mode = AssistantInputMode.TEXT,
            stage = AssistantStage.RESULTS,
            response = response,
            draftText = lastAssistantQueryText,
            confirmedProductId = confirmedAssistantProductId
        )
    }

    // =========================================================================
    // Configuración de Servidor Backend (/ready)
    // =========================================================================

    fun openServerConfigModal() {
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.ServerConfig,
                serverUrlError = null
            )
        }
    }

    fun clearServerUrlError() {
        _uiState.update { it.copy(serverUrlError = null) }
    }

    fun updateServerUrlAndTest(rawUrl: String) {
        val validationErrors = KarsysFormValidators.validateServerUrl(rawUrl)
        val urlError = validationErrors[KarsysFormValidators.FIELD_SERVER_URL]
        if (urlError != null) {
            _uiState.update { it.copy(serverUrlError = urlError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingServer = true, serverUrlError = null) }
            val normalized = repository.setServerBaseUrl(rawUrl)
            val reachable = try {
                repository.checkServerReadiness()
            } catch (_: Throwable) {
                false
            }
            _uiState.update {
                it.copy(
                    serverBaseUrl = normalized,
                    serverReachable = reachable,
                    isCheckingServer = false,
                    serverUrlError = if (reachable) null else KarsysErrorMapper.MESSAGE_NETWORK,
                    activeModal = if (reachable) KarsysActiveModal.None else KarsysActiveModal.ServerConfig,
                    toastMessage = if (reachable) {
                        "Servidor conectado correctamente."
                    } else {
                        KarsysErrorMapper.MESSAGE_NETWORK
                    },
                    toastTone = if (reachable) ToastTone.SUCCESS else ToastTone.ERROR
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
                        toastMessage = "Sin conexión a internet",
                        toastTone = ToastTone.ERROR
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

    /**
     * Al recuperar conexión refresca catálogo y tasa. Los pedidos siguen pendientes en el
     * dispositivo hasta que existan los pedidos en línea (GC-05).
     */
    suspend fun syncPendingOrdersAndRefresh() {
        val currentState = _uiState.value
        if (!currentState.isNetworkConnected) return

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
        val latestState = _uiState.value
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
                backendCategories = mappedCategories ?: state.backendCategories,
                currentBcvRate = remoteBootstrap?.rate?.rateValue,
                rateEffectiveDateLabel = remoteBootstrap?.rate?.effectiveDate?.let(::formatRateDate),
                rateFromCache = remoteBootstrap?.rate?.fromCache == true,
                catalogAvailable = remoteBootstrap?.catalogAvailable ?: state.catalogAvailable
            )
        }

        if (!_uiState.value.isGuest) {
            refreshRemoteOrdersInternal(silent = true)
            refreshRemotePurchaseHistoryInternal(silent = true)
        }
    }

    // =========================================================================
    // Filtrado Vehicular y Gestión de "Mis Vehículos" (RN-01)
    // =========================================================================

    fun openVehiclePickerModal() {
        _uiState.update { it.copy(activeModal = KarsysActiveModal.VehiclePicker) }
    }

    fun selectVehicleBrand(brand: VehicleOptionDto) {
        _uiState.update {
            it.copy(
                vehicleSelector = it.vehicleSelector.copy(
                    selectedBrand = brand,
                    selectedModel = null,
                    selectedYear = null,
                    models = emptyList(),
                    years = emptyList(),
                    isLoading = true
                )
            )
        }
        viewModelScope.launch {
            val models = repository.fetchVehicleModels(brand.id).getOrDefault(emptyList())
            _uiState.update { state ->
                if (state.vehicleSelector.selectedBrand?.id != brand.id) state
                else state.copy(
                    vehicleSelector = state.vehicleSelector.copy(models = models, isLoading = false)
                )
            }
        }
    }

    fun selectVehicleModel(model: VehicleOptionDto) {
        _uiState.update {
            it.copy(
                vehicleSelector = it.vehicleSelector.copy(
                    selectedModel = model,
                    selectedYear = null,
                    years = emptyList(),
                    isLoading = true
                )
            )
        }
        viewModelScope.launch {
            val years = repository.fetchVehicleYears(model.id).getOrDefault(emptyList())
            _uiState.update { state ->
                if (state.vehicleSelector.selectedModel?.id != model.id) state
                else state.copy(
                    vehicleSelector = state.vehicleSelector.copy(years = years, isLoading = false)
                )
            }
        }
    }

    fun selectVehicleYear(year: Int) {
        _uiState.update {
            it.copy(vehicleSelector = it.vehicleSelector.copy(selectedYear = year))
        }
    }

    fun applySelectedVehicle() {
        val selector = _uiState.value.vehicleSelector
        val brand = selector.selectedBrand ?: return
        val model = selector.selectedModel ?: return
        val year = selector.selectedYear ?: return
        val filter = ActiveVehicleFilter(
            source = VehicleFilterSource.QUICK,
            brand = brand.name,
            model = model.name,
            year = year,
            brandId = brand.id,
            modelId = model.id
        )
        _uiState.update {
            it.copy(
                activeVehicleFilter = filter,
                vehicleSearchParts = null,
                pendingVariantPrompt = null,
                activeModal = KarsysActiveModal.None,
                toastMessage = "Filtrando para ${filter.fullReferenceLabel}",
                toastTone = ToastTone.INFO
            )
        }
        triggerRemoteVehicleSearch(filter = filter, determinantValue = null)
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
                toastMessage = "Filtrando para ${filter.fullReferenceLabel}",
                toastTone = ToastTone.INFO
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
                toastMessage = "Filtrando por ${saved.brand} ${saved.model} ${saved.year}",
                toastTone = ToastTone.INFO
            )
        }
        triggerRemoteVehicleSearch(filter = filter, determinantValue = null)
    }

    fun resolveVehicleSearchVariantPrompt(option: VariantPromptOption) {
        val currentFilter = _uiState.value.activeVehicleFilter ?: return
        val prompt = _uiState.value.pendingVariantPrompt ?: return

        if (prompt.field == "carId") {
            val updatedFilter = currentFilter.copy(
                carId = option.value,
                variantValue = option.label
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
                VehicleSearchRequest(
                    brandId = brandId,
                    modelId = modelId,
                    year = filter.year,
                    carId = filter.carId,
                    categoryId = null,
                    determinantValue = determinantValue
                )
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
                    val mapped = outcome.items.map { dto ->
                        val existing = _uiState.value.partsCatalog.firstOrNull { it.publicId == dto.id }
                        dto.toPartItem(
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
                toastMessage = "Mostrando todos los productos",
                toastTone = ToastTone.INFO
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
            val syncedVehicle = newVehicle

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
                        brandId = filter.brandId ?: spec?.brandId,
                        modelId = filter.modelId ?: spec?.modelId,
                        carId = syncedVehicle.carId
                    ),
                    toastMessage = "${syncedVehicle.brand} ${syncedVehicle.model} guardado en Mis Vehículos",
                    toastTone = ToastTone.SUCCESS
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
                addVehicleVariantError = null,
                addVehicleFieldErrors = emptyMap()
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
        val fieldErrors = KarsysFormValidators.validateVehicle(
            variantName = spec.variantName,
            variantValue = variantValue,
            plate = plate
        )
        if (fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    addVehicleFieldErrors = fieldErrors,
                    addVehicleVariantError = fieldErrors[KarsysFormValidators.FIELD_VARIANT]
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

            val saved = localVehicle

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
                    addVehicleFieldErrors = emptyMap(),
                    toastMessage = "$brand $model $year guardado en Mis Vehículos",
                    toastTone = ToastTone.SUCCESS
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    fun clearAddVehicleVariantError() {
        clearAddVehicleFieldError(KarsysFormValidators.FIELD_VARIANT)
    }

    fun clearAddVehicleFieldError(field: String) {
        _uiState.update { state ->
            val updatedErrors = state.addVehicleFieldErrors - field
            state.copy(
                addVehicleFieldErrors = updatedErrors,
                addVehicleVariantError = updatedErrors[KarsysFormValidators.FIELD_VARIANT]
            )
        }
    }

    fun deleteSavedVehicle(vehiclePublicId: String) {
        val target = _uiState.value.savedVehicles.firstOrNull { it.publicId == vehiclePublicId }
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
                    vehicleSearchParts = if (updatedFilter == null) null else state.vehicleSearchParts,
                    toastMessage = "Eliminado de Mis Vehículos",
                    toastTone = ToastTone.INFO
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
                    toastMessage = "Variante confirmada: $variantValue",
                    toastTone = ToastTone.SUCCESS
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
        if (!quotesEnabled) {
            _uiState.update {
                it.copy(
                    toastMessage = "Cotizaciones disponibles próximamente",
                    toastTone = ToastTone.INFO
                )
            }
            return
        }
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        if (_uiState.value.isGuest) {
            val publicId = pendingQuoteIdFor(partId)
            _uiState.update {
                it.copy(
                    pendingQuotePublicId = publicId,
                    pendingQuotePartId = partId
                )
            }
            openAuthModal(pendingAction = PendingAuthAction.REQUEST_QUOTE)
            return
        }
        submitQuoteRequest(part, partId)
    }

    fun openQuotes() {
        if (!quotesEnabled) return
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.Quotes,
                quotesState = it.quotesState.copy(isLoading = true)
            )
        }
        viewModelScope.launch { refreshQuotesIntoState() }
    }

    fun openQuoteDetail(publicId: String) {
        _uiState.update { it.copy(activeModal = KarsysActiveModal.QuoteDetail(publicId)) }
        viewModelScope.launch {
            repository.loadQuote(publicId).onSuccess { quote ->
                _uiState.update { state ->
                    state.copy(quotesState = state.quotesState.copy(quotes = upsertQuote(state.quotesState.quotes, quote)))
                }
            }
        }
    }

    fun convertQuote(publicId: String) {
        if (!quotesEnabled) return
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        _uiState.update { it.copy(quotesState = it.quotesState.copy(busyQuoteId = publicId)) }
        viewModelScope.launch {
            val result = repository.convertQuote(publicId)
            val error = result.exceptionOrNull()
            if (error is KarsysGraphQlException && error.requote) {
                _uiState.update {
                    it.copy(
                        activeModal = KarsysActiveModal.Quotes,
                        quotesState = it.quotesState.copy(
                            busyQuoteId = null,
                            requoteOfferFor = publicId
                        )
                    )
                }
                return@launch
            }
            result.fold(
                onSuccess = { quote ->
                    _uiState.update { state ->
                        state.copy(
                            quotesState = state.quotesState.copy(
                                quotes = upsertQuote(state.quotesState.quotes, quote),
                                busyQuoteId = null,
                                requoteOfferFor = null
                            ),
                            toastMessage = "Cotización ${quote.orderNumber} confirmada como pedido.",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update {
                        it.copy(
                            quotesState = it.quotesState.copy(busyQuoteId = null),
                            toastMessage = KarsysErrorMapper.formatUserMessage(failure, timeZone),
                            toastTone = ToastTone.ERROR
                        )
                    }
                }
            )
        }
    }

    fun requoteQuote(publicId: String) {
        if (!quotesEnabled) return
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        _uiState.update { it.copy(quotesState = it.quotesState.copy(busyQuoteId = publicId)) }
        viewModelScope.launch {
            repository.requote(publicId).fold(
                onSuccess = { quote ->
                    _uiState.update { state ->
                        state.copy(
                            quotesState = state.quotesState.copy(
                                quotes = listOf(quote) + state.quotesState.quotes.filterNot { it.publicId == quote.publicId },
                                busyQuoteId = null,
                                requoteOfferFor = null
                            ),
                            activeModal = KarsysActiveModal.Quotes,
                            toastMessage = "Cotización ${quote.orderNumber} solicitada. Vigente hasta ${formatQuoteValidUntil(quote.validUntil)}.",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update {
                        it.copy(
                            quotesState = it.quotesState.copy(busyQuoteId = null),
                            toastMessage = KarsysErrorMapper.formatUserMessage(failure, timeZone),
                            toastTone = ToastTone.ERROR
                        )
                    }
                }
            )
        }
    }

    fun dismissRequoteOffer() {
        _uiState.update { it.copy(quotesState = it.quotesState.copy(requoteOfferFor = null)) }
    }

    /**
     * Abre el formulario de entrega (retiro o despacho) para convertir una cotización vigente
     * mediante `placeOrder(quotePublicId)` (`GC-05`).
     */
    fun openConvertQuoteCheckout(quotePublicId: String) {
        if (!quotesEnabled) return
        val quote = _uiState.value.quotesState.quotes.firstOrNull { it.publicId == quotePublicId } ?: return
        val customer = _uiState.value.customer
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.ConvertQuoteCheckout(quotePublicId),
                quoteConvertCheckout = QuoteConvertCheckoutState(
                    quotePublicId = quotePublicId,
                    orderNumber = quote.orderNumber,
                    deliveryMode = DeliveryMode.STORE_PICKUP,
                    deliveryAddress = customer?.address.orEmpty(),
                    authorizedReceiver = customer?.name.orEmpty()
                )
            )
        }
    }

    fun selectQuoteConvertDeliveryMode(mode: DeliveryMode) {
        _uiState.update { state ->
            val current = state.quoteConvertCheckout ?: return@update state
            state.copy(
                quoteConvertCheckout = current.copy(
                    deliveryMode = mode,
                    fieldErrors = if (mode == DeliveryMode.STORE_PICKUP) emptyMap() else current.fieldErrors
                )
            )
        }
    }

    fun updateQuoteConvertDeliveryAddress(address: String) {
        _uiState.update { state ->
            val current = state.quoteConvertCheckout ?: return@update state
            state.copy(
                quoteConvertCheckout = current.copy(
                    deliveryAddress = address,
                    fieldErrors = current.fieldErrors - KarsysFormValidators.FIELD_ADDRESS
                )
            )
        }
    }

    fun updateQuoteConvertAuthorizedReceiver(receiver: String) {
        _uiState.update { state ->
            val current = state.quoteConvertCheckout ?: return@update state
            state.copy(
                quoteConvertCheckout = current.copy(
                    authorizedReceiver = receiver,
                    fieldErrors = current.fieldErrors - KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER
                )
            )
        }
    }

    fun submitConvertQuoteCheckout() {
        if (!quotesEnabled) return
        val checkout = _uiState.value.quoteConvertCheckout ?: return
        if (checkout.isSubmitting) return
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }

        val validationErrors = KarsysFormValidators.validateDeliveryDetails(
            deliveryMode = checkout.deliveryMode,
            address = checkout.deliveryAddress,
            authorizedReceiver = checkout.authorizedReceiver
        )
        if (validationErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(quoteConvertCheckout = checkout.copy(fieldErrors = validationErrors))
            }
            return
        }

        _uiState.update {
            it.copy(
                quoteConvertCheckout = checkout.copy(isSubmitting = true, fieldErrors = emptyMap()),
                quotesState = it.quotesState.copy(busyQuoteId = checkout.quotePublicId)
            )
        }

        viewModelScope.launch {
            val request = PlaceOrderRequest(
                quotePublicId = checkout.quotePublicId,
                deliveryMode = checkout.deliveryMode,
                deliveryAddress = checkout.deliveryAddress.trim().takeIf { checkout.deliveryMode == DeliveryMode.DISPATCH },
                authorizedReceiver = checkout.authorizedReceiver.trim().takeIf { checkout.deliveryMode == DeliveryMode.DISPATCH }
            )
            val result = repository.placeOrder(request)
            val error = result.exceptionOrNull()
            if (error is KarsysGraphQlException && error.requote) {
                _uiState.update {
                    it.copy(
                        activeModal = KarsysActiveModal.Quotes,
                        quoteConvertCheckout = null,
                        quotesState = it.quotesState.copy(
                            busyQuoteId = null,
                            requoteOfferFor = checkout.quotePublicId
                        )
                    )
                }
                return@launch
            }
            result.fold(
                onSuccess = { placed ->
                    _uiState.update {
                        it.copy(
                            quoteConvertCheckout = null,
                            activeModal = KarsysActiveModal.None,
                            activeTab = KarsysBottomTab.ORDERS,
                            quotesState = it.quotesState.copy(
                                busyQuoteId = null,
                                requoteOfferFor = null
                            ),
                            toastMessage = "Pedido ${placed.orderNumber} confirmado desde cotización.",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                    launch { refreshQuotesIntoState() }
                    launch { refreshRemoteOrdersInternal(silent = true) }
                },
                onFailure = { failure ->
                    val uiError = KarsysErrorMapper.map(failure, timeZone)
                    val mappedField = KarsysFormValidators.normalizeOrderField(uiError.field)
                    _uiState.update { state ->
                        val current = state.quoteConvertCheckout
                        if (current != null && mappedField != null && uiError.code == "VAL-001") {
                            state.copy(
                                quoteConvertCheckout = current.copy(
                                    isSubmitting = false,
                                    fieldErrors = mapOf(mappedField to uiError.message)
                                ),
                                quotesState = state.quotesState.copy(busyQuoteId = null)
                            )
                        } else {
                            state.copy(
                                quoteConvertCheckout = current?.copy(isSubmitting = false),
                                quotesState = state.quotesState.copy(busyQuoteId = null),
                                toastMessage = uiError.message,
                                toastTone = ToastTone.ERROR
                            )
                        }
                    }
                }
            )
        }
    }

    private fun submitQuoteRequest(part: PartItem, partId: String) {
        val quantity = _uiState.value.partPrice?.takeIf { it.partId == partId }?.quantity ?: 1
        val publicId = pendingQuoteIdFor(partId)
        _uiState.update { it.copy(pendingQuotePublicId = publicId, pendingQuotePartId = partId) }
        viewModelScope.launch {
            val productId = part.publicId.ifBlank { part.id }
            repository.requestQuote(publicId, listOf(QuoteLineRequest(productId, quantity))).fold(
                onSuccess = { quote ->
                    _uiState.update { state ->
                        state.copy(
                            pendingQuotePublicId = null,
                            pendingQuotePartId = null,
                            quotesState = state.quotesState.copy(
                                quotes = listOf(quote) + state.quotesState.quotes.filterNot { it.publicId == quote.publicId }
                            ),
                            toastMessage = "Cotización ${quote.orderNumber} solicitada. Vigente hasta ${formatQuoteValidUntil(quote.validUntil)}.",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                },
                onFailure = { failure ->
                    val keepId = failure is KarsysNetworkException
                    _uiState.update {
                        it.copy(
                            pendingQuotePublicId = if (keepId) publicId else null,
                            pendingQuotePartId = if (keepId) partId else null,
                            toastMessage = KarsysErrorMapper.formatUserMessage(failure, timeZone),
                            toastTone = ToastTone.ERROR
                        )
                    }
                }
            )
        }
    }

    private suspend fun refreshQuotesIntoState() {
        repository.loadMyQuotes().fold(
            onSuccess = { snapshot ->
                _uiState.update {
                    it.copy(
                        quotesState = it.quotesState.copy(
                            quotes = snapshot.quotes,
                            updatedAtLabel = formatProfileUpdatedAt(snapshot.updatedAtEpochMillis),
                            fromCache = snapshot.fromCache,
                            isLoading = false
                        )
                    )
                }
            },
            onFailure = { failure ->
                _uiState.update {
                    it.copy(
                        quotesState = it.quotesState.copy(isLoading = false),
                        toastMessage = KarsysErrorMapper.formatUserMessage(failure, timeZone),
                        toastTone = ToastTone.ERROR
                    )
                }
            }
        )
    }

    private fun pendingQuoteIdFor(partId: String): String {
        val state = _uiState.value
        val kept = state.pendingQuotePublicId
        return if (kept != null && state.pendingQuotePartId == partId) kept else UuidV7Generator.generate()
    }

    private fun upsertQuote(quotes: List<Quote>, quote: Quote): List<Quote> {
        val index = quotes.indexOfFirst { it.publicId == quote.publicId }
        return if (index < 0) listOf(quote) + quotes else quotes.toMutableList().also { it[index] = quote }
    }

    private fun formatQuoteValidUntil(raw: String?): String {
        if (raw.isNullOrBlank()) return "sin fecha"
        return runCatching {
            val parsed = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw.take(19))
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).apply {
                this.timeZone = timeZone
            }.format(parsed!!)
        }.getOrDefault(raw)
    }

    fun addPartToCart(partId: String) {
        val state = _uiState.value
        val part = findPartByIdInState(partId) ?: return
        if (!part.isAvailable) return
        val livePrice = state.partPrice?.takeIf { it.partId == partId }?.price
        if (part.quoteRequired || livePrice?.quoteRequired == true) {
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
                    ),
                    toastTone = ToastTone.ERROR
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
                toastMessage = "Agregado: ${part.name}",
                toastTone = ToastTone.SUCCESS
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
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.QuickOrder,
                deliveryAddressError = null
            )
        }
    }

    fun selectDeliveryMode(mode: DeliveryMode) {
        _uiState.update {
            it.copy(
                selectedDeliveryMode = mode,
                deliveryAddressError = if (mode == DeliveryMode.DISPATCH) it.deliveryAddressError else null
            )
        }
    }

    fun updateDeliveryAddress(address: String) {
        _uiState.update {
            it.copy(
                deliveryAddress = address,
                deliveryAddressError = null
            )
        }
    }

    fun submitQuickOrder() {
        val current = _uiState.value
        if (current.cartItems.isEmpty()) return

        val addressErrors = KarsysFormValidators.validateDeliveryAddress(
            deliveryMode = current.selectedDeliveryMode,
            address = current.deliveryAddress
        )
        val addressError = addressErrors[KarsysFormValidators.FIELD_ADDRESS]
        if (addressError != null) {
            _uiState.update { it.copy(deliveryAddressError = addressError) }
            return
        }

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
        val rateDecimal = current.currentBcvRate?.toBigDecimalOrNull()
        val totalVes = if (rateDecimal == null) {
            ""
        } else {
            (totalUsd.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                .multiply(rateDecimal)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString()
        }

        val finalOrder = SalesOrder(
            sequenceNumber = nextSeq,
            publicId = orderPublicId,
            label = orderLabel,
            createdAtLabel = createdAt,
            vehicleReference = current.cartContextLabel,
            deliveryMode = current.selectedDeliveryMode,
            itemsSummary = itemsSummary,
            totalUsd = totalUsd,
            rateSnapshot = current.currentBcvRate.orEmpty(),
            status = OrderSyncStatus.PENDING_OFFLINE,
            orderNumber = orderNumber,
            deliveryAddress = current.deliveryAddress.trim(),
            totalVes = totalVes,
            lines = current.cartItems
        )

        val newRepeat = RepeatPurchaseRecord(
            id = "rep-${orderPublicId.takeLast(8)}",
            dateLabel = "Hoy",
            vehicleLabel = current.cartContextLabel,
            items = current.cartItems
        )

        val toast = "$orderLabel guardado como pendiente"

        _uiState.update { state ->
            state.copy(
                orders = listOf(finalOrder) + state.orders,
                repeatHistory = listOf(newRepeat) + state.repeatHistory,
                cartItems = emptyList(),
                deliveryAddress = "",
                deliveryAddressError = null,
                activeModal = KarsysActiveModal.None,
                activeTab = KarsysBottomTab.ORDERS,
                toastMessage = toast,
                toastTone = ToastTone.SUCCESS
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
                    toastMessage = "Pedido cancelado",
                    toastTone = ToastTone.INFO
                )
            }
            persistCurrentCustomerWorkspace()
        }
    }

    // =========================================================================
    // Pedidos en Línea, Seguimiento, Cancelación, Comprobante FC y Recompra (GC-05, GC-06, GC-08, GC-09, AF-06)
    // =========================================================================

    fun refreshRemoteOrders(silent: Boolean = false) {
        if (_uiState.value.isGuest) return
        viewModelScope.launch {
            refreshRemoteOrdersInternal(silent = silent)
        }
    }

    fun selectRemoteOrderStatusFilter(status: CustomerOrderStatus?) {
        _uiState.update {
            it.copy(remoteOrdersState = it.remoteOrdersState.copy(statusFilter = status))
        }
    }

    fun openRemoteOrderDetail(publicId: String) {
        val cached = _uiState.value.remoteOrdersState.orders.firstOrNull { it.publicId == publicId }
        val isOffline = _uiState.value.isOffline
        if (cached == null && isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión para consultar este pedido.",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.RemoteOrderDetail(publicId),
                orderDetailState = OrderDetailState(
                    order = cached,
                    isLoading = !isOffline
                )
            )
        }
        if (isOffline) return

        viewModelScope.launch {
            repository.loadMyOrder(publicId).fold(
                onSuccess = { fresh ->
                    _uiState.update { state ->
                        val activeDetail = state.orderDetailState
                        state.copy(
                            remoteOrdersState = state.remoteOrdersState.copy(
                                orders = upsertRemoteOrder(state.remoteOrdersState.orders, fresh)
                            ),
                            orderDetailState = if (state.activeModal == KarsysActiveModal.RemoteOrderDetail(publicId)) {
                                (activeDetail ?: OrderDetailState()).copy(
                                    order = fresh,
                                    isLoading = false
                                )
                            } else {
                                activeDetail
                            }
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update { state ->
                        val activeDetail = state.orderDetailState
                        val keepCached = activeDetail?.order != null
                        state.copy(
                            orderDetailState = activeDetail?.copy(isLoading = false),
                            activeModal = if (keepCached) state.activeModal else KarsysActiveModal.None,
                            toastMessage = if (keepCached && isUnconfiguredRemoteError(failure)) {
                                state.toastMessage
                            } else {
                                KarsysErrorMapper.formatUserMessage(failure, timeZone)
                            },
                            toastTone = if (keepCached && isUnconfiguredRemoteError(failure)) {
                                state.toastTone
                            } else {
                                ToastTone.ERROR
                            }
                        )
                    }
                }
            )
        }
    }

    fun loadReceiptForOpenOrder(salePublicId: String) {
        val currentDetail = _uiState.value.orderDetailState ?: return
        if (currentDetail.isLoadingReceipt) return
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    orderDetailState = currentDetail.copy(
                        receiptErrorMessage = "Requiere conexión para consultar el comprobante FC."
                    )
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                orderDetailState = currentDetail.copy(
                    isLoadingReceipt = true,
                    receiptErrorMessage = null
                )
            )
        }
        viewModelScope.launch {
            repository.loadMyReceipt(salePublicId).fold(
                onSuccess = { receipt ->
                    _uiState.update { state ->
                        val detail = state.orderDetailState ?: return@update state
                        state.copy(
                            orderDetailState = detail.copy(
                                receipt = receipt,
                                isLoadingReceipt = false,
                                receiptErrorMessage = null
                            )
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update { state ->
                        val detail = state.orderDetailState ?: return@update state
                        state.copy(
                            orderDetailState = detail.copy(
                                isLoadingReceipt = false,
                                receiptErrorMessage = KarsysErrorMapper.formatUserMessage(failure, timeZone)
                            )
                        )
                    }
                }
            )
        }
    }

    fun openCancelRemoteOrderModal(publicId: String, orderNumber: String) {
        _uiState.update {
            it.copy(activeModal = KarsysActiveModal.CancelRemoteOrder(publicId, orderNumber))
        }
    }

    fun confirmRemoteOrderCancellation(publicId: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión para cancelar el pedido.",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        _uiState.update { state ->
            state.copy(
                remoteOrdersState = state.remoteOrdersState.copy(busyOrderPublicId = publicId),
                orderDetailState = state.orderDetailState?.copy(isCancelling = true)
            )
        }
        viewModelScope.launch {
            repository.cancelMyOrder(publicId).fold(
                onSuccess = { cancelled ->
                    _uiState.update { state ->
                        state.copy(
                            remoteOrdersState = state.remoteOrdersState.copy(
                                orders = upsertRemoteOrder(state.remoteOrdersState.orders, cancelled),
                                busyOrderPublicId = null
                            ),
                            orderDetailState = null,
                            activeModal = KarsysActiveModal.None,
                            toastMessage = "Pedido ${cancelled.orderNumber} cancelado.",
                            toastTone = ToastTone.INFO
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update { state ->
                        state.copy(
                            remoteOrdersState = state.remoteOrdersState.copy(busyOrderPublicId = null),
                            orderDetailState = state.orderDetailState?.copy(isCancelling = false),
                            toastMessage = KarsysErrorMapper.formatUserMessage(failure, timeZone),
                            toastTone = ToastTone.ERROR
                        )
                    }
                }
            )
        }
    }

    fun refreshRemotePurchaseHistory(silent: Boolean = false) {
        if (_uiState.value.isGuest) return
        viewModelScope.launch {
            refreshRemotePurchaseHistoryInternal(silent = silent)
        }
    }

    fun openRepeatPurchaseDraft(item: PurchaseHistoryItem) {
        val qty = normalizeRepeatQuantity(item.lastQty)
        openRepeatDraftInternal(
            sourceTitle = item.name,
            lines = listOf(OrderLineInputRequest(productId = item.productId, quantity = qty)),
            initialDeliveryMode = DeliveryMode.STORE_PICKUP,
            initialAddress = _uiState.value.customer?.address.orEmpty(),
            initialReceiver = _uiState.value.customer?.name.orEmpty()
        )
    }

    fun openRepeatOrderDraft(order: CustomerOrder) {
        val lines = order.lines.map {
            OrderLineInputRequest(
                productId = it.productId,
                quantity = normalizeRepeatQuantity(it.qty)
            )
        }
        if (lines.isEmpty()) {
            _uiState.update {
                it.copy(
                    toastMessage = "Este pedido no tiene líneas disponibles para repetir.",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        openRepeatDraftInternal(
            sourceTitle = "Repetir ${order.orderNumber}",
            lines = lines,
            initialDeliveryMode = order.deliveryType,
            initialAddress = order.deliveryAddress?.takeIf { it.isNotBlank() }
                ?: _uiState.value.customer?.address.orEmpty(),
            initialReceiver = order.authorizedReceiver?.takeIf { it.isNotBlank() }
                ?: _uiState.value.customer?.name.orEmpty()
        )
    }

    fun updateRepeatDraftLineQuantity(productId: String, delta: Int) {
        val current = _uiState.value.repeatDraftCheckout ?: return
        if (current.isLoadingDraft || current.isSubmitting) return
        val updatedLines = current.requestedLines.mapNotNull { line ->
            if (line.productId != productId) {
                line
            } else {
                val numeric = (line.quantity.toBigDecimalOrNull()?.toInt() ?: 1) + delta
                when {
                    numeric > 0 -> line.copy(quantity = numeric.toString())
                    current.requestedLines.size > 1 -> null
                    else -> line.copy(quantity = "1")
                }
            }
        }
        if (updatedLines == current.requestedLines) return
        _uiState.update {
            it.copy(
                repeatDraftCheckout = current.copy(
                    requestedLines = updatedLines,
                    isLoadingDraft = true,
                    errorMessage = null
                )
            )
        }
        viewModelScope.launch { fetchRepeatOrderDraft(updatedLines) }
    }

    fun selectRepeatDraftDeliveryMode(mode: DeliveryMode) {
        _uiState.update { state ->
            val current = state.repeatDraftCheckout ?: return@update state
            state.copy(
                repeatDraftCheckout = current.copy(
                    deliveryMode = mode,
                    fieldErrors = if (mode == DeliveryMode.STORE_PICKUP) emptyMap() else current.fieldErrors
                )
            )
        }
    }

    fun updateRepeatDraftDeliveryAddress(address: String) {
        _uiState.update { state ->
            val current = state.repeatDraftCheckout ?: return@update state
            state.copy(
                repeatDraftCheckout = current.copy(
                    deliveryAddress = address,
                    fieldErrors = current.fieldErrors - KarsysFormValidators.FIELD_ADDRESS
                )
            )
        }
    }

    fun updateRepeatDraftAuthorizedReceiver(receiver: String) {
        _uiState.update { state ->
            val current = state.repeatDraftCheckout ?: return@update state
            state.copy(
                repeatDraftCheckout = current.copy(
                    authorizedReceiver = receiver,
                    fieldErrors = current.fieldErrors - KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER
                )
            )
        }
    }

    fun submitRepeatOrderDraft() {
        val checkout = _uiState.value.repeatDraftCheckout ?: return
        if (checkout.isSubmitting || checkout.isLoadingDraft) return
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión para confirmar el pedido.",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        val draft = checkout.draft
        if (draft == null || draft.lines.isEmpty()) {
            _uiState.update {
                it.copy(
                    repeatDraftCheckout = checkout.copy(
                        errorMessage = "No hay repuestos disponibles para confirmar."
                    )
                )
            }
            return
        }
        if (!draft.allInStock) {
            _uiState.update {
                it.copy(
                    repeatDraftCheckout = checkout.copy(
                        errorMessage = "Ajusta o retira los repuestos sin disponibilidad antes de confirmar."
                    )
                )
            }
            return
        }

        val validationErrors = KarsysFormValidators.validateDeliveryDetails(
            deliveryMode = checkout.deliveryMode,
            address = checkout.deliveryAddress,
            authorizedReceiver = checkout.authorizedReceiver
        )
        if (validationErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(repeatDraftCheckout = checkout.copy(fieldErrors = validationErrors))
            }
            return
        }

        val publicId = checkout.pendingOrderPublicId ?: UuidV7Generator.generate()
        _uiState.update {
            it.copy(
                repeatDraftCheckout = checkout.copy(
                    pendingOrderPublicId = publicId,
                    isSubmitting = true,
                    fieldErrors = emptyMap(),
                    errorMessage = null
                )
            )
        }

        viewModelScope.launch {
            val request = PlaceOrderRequest(
                publicId = publicId,
                lines = draft.lines.map { OrderLineInputRequest(productId = it.productId, quantity = it.qty) },
                deliveryMode = checkout.deliveryMode,
                deliveryAddress = checkout.deliveryAddress.trim().takeIf { checkout.deliveryMode == DeliveryMode.DISPATCH },
                authorizedReceiver = checkout.authorizedReceiver.trim().takeIf { checkout.deliveryMode == DeliveryMode.DISPATCH }
            )
            repository.placeOrder(request).fold(
                onSuccess = { placed ->
                    _uiState.update {
                        it.copy(
                            repeatDraftCheckout = null,
                            activeModal = KarsysActiveModal.None,
                            activeTab = KarsysBottomTab.ORDERS,
                            toastMessage = "Pedido ${placed.orderNumber} confirmado.",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                    launch { refreshRemoteOrdersInternal(silent = true) }
                    launch { refreshRemotePurchaseHistoryInternal(silent = true) }
                },
                onFailure = { failure ->
                    val keepId = failure is KarsysNetworkException
                    val uiError = KarsysErrorMapper.map(failure, timeZone)
                    val mappedField = KarsysFormValidators.normalizeOrderField(uiError.field)
                    _uiState.update { state ->
                        val current = state.repeatDraftCheckout ?: return@update state
                        if (mappedField != null && uiError.code == "VAL-001") {
                            state.copy(
                                repeatDraftCheckout = current.copy(
                                    pendingOrderPublicId = if (keepId) publicId else null,
                                    isSubmitting = false,
                                    fieldErrors = mapOf(mappedField to uiError.message)
                                )
                            )
                        } else {
                            state.copy(
                                repeatDraftCheckout = current.copy(
                                    pendingOrderPublicId = if (keepId) publicId else null,
                                    isSubmitting = false,
                                    errorMessage = uiError.message
                                ),
                                toastMessage = uiError.message,
                                toastTone = ToastTone.ERROR
                            )
                        }
                    }
                }
            )
        }
    }

    private fun openRepeatDraftInternal(
        sourceTitle: String,
        lines: List<OrderLineInputRequest>,
        initialDeliveryMode: DeliveryMode,
        initialAddress: String,
        initialReceiver: String
    ) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = "Requiere conexión para calcular precios vigentes.",
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                activeModal = KarsysActiveModal.RepeatOrderDraft,
                orderDetailState = null,
                repeatDraftCheckout = RepeatDraftCheckoutState(
                    sourceTitle = sourceTitle,
                    requestedLines = lines,
                    pendingOrderPublicId = UuidV7Generator.generate(),
                    isLoadingDraft = true,
                    deliveryMode = initialDeliveryMode,
                    deliveryAddress = initialAddress,
                    authorizedReceiver = initialReceiver
                )
            )
        }
        viewModelScope.launch { fetchRepeatOrderDraft(lines) }
    }

    private suspend fun fetchRepeatOrderDraft(lines: List<OrderLineInputRequest>) {
        repository.loadOrderDraft(lines).fold(
            onSuccess = { draft ->
                _uiState.update { state ->
                    val current = state.repeatDraftCheckout ?: return@update state
                    state.copy(
                        repeatDraftCheckout = current.copy(
                            draft = draft,
                            isLoadingDraft = false,
                            errorMessage = null
                        )
                    )
                }
            },
            onFailure = { failure ->
                val message = KarsysErrorMapper.formatUserMessage(failure, timeZone)
                _uiState.update { state ->
                    val current = state.repeatDraftCheckout ?: return@update state
                    state.copy(
                        repeatDraftCheckout = current.copy(
                            isLoadingDraft = false,
                            errorMessage = message
                        ),
                        toastMessage = message,
                        toastTone = ToastTone.ERROR
                    )
                }
            }
        )
    }

    private suspend fun refreshRemoteOrdersInternal(silent: Boolean) {
        _uiState.update {
            it.copy(remoteOrdersState = it.remoteOrdersState.copy(isLoading = true, errorMessage = null))
        }
        repository.loadMyOrders().fold(
            onSuccess = { snapshot ->
                _uiState.update {
                    it.copy(
                        remoteOrdersState = it.remoteOrdersState.copy(
                            orders = snapshot.orders,
                            updatedAtLabel = formatProfileUpdatedAt(snapshot.updatedAtEpochMillis),
                            fromCache = snapshot.fromCache,
                            isLoading = false,
                            errorMessage = null
                        )
                    )
                }
            },
            onFailure = { failure ->
                if (silent && isUnconfiguredRemoteError(failure)) {
                    _uiState.update {
                        it.copy(remoteOrdersState = it.remoteOrdersState.copy(isLoading = false))
                    }
                    return@fold
                }
                val message = KarsysErrorMapper.formatUserMessage(failure, timeZone)
                _uiState.update {
                    it.copy(
                        remoteOrdersState = it.remoteOrdersState.copy(
                            isLoading = false,
                            errorMessage = if (silent) null else message
                        ),
                        toastMessage = if (silent) it.toastMessage else message,
                        toastTone = if (silent) it.toastTone else ToastTone.ERROR
                    )
                }
            }
        )
    }

    private suspend fun refreshRemotePurchaseHistoryInternal(silent: Boolean) {
        _uiState.update {
            it.copy(
                remoteRepeatHistoryState = it.remoteRepeatHistoryState.copy(
                    isLoading = true,
                    errorMessage = null
                )
            )
        }
        repository.loadMyPurchaseHistory().fold(
            onSuccess = { snapshot ->
                _uiState.update {
                    it.copy(
                        remoteRepeatHistoryState = it.remoteRepeatHistoryState.copy(
                            items = snapshot.items,
                            updatedAtLabel = formatProfileUpdatedAt(snapshot.updatedAtEpochMillis),
                            fromCache = snapshot.fromCache,
                            isLoading = false,
                            errorMessage = null
                        )
                    )
                }
            },
            onFailure = { failure ->
                if (silent && isUnconfiguredRemoteError(failure)) {
                    _uiState.update {
                        it.copy(remoteRepeatHistoryState = it.remoteRepeatHistoryState.copy(isLoading = false))
                    }
                    return@fold
                }
                val message = KarsysErrorMapper.formatUserMessage(failure, timeZone)
                _uiState.update {
                    it.copy(
                        remoteRepeatHistoryState = it.remoteRepeatHistoryState.copy(
                            isLoading = false,
                            errorMessage = if (silent) null else message
                        ),
                        toastMessage = if (silent) it.toastMessage else message,
                        toastTone = if (silent) it.toastTone else ToastTone.ERROR
                    )
                }
            }
        )
    }

    private fun upsertRemoteOrder(orders: List<CustomerOrder>, order: CustomerOrder): List<CustomerOrder> {
        val index = orders.indexOfFirst { it.publicId == order.publicId }
        return if (index < 0) listOf(order) + orders else orders.toMutableList().also { it[index] = order }
    }

    private fun normalizeRepeatQuantity(raw: String): String {
        val parsed = raw.trim().toBigDecimalOrNull() ?: return "1"
        val coerced = if (parsed <= BigDecimal.ZERO) BigDecimal.ONE else parsed.stripTrailingZeros()
        return coerced.toPlainString()
    }

    private fun isUnconfiguredRemoteError(failure: Throwable): Boolean {
        return failure is IllegalStateException ||
            (failure is KarsysNetworkException && failure.message.contains("no configurada", ignoreCase = true))
    }

    // =========================================================================
    // Autenticación y Sesión Cifrada en Jetpack DataStore
    // =========================================================================

    fun onHeaderAccountClick() {
        if (_uiState.value.isGuest) {
            openAuthModal(pendingAction = null, initialTab = AuthSheetTab.LOGIN)
        } else {
            _uiState.update { it.copy(activeModal = KarsysActiveModal.AccountProfile) }
            viewModelScope.launch { refreshProfileIntoState() }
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
                authErrorMessage = null,
                authFieldErrors = emptyMap()
            )
        }
    }

    fun clearAuthError() {
        _uiState.update {
            it.copy(
                authErrorMessage = null,
                authFieldErrors = emptyMap()
            )
        }
    }

    fun clearAuthFieldError(field: String) {
        _uiState.update { state ->
            state.copy(
                authErrorMessage = null,
                authFieldErrors = state.authFieldErrors - field
            )
        }
    }

    fun signInWithDemoProfile(demoKey: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.defaultMessage,
                    toastTone = ToastTone.ERROR
                )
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
                refreshProfileIntoState()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        authErrorMessage = KarsysErrorMapper.formatUserMessage(err, timeZone),
                        authFieldErrors = emptyMap()
                    )
                }
            }
        }
    }

    fun submitLogin(emailOrPhone: String, password: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.defaultMessage,
                    authFieldErrors = emptyMap()
                )
            }
            return
        }
        val fieldErrors = KarsysFormValidators.validateLogin(emailOrPhone, password)
        if (fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    authFieldErrors = fieldErrors,
                    authErrorMessage = null
                )
            }
            return
        }

        _uiState.update { it.copy(authFieldErrors = emptyMap(), authErrorMessage = null) }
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
                refreshProfileIntoState()
            } catch (err: KarsysGraphQlException) {
                val uiError = KarsysErrorMapper.map(err, timeZone, isLoginAttempt = true)
                val mappedField = KarsysFormValidators.normalizeAuthField(
                    backendField = uiError.field,
                    isRegistration = false
                )
                _uiState.update {
                    when {
                        uiError.code == "EMAIL_NOT_VERIFIED" -> it.copy(
                            authErrorMessage = uiError.message,
                            authFieldErrors = emptyMap(),
                            authNotice = AuthNotice.VerificationPending(
                                email = emailOrPhone.trim().lowercase().takeIf { value -> value.contains("@") }.orEmpty(),
                                verificationSent = true
                            )
                        )
                        uiError.code == "ACCOUNT_LOCKED" -> it.copy(
                            authErrorMessage = uiError.message,
                            authFieldErrors = emptyMap()
                        )
                        mappedField != null && (uiError.code == "VAL-001" || uiError.code == "CONFLICT") -> it.copy(
                            authErrorMessage = null,
                            authFieldErrors = mapOf(mappedField to uiError.message)
                        )
                        else -> it.copy(
                            authErrorMessage = uiError.message,
                            authFieldErrors = emptyMap()
                        )
                    }
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        authErrorMessage = KarsysErrorMapper.formatUserMessage(
                            err,
                            timeZone,
                            isLoginAttempt = true
                        ),
                        authFieldErrors = emptyMap()
                    )
                }
            }
        }
    }

    /**
     * Registra la cuenta. No abre sesión: el backend exige confirmar el correo antes de iniciar
     * sesión, así que se muestra el aviso de verificación.
     */
    fun submitRegistration(
        name: String,
        documentId: String,
        email: String,
        password: String,
        username: String = ""
    ) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.defaultMessage,
                    authFieldErrors = emptyMap()
                )
            }
            return
        }
        val fieldErrors = KarsysFormValidators.validateRegistration(
            name = name,
            documentId = documentId,
            email = email,
            password = password
        )
        if (fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    authFieldErrors = fieldErrors,
                    authErrorMessage = null
                )
            }
            return
        }

        _uiState.update { it.copy(authFieldErrors = emptyMap(), authErrorMessage = null) }
        viewModelScope.launch {
            try {
                val outcome = repository.registerAccount(
                    name = name,
                    documentId = documentId,
                    email = email,
                    password = password,
                    username = username
                )
                _uiState.update {
                    it.copy(
                        authErrorMessage = null,
                        authFieldErrors = emptyMap(),
                        authNotice = AuthNotice.VerificationPending(outcome.email, outcome.verificationSent),
                        activeModal = KarsysActiveModal.Auth(initialTab = AuthSheetTab.LOGIN)
                    )
                }
            } catch (err: Exception) {
                val uiError = KarsysErrorMapper.map(err, timeZone)
                val mappedField = KarsysFormValidators.normalizeAuthField(
                    backendField = uiError.field,
                    isRegistration = true
                )
                _uiState.update {
                    if (mappedField != null && (uiError.code == "VAL-001" || uiError.code == "CONFLICT")) {
                        it.copy(
                            authErrorMessage = null,
                            authFieldErrors = mapOf(mappedField to uiError.message)
                        )
                    } else {
                        it.copy(
                            authErrorMessage = uiError.message,
                            authFieldErrors = emptyMap()
                        )
                    }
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
                authErrorMessage = null,
                authFieldErrors = emptyMap(),
                authNotice = null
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
                        toastMessage = "Hola, ${profile.name}",
                        toastTone = ToastTone.SUCCESS
                    )
                }
            }
            PendingAuthAction.REQUEST_QUOTE -> {
                val partId = _uiState.value.pendingQuotePartId
                if (partId != null) {
                    requestQuoteForPart(partId)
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
                    val syncedAutoSaved = localAutoSaved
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
                    it.copy(
                        toastMessage = "$prefix · Hola, ${profile.name}",
                        toastTone = ToastTone.SUCCESS
                    )
                }
            }
        }
        viewModelScope.launch { refreshRemoteOrdersInternal(silent = true) }
        viewModelScope.launch { refreshRemotePurchaseHistoryInternal(silent = true) }
    }

    fun startProfileEdit() {
        val customer = _uiState.value.customer ?: return
        _uiState.update {
            it.copy(
                profileForm = ProfileFormState(
                    taxId = customer.documentId,
                    name = customer.name,
                    contactEmail = customer.contactEmail,
                    phone = customer.phone,
                    address = customer.address
                )
            )
        }
    }

    fun updateProfileForm(transform: (ProfileFormState) -> ProfileFormState) {
        val current = _uiState.value.profileForm ?: return
        val updated = transform(current)
        val cleanedErrors = if (updated.fieldErrors == current.fieldErrors && current.fieldErrors.isNotEmpty()) {
            current.fieldErrors.toMutableMap().apply {
                if (updated.taxId != current.taxId) remove(KarsysFormValidators.FIELD_TAX_ID)
                if (updated.name != current.name) remove(KarsysFormValidators.FIELD_NAME)
                if (updated.contactEmail != current.contactEmail) remove(KarsysFormValidators.FIELD_EMAIL)
                if (updated.phone != current.phone) remove(KarsysFormValidators.FIELD_PHONE)
                if (updated.address != current.address) remove(KarsysFormValidators.FIELD_ADDRESS)
            }
        } else {
            updated.fieldErrors
        }
        _uiState.update { it.copy(profileForm = updated.copy(fieldErrors = cleanedErrors)) }
    }

    fun cancelProfileEdit() {
        _uiState.update { it.copy(profileForm = null) }
    }

    fun saveProfile() {
        val customer = _uiState.value.customer ?: return
        val form = _uiState.value.profileForm ?: return
        if (form.isSaving) return

        val validationErrors = KarsysFormValidators.validateProfileEdit(
            name = form.name,
            taxId = form.taxId,
            contactEmail = form.contactEmail,
            phone = form.phone
        )
        if (validationErrors.isNotEmpty()) {
            _uiState.update { it.copy(profileForm = form.copy(fieldErrors = validationErrors)) }
            return
        }

        val update = MyPartnerUpdate(
            taxId = form.taxId.takeIf { it != customer.documentId },
            name = form.name.takeIf { it != customer.name },
            email = form.contactEmail.takeIf { it != customer.contactEmail },
            phone = form.phone.takeIf { it != customer.phone },
            address = form.address.takeIf { it != customer.address }
        )
        if (update == MyPartnerUpdate()) {
            cancelProfileEdit()
            return
        }

        _uiState.update { it.copy(profileForm = form.copy(isSaving = true, fieldErrors = emptyMap())) }
        viewModelScope.launch {
            repository.updateProfile(update)
                .onSuccess { snapshot ->
                    applyProfileSnapshot(snapshot)
                    _uiState.update {
                        it.copy(
                            profileForm = null,
                            toastMessage = "Perfil actualizado",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                }
                .onFailure { err ->
                    val uiError = KarsysErrorMapper.map(err, timeZone)
                    val field = KarsysFormValidators.normalizeProfileField(uiError.field) ?: uiError.field
                    if (field != null && (uiError.code == "VAL-001" || uiError.code == "CONFLICT")) {
                        _uiState.update { state ->
                            val currentForm = state.profileForm ?: return@update state
                            state.copy(
                                profileForm = currentForm.copy(
                                    isSaving = false,
                                    fieldErrors = mapOf(field to uiError.message)
                                )
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                profileForm = state.profileForm?.copy(isSaving = false),
                                toastMessage = uiError.message,
                                toastTone = ToastTone.ERROR
                            )
                        }
                    }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            clearCustomerState(toast = "Sesión cerrada · Modo invitado activo", tone = ToastTone.INFO)
        }
    }

    fun signOutEverywhere() {
        viewModelScope.launch {
            repository.signOutEverywhere()
                .onSuccess {
                    clearCustomerState(
                        toast = "Cerraste la sesión en todos tus dispositivos",
                        tone = ToastTone.SUCCESS
                    )
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            toastMessage = KarsysErrorMapper.formatUserMessage(err, timeZone),
                            toastTone = ToastTone.ERROR
                        )
                    }
                }
        }
    }

    fun resendVerificationEmail(email: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.defaultMessage,
                    authFieldErrors = emptyMap()
                )
            }
            return
        }
        val cleanEmail = email.trim().lowercase()
        val fieldErrors = KarsysFormValidators.validateEmailRequired(cleanEmail)
        if (fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    authFieldErrors = fieldErrors,
                    authErrorMessage = null
                )
            }
            return
        }
        _uiState.update { it.copy(authFieldErrors = emptyMap(), authErrorMessage = null) }
        viewModelScope.launch {
            repository.resendVerificationEmail(cleanEmail)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            toastMessage = "Si la cuenta existe y no está confirmada, te enviamos un nuevo enlace.",
                            toastTone = ToastTone.SUCCESS
                        )
                    }
                }
                .onFailure { err ->
                    val uiError = KarsysErrorMapper.map(err, timeZone)
                    val mappedField = KarsysFormValidators.normalizeAuthField(
                        backendField = uiError.field,
                        isRegistration = true
                    )
                    _uiState.update {
                        if (mappedField != null && (uiError.code == "VAL-001" || uiError.code == "CONFLICT")) {
                            it.copy(
                                authErrorMessage = null,
                                authFieldErrors = mapOf(mappedField to uiError.message)
                            )
                        } else {
                            it.copy(
                                authErrorMessage = uiError.message,
                                authFieldErrors = emptyMap()
                            )
                        }
                    }
                }
        }
    }

    fun requestPasswordReset(email: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    authErrorMessage = DomainErrorCode.AUTH_OFFLINE_UNAVAILABLE.defaultMessage,
                    authFieldErrors = emptyMap()
                )
            }
            return
        }
        val cleanEmail = email.trim().lowercase()
        val fieldErrors = KarsysFormValidators.validateEmailRequired(cleanEmail)
        if (fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    authFieldErrors = fieldErrors,
                    authErrorMessage = null
                )
            }
            return
        }
        _uiState.update { it.copy(authFieldErrors = emptyMap(), authErrorMessage = null) }
        viewModelScope.launch {
            repository.requestPasswordReset(cleanEmail)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            authErrorMessage = null,
                            authFieldErrors = emptyMap(),
                            authNotice = AuthNotice.PasswordResetSent(cleanEmail)
                        )
                    }
                }
                .onFailure { err ->
                    val uiError = KarsysErrorMapper.map(err, timeZone)
                    val mappedField = KarsysFormValidators.normalizeAuthField(
                        backendField = uiError.field,
                        isRegistration = true
                    )
                    _uiState.update {
                        if (mappedField != null && (uiError.code == "VAL-001" || uiError.code == "CONFLICT")) {
                            it.copy(
                                authErrorMessage = null,
                                authFieldErrors = mapOf(mappedField to uiError.message)
                            )
                        } else {
                            it.copy(
                                authErrorMessage = uiError.message,
                                authFieldErrors = emptyMap()
                            )
                        }
                    }
                }
        }
    }

    fun dismissAuthNotice() {
        _uiState.update { it.copy(authNotice = null) }
    }

    private suspend fun refreshProfileIntoState() {
        repository.loadProfile().onSuccess { applyProfileSnapshot(it) }
    }

    private fun applyProfileSnapshot(snapshot: ProfileSnapshot) {
        val active = _uiState.value.customer ?: return
        if (active.publicId != snapshot.profile.publicId) return
        val label = if (snapshot.fromCache) formatProfileUpdatedAt(snapshot.updatedAtEpochMillis) else null
        _uiState.update {
            it.copy(
                customer = snapshot.profile,
                permissions = snapshot.permissions,
                profileUpdatedAtLabel = label
            )
        }
    }

    private fun formatProfileUpdatedAt(epochMillis: Long): String {
        val zone = timeZone
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).apply {
            this.timeZone = zone
        }.format(Date(epochMillis))
    }

    private fun clearCustomerState(
        toast: String,
        tone: ToastTone = ToastTone.INFO
    ) {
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
                activeModal = (state.activeModal as? KarsysActiveModal.Assistant)
                    ?.takeIf { it.mode == AssistantInputMode.TEXT }
                    ?: KarsysActiveModal.None,
                activeTab = KarsysBottomTab.CATALOG,
                toastMessage = toast,
                toastTone = tone,
                authErrorMessage = null,
                authFieldErrors = emptyMap(),
                deliveryAddressError = null,
                addVehicleVariantError = null,
                addVehicleFieldErrors = emptyMap(),
                serverUrlError = null,
                permissions = PermissionSet.NONE,
                profileUpdatedAtLabel = null,
                profileForm = null,
                quotesState = QuotesState(),
                pendingQuotePublicId = null,
                pendingQuotePartId = null,
                remoteOrdersState = RemoteOrdersState(),
                orderDetailState = null,
                remoteRepeatHistoryState = RemoteRepeatHistoryState(),
                repeatDraftCheckout = null,
                quoteConvertCheckout = null
            )
        }
    }

    // =========================================================================
    // Asistente IA Multimodal: Voz y Foto de Pieza (RN-03, RNF-09)
    // =========================================================================

    fun openAssistantModal(mode: AssistantInputMode) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = DomainErrorCode.ASSISTANT_OFFLINE_PAUSED.formatWithDetail(),
                    toastTone = ToastTone.ERROR
                )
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

    /** Actualiza el borrador del asistente de texto y limpia el error de validación. */
    fun updateAssistantText(text: String) {
        val modal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return
        if (modal.mode != AssistantInputMode.TEXT) return
        _uiState.update {
            it.copy(activeModal = modal.copy(draftText = text, validationError = null))
        }
    }

    /** Envía la consulta de texto al backend si el borrador es válido. */
    fun submitAssistantText() {
        val modal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return
        if (modal.mode != AssistantInputMode.TEXT) return
        val validationError = KarsysFormValidators.validateAssistantText(modal.draftText)[KarsysFormValidators.FIELD_ASSISTANT_TEXT]
        if (validationError != null) {
            _uiState.update {
                it.copy(activeModal = modal.copy(validationError = validationError))
            }
            return
        }
        askAssistantWithText(modal.draftText.trim())
    }

    /** Reenvía la consulta original junto con la respuesta a una aclaración. */
    fun answerAssistantClarification(text: String) {
        val modal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return
        if (modal.mode != AssistantInputMode.TEXT) return
        val reply = text.trim()
        val replyError = KarsysFormValidators.validateAssistantText(reply)[KarsysFormValidators.FIELD_ASSISTANT_TEXT]
        if (replyError != null) {
            _uiState.update {
                it.copy(activeModal = modal.copy(validationError = replyError))
            }
            return
        }
        val combined = listOf(lastAssistantQueryText, reply)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val combinedError = KarsysFormValidators.validateAssistantText(combined)[KarsysFormValidators.FIELD_ASSISTANT_TEXT]
        if (combinedError != null) {
            _uiState.update {
                it.copy(activeModal = modal.copy(validationError = combinedError))
            }
            return
        }
        askAssistantWithText(combined)
    }

    /**
     * Confirma un candidato remoto y abre su detalle.
     * Las respuestas sintéticas de voz y foto siguen usando [addAssistantCandidateToCart].
     */
    fun chooseAssistantCandidate(candidate: AssistantCandidate) {
        val response = (_uiState.value.activeModal as? KarsysActiveModal.Assistant)?.response
            ?: lastAssistantResponse
            ?: return
        val queryId = response.queryId ?: return
        viewModelScope.launch {
            val result = repository.confirmAssistantCandidate(queryId, candidate.partId)
            if (result.isFailure) {
                val failure = result.exceptionOrNull()
                _uiState.update {
                    it.copy(
                        toastMessage = if (failure != null) {
                            KarsysErrorMapper.formatUserMessage(failure, timeZone)
                        } else {
                            "No se pudo confirmar el candidato. Intenta nuevamente."
                        },
                        toastTone = ToastTone.ERROR
                    )
                }
                return@launch
            }
            val part = response.candidateParts.firstOrNull {
                it.id == candidate.partId || it.publicId == candidate.partId
            }
            confirmedAssistantProductId = candidate.partId
            val enriched = enrichAssistantPart(candidate, part)
            _uiState.update { state ->
                val updatedParts = if (enriched == null) {
                    state.assistantParts
                } else {
                    state.assistantParts.filterNot { it.id == enriched.id || it.publicId == enriched.publicId } + enriched
                }
                val modal = state.activeModal as? KarsysActiveModal.Assistant
                state.copy(
                    assistantParts = updatedParts,
                    activeModal = modal?.copy(confirmedProductId = candidate.partId) ?: state.activeModal
                )
            }
            openPartDetailModal(candidate.partId)
        }
    }

    private suspend fun enrichAssistantPart(
        candidate: AssistantCandidate,
        summary: PartItem?
    ): PartItem? {
        if (summary == null) return null
        val code = candidate.oemCode.ifBlank { summary.oemCode }
        if (code.isBlank()) return summary
        val hits = repository.searchRemoteByCode(code).getOrNull().orEmpty()
        val match = hits.firstOrNull { it.publicId == summary.publicId || it.id == summary.id }
            ?: return summary
        return match.copy(
            technicalSource = summary.technicalSource.ifBlank { match.technicalSource }
        )
    }

    /** Cierra el asistente y lleva a la búsqueda por código o por vehículo. */
    fun goToSearchFromAssistant(operation: String) {
        when (operation) {
            "searchByCode" -> {
                _uiState.update {
                    it.copy(
                        activeModal = KarsysActiveModal.None,
                        searchQuery = "",
                        remoteCodeSearchParts = null,
                        activeTab = KarsysBottomTab.CATALOG
                    )
                }
            }
            "searchByVehicle" -> {
                _uiState.update { it.copy(activeModal = KarsysActiveModal.VehiclePicker) }
            }
        }
    }

    fun finishAssistantCaptureAndAnalyze() {
        val modal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return
        if (modal.mode == AssistantInputMode.TEXT) return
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

    private fun askAssistantWithText(text: String) {
        if (_uiState.value.isOffline) {
            _uiState.update {
                it.copy(
                    toastMessage = DomainErrorCode.ASSISTANT_OFFLINE_PAUSED.formatWithDetail(),
                    toastTone = ToastTone.ERROR
                )
            }
            return
        }
        val modal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return
        val filter = _uiState.value.activeVehicleFilter
        val carId = filter?.carId?.takeIf { it.isNotBlank() }
        val vehicleText = if (carId == null && filter != null) filter.fullReferenceLabel else null
        lastAssistantQueryText = text
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    activeModal = modal.copy(
                        stage = AssistantStage.ANALYZING,
                        draftText = text,
                        validationError = null
                    )
                )
            }
            val result = repository.askAssistant(text, carId, vehicleText)
            val currentModal = _uiState.value.activeModal as? KarsysActiveModal.Assistant ?: return@launch
            if (result.isFailure) {
                val failure = result.exceptionOrNull()
                _uiState.update {
                    it.copy(
                        activeModal = currentModal.copy(stage = AssistantStage.CAPTURING),
                        toastMessage = if (failure != null) {
                            KarsysErrorMapper.formatUserMessage(failure, timeZone)
                        } else {
                            "No se pudo consultar al asistente. Intenta nuevamente."
                        },
                        toastTone = ToastTone.ERROR
                    )
                }
                return@launch
            }
            val response = result.getOrThrow()
            lastAssistantResponse = response
            _uiState.update {
                it.copy(
                    activeModal = currentModal.copy(
                        stage = AssistantStage.RESULTS,
                        response = response,
                        confirmedProductId = confirmedAssistantProductId
                    )
                )
            }
        }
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

    private fun formatRateDate(raw: String): String {
        val day = raw.take(10)
        val parts = day.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else raw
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
            ?: state.assistantParts.firstOrNull { it.id == partId || it.publicId == partId }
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

    companion object {
        private const val DEFAULT_ASSISTANT_ANALYZE_MILLIS = 750L
        private const val DEFAULT_SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
