package com.example.promo70.ui.karsys

import com.example.promo70.BuildConfig
import com.example.promo70.data.remote.catalog.ProductPriceDto
import com.example.promo70.data.remote.catalog.VehicleOptionDto
import com.example.promo70.data.remote.orders.OrderLineInputRequest
import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.PermissionSet
import com.example.promo70.model.ActiveVehicleFilter
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.CartItem
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrderPaymentStatus
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.CustomerReceipt
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderDraft
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.PurchaseHistoryItem
import com.example.promo70.model.Quote
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleModelSpec
import com.example.promo70.ui.karsys.components.ToastTone

/**
 * Pestañas inferiores principales de la aplicación móvil de clientes Karsys.
 */
enum class KarsysBottomTab(val label: String) {
    CATALOG("Catálogo"),
    VEHICLES("Mis Vehículos"),
    REPEAT("Repetir"),
    ORDERS("Pedidos")
}

/**
 * Acción comercial o de perfil que disparó el requisito de autenticación (Auth Gate).
 */
enum class PendingAuthAction {
    CHECKOUT,
    SAVE_FILTER_VEHICLE,
    ADD_NEW_VEHICLE,
    REQUEST_QUOTE
}

/**
 * Pestaña activa dentro del modal de autenticación.
 */
enum class AuthSheetTab {
    LOGIN,
    REGISTER,
    FORGOT_PASSWORD
}

/**
 * Aviso informativo del flujo de autenticación que no es un error.
 */
sealed interface AuthNotice {
    /** La cuenta existe pero falta confirmar el correo con el enlace enviado. */
    data class VerificationPending(val email: String, val verificationSent: Boolean) : AuthNotice

    /** Se pidió el enlace para restablecer la contraseña. */
    data class PasswordResetSent(val email: String) : AuthNotice
}

/**
 * Fase interna del modal multimodal del asistente IA.
 */
enum class AssistantStage {
    CAPTURING,
    ANALYZING,
    RESULTS
}

/**
 * Opción de desambiguación solicitada por `searchByVehicle` (`VariantRequired`).
 */
data class VariantPromptOption(
    val value: String,
    val label: String
)

/**
 * Solicitud pendiente de desambiguación (`VEHICLE` / `TECHNICAL`) del backend (RN-01).
 */
data class VariantPromptState(
    val kind: String,
    val field: String,
    val variable: String,
    val options: List<VariantPromptOption>
)

/**
 * Categoría recuperada del backend para vincular filtros `searchByVehicle(categoryId)`.
 */
data class BackendCategoryRef(
    val id: String,
    val name: String,
    val slug: String,
    val determinantVariableName: String? = null
)

/** Selector en cascada marca → modelo → año contra las queries públicas. */
data class VehicleSelectorState(
    val brands: List<VehicleOptionDto> = emptyList(),
    val models: List<VehicleOptionDto> = emptyList(),
    val years: List<Int> = emptyList(),
    val selectedBrand: VehicleOptionDto? = null,
    val selectedModel: VehicleOptionDto? = null,
    val selectedYear: Int? = null,
    val isLoading: Boolean = false
)

/** Precio del cliente para el detalle abierto. */
/** Lista y acciones de "Mis cotizaciones". */
data class QuotesState(
    val quotes: List<Quote> = emptyList(),
    val updatedAtLabel: String? = null,
    val fromCache: Boolean = false,
    val isLoading: Boolean = false,
    val busyQuoteId: String? = null,
    val requoteOfferFor: String? = null
)

/** Lista remota y filtro de estado de pedidos en línea del cliente (`GC-08` / `GC-09`). */
data class RemoteOrdersState(
    val orders: List<CustomerOrder> = emptyList(),
    val statusFilter: CustomerOrderStatus? = null,
    val updatedAtLabel: String? = null,
    val fromCache: Boolean = false,
    val isLoading: Boolean = false,
    val busyOrderPublicId: String? = null,
    val errorMessage: String? = null
) {
    /** Pedidos filtrados según la etapa seleccionada en la pestaña Pedidos. */
    val filteredOrders: List<CustomerOrder>
        get() = statusFilter?.let { filter ->
            orders.filter { it.status == filter }
        } ?: orders
}

/** Estado del detalle abierto de un pedido remoto y su comprobante FC (`GC-08`, `AF-06`). */
data class OrderDetailState(
    val order: CustomerOrder? = null,
    val isLoading: Boolean = false,
    val isCancelling: Boolean = false,
    val receipt: CustomerReceipt? = null,
    val isLoadingReceipt: Boolean = false,
    val receiptErrorMessage: String? = null
)

/** Estado del historial de productos comprados en backend para la pestaña Repetir (`GC-06`). */
data class RemoteRepeatHistoryState(
    val items: List<PurchaseHistoryItem> = emptyList(),
    val updatedAtLabel: String? = null,
    val fromCache: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/** Estado del borrador valorizado (`orderDraft`) y confirmación (`placeOrder`) para recompra (`GC-05`, `GC-06`). */
data class RepeatDraftCheckoutState(
    val sourceTitle: String = "",
    val requestedLines: List<OrderLineInputRequest> = emptyList(),
    val pendingOrderPublicId: String? = null,
    val draft: OrderDraft? = null,
    val isLoadingDraft: Boolean = false,
    val isSubmitting: Boolean = false,
    val deliveryMode: DeliveryMode = DeliveryMode.STORE_PICKUP,
    val deliveryAddress: String = "",
    val authorizedReceiver: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val errorMessage: String? = null
)

/** Estado de confirmación de entrega al convertir una cotización mediante `placeOrder(quotePublicId)`. */
data class QuoteConvertCheckoutState(
    val quotePublicId: String,
    val orderNumber: String,
    val deliveryMode: DeliveryMode = DeliveryMode.STORE_PICKUP,
    val deliveryAddress: String = "",
    val authorizedReceiver: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val isSubmitting: Boolean = false
)

data class PartPriceState(
    val partId: String,
    val quantity: Int = 1,
    val price: ProductPriceDto? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Resultado de evaluación de compatibilidad de un repuesto frente al vehículo filtrado.
 */
enum class PartCompatibilityStatus {
    NO_VEHICLE_SELECTED,
    COMPATIBLE_DIRECT,
    COMPATIBLE_ENGINE,
    COMPATIBLE_UNIVERSAL,
    NOT_COMPATIBLE,
    COMPATIBILITY_UNVERIFIED;

    val isCompatible: Boolean
        get() = this == COMPATIBLE_DIRECT ||
            this == COMPATIBLE_ENGINE ||
            this == COMPATIBLE_UNIVERSAL
}

/**
 * Hojas modales inferiores (`BottomSheet`) disponibles en el flujo de la app.
 */
sealed interface KarsysActiveModal {
    data object None : KarsysActiveModal
    data object VehiclePicker : KarsysActiveModal
    data object AddVehicle : KarsysActiveModal
    data object QuickOrder : KarsysActiveModal
    data class Auth(
        val pendingAction: PendingAuthAction? = null,
        val initialTab: AuthSheetTab = AuthSheetTab.LOGIN
    ) : KarsysActiveModal
    data object AccountProfile : KarsysActiveModal
    data class Assistant(
        val mode: AssistantInputMode,
        val stage: AssistantStage = AssistantStage.CAPTURING,
        val response: AssistantQueryResponse? = null,
        val draftText: String = "",
        val validationError: String? = null,
        val confirmedProductId: String? = null
    ) : KarsysActiveModal
    data class CancelOrder(val sequenceNumber: Int) : KarsysActiveModal
    data class RemoteOrderDetail(val publicId: String) : KarsysActiveModal
    data class CancelRemoteOrder(val publicId: String, val orderNumber: String) : KarsysActiveModal
    data object RepeatOrderDraft : KarsysActiveModal
    data class ConvertQuoteCheckout(val quotePublicId: String) : KarsysActiveModal
    data object ServerConfig : KarsysActiveModal
    data class PartDetail(val partId: String) : KarsysActiveModal
    data object Quotes : KarsysActiveModal
    data class QuoteDetail(val publicId: String) : KarsysActiveModal
}

/**
 * Formulario de edición de la ficha de partner (`updateMyPartner`).
 */
data class ProfileFormState(
    val taxId: String,
    val name: String,
    val contactEmail: String,
    val phone: String,
    val address: String,
    val isSaving: Boolean = false,
    val fieldErrors: Map<String, String> = emptyMap()
)

/**
 * Estado inmutable de la interfaz de usuario para el flujo de clientes de Karsys Motriz (UDF).
 */
data class KarsysClientUiState(
    val isNetworkConnected: Boolean = true,
    val isSyncingOrders: Boolean = false,
    val isLoadingCatalog: Boolean = false,
    val isCheckingServer: Boolean = false,
    val serverBaseUrl: String = BuildConfig.API_BASE_URL,
    val serverReachable: Boolean? = null,
    val lastSyncedAtLabel: String? = null,
    val activeTab: KarsysBottomTab = KarsysBottomTab.CATALOG,
    val currentBcvRate: String? = BimonetaryCalculator.RATE_BCV_BASE,
    val rateEffectiveDateLabel: String? = null,
    val rateFromCache: Boolean = false,
    val catalogAvailable: Boolean = true,
    val vehicleSelector: VehicleSelectorState = VehicleSelectorState(),
    val partPrice: PartPriceState? = null,
    val customer: CustomerProfile? = null,
    val savedVehicles: List<SavedVehicle> = emptyList(),
    val repeatHistory: List<RepeatPurchaseRecord> = emptyList(),
    val orders: List<SalesOrder> = emptyList(),
    val partsCatalog: List<PartItem> = emptyList(),
    val vehicleCatalog: List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog,
    val backendCategories: List<BackendCategoryRef> = emptyList(),
    val vehicleSearchParts: List<PartItem>? = null,
    val remoteCodeSearchParts: List<PartItem>? = null,
    val assistantParts: List<PartItem> = emptyList(),
    val pendingVariantPrompt: VariantPromptState? = null,
    val activeVehicleFilter: ActiveVehicleFilter? = null,
    val activeCategory: PartCategory = PartCategory.ALL,
    val inlinePartVariants: Map<String, String> = emptyMap(),
    val searchQuery: String = "",
    val cartItems: List<CartItem> = emptyList(),
    val cartContextLabel: String = DEFAULT_CART_CONTEXT,
    val selectedDeliveryMode: DeliveryMode = DeliveryMode.STORE_PICKUP,
    val deliveryAddress: String = "",
    val deliveryAddressError: String? = null,
    val activeModal: KarsysActiveModal = KarsysActiveModal.None,
    val authErrorMessage: String? = null,
    val authFieldErrors: Map<String, String> = emptyMap(),
    val authNotice: AuthNotice? = null,
    val addVehicleVariantError: String? = null,
    val addVehicleFieldErrors: Map<String, String> = emptyMap(),
    val serverUrlError: String? = null,
    val toastMessage: String? = null,
    val toastTone: ToastTone = ToastTone.INFO,
    val permissions: PermissionSet = PermissionSet.NONE,
    val profileUpdatedAtLabel: String? = null,
    val profileForm: ProfileFormState? = null,
    val quotesEnabled: Boolean = BuildConfig.FEATURE_QUOTES,
    val quotesState: QuotesState = QuotesState(),
    val pendingQuotePublicId: String? = null,
    val pendingQuotePartId: String? = null,
    val remoteOrdersState: RemoteOrdersState = RemoteOrdersState(),
    val orderDetailState: OrderDetailState? = null,
    val remoteRepeatHistoryState: RemoteRepeatHistoryState = RemoteRepeatHistoryState(),
    val repeatDraftCheckout: RepeatDraftCheckoutState? = null,
    val quoteConvertCheckout: QuoteConvertCheckoutState? = null
) {
    val isOffline: Boolean
        get() = !isNetworkConnected

    val isGuest: Boolean
        get() = customer == null

    val hasAnyActiveFilter: Boolean
        get() = activeVehicleFilter != null ||
            searchQuery.isNotBlank() ||
            activeCategory != PartCategory.ALL

    /**
     * Evalúa con precisión si un repuesto es compatible o no compatible con el vehículo activo.
     */
    fun evaluatePartCompatibility(part: PartItem): PartCompatibilityStatus {
        val filter = activeVehicleFilter ?: return PartCompatibilityStatus.NO_VEHICLE_SELECTED
        if (part.isUniversal) return PartCompatibilityStatus.COMPATIBLE_UNIVERSAL
        val assistantSuggestion = assistantParts.any { it.id == part.id || it.publicId == part.publicId }
        if (assistantSuggestion &&
            !part.hasExplicitCompatibilityData &&
            part.compatibleCarIds.isEmpty() &&
            part.compatibleEngineIds.isEmpty()
        ) {
            return PartCompatibilityStatus.COMPATIBILITY_UNVERIFIED
        }

        val remoteVehicleHits = vehicleSearchParts
        if (remoteVehicleHits != null) {
            val remoteMatch = remoteVehicleHits.firstOrNull { it.publicId == part.publicId }
            if (remoteMatch != null) {
                return when (remoteMatch.compatibilityLevel?.uppercase()) {
                    "UNIVERSAL" -> PartCompatibilityStatus.COMPATIBLE_UNIVERSAL
                    "ENGINE" -> PartCompatibilityStatus.COMPATIBLE_ENGINE
                    else -> PartCompatibilityStatus.COMPATIBLE_DIRECT
                }
            }
            if (part.hasExplicitCompatibilityData) {
                return PartCompatibilityStatus.NOT_COMPATIBLE
            }
        }

        val hasExplicitMatrix = part.hasExplicitCompatibilityData ||
            part.compatibleCarIds.isNotEmpty() ||
            part.compatibleEngineIds.isNotEmpty()

        if (hasExplicitMatrix) {
            if (!filter.carId.isNullOrBlank()) {
                if (filter.carId in part.compatibleCarIds) {
                    return PartCompatibilityStatus.COMPATIBLE_DIRECT
                }
                if (!filter.engineId.isNullOrBlank() && filter.engineId in part.compatibleEngineIds) {
                    return PartCompatibilityStatus.COMPATIBLE_ENGINE
                }
                return PartCompatibilityStatus.NOT_COMPATIBLE
            }

            val spec = vehicleCatalog.firstOrNull {
                it.brand.equals(filter.brand, ignoreCase = true) &&
                    it.model.equals(filter.model, ignoreCase = true)
            }
            val variantsForYear = spec?.variantsForYear(filter.year).orEmpty()
            if (variantsForYear.isNotEmpty()) {
                if (variantsForYear.any { it.carId in part.compatibleCarIds }) {
                    return PartCompatibilityStatus.COMPATIBLE_DIRECT
                }
                if (variantsForYear.any { it.engineId.isNotBlank() && it.engineId in part.compatibleEngineIds }) {
                    return PartCompatibilityStatus.COMPATIBLE_ENGINE
                }
                return PartCompatibilityStatus.NOT_COMPATIBLE
            }
            return PartCompatibilityStatus.NOT_COMPATIBLE
        }

        return if (part.brand.equals(filter.brand, ignoreCase = true) &&
            part.model.equals(filter.model, ignoreCase = true)
        ) {
            PartCompatibilityStatus.COMPATIBLE_DIRECT
        } else {
            PartCompatibilityStatus.NOT_COMPATIBLE
        }
    }

    /**
     * Lista de repuestos filtrada por vehículo compatible (o universal), categoría y consulta textual.
     *
     * Cuando existe una búsqueda por código/nombre y además un vehículo activo, se conservan los
     * repuestos coincidentes ordenados primero los compatibles y luego los no compatibles para
     * mostrar con claridad el indicador de compatibilidad en pantalla.
     */
    val filteredCatalogParts: List<PartItem>
        get() {
            val query = searchQuery.trim().lowercase()
            val normalizedCodeQuery = query.replace("-", "").replace(" ", "")

            if (query.isNotEmpty()) {
                val basePool = if (remoteCodeSearchParts != null) {
                    (remoteCodeSearchParts + partsCatalog).distinctBy { it.publicId }
                } else {
                    partsCatalog
                }
                val matching = basePool.filter { part ->
                    val matchesRemoteHit = remoteCodeSearchParts?.any { it.publicId == part.publicId } == true
                    val matchesLocalText = partMatchesText(part, query, normalizedCodeQuery)
                    val matchesCategory = partMatchesCategory(part, activeCategory)
                    (matchesRemoteHit || matchesLocalText) && matchesCategory
                }
                return if (activeVehicleFilter != null) {
                    matching.sortedBy { part ->
                        when (evaluatePartCompatibility(part)) {
                            PartCompatibilityStatus.COMPATIBLE_DIRECT -> 0
                            PartCompatibilityStatus.COMPATIBLE_ENGINE -> 1
                            PartCompatibilityStatus.COMPATIBLE_UNIVERSAL -> 2
                            PartCompatibilityStatus.NOT_COMPATIBLE -> 3
                            PartCompatibilityStatus.COMPATIBILITY_UNVERIFIED -> 4
                            PartCompatibilityStatus.NO_VEHICLE_SELECTED -> 5
                        }
                    }
                } else {
                    matching
                }
            }

            if (activeVehicleFilter != null && vehicleSearchParts != null) {
                return vehicleSearchParts.filter { part ->
                    partMatchesCategory(part, activeCategory)
                }
            }

            return partsCatalog.filter { part ->
                val matchesVehicle = activeVehicleFilter == null ||
                    evaluatePartCompatibility(part).isCompatible
                val matchesCategory = partMatchesCategory(part, activeCategory)
                matchesVehicle && matchesCategory
            }
        }

    fun findPartById(partId: String): PartItem? {
        return partsCatalog.firstOrNull { it.id == partId || it.publicId == partId }
            ?: vehicleSearchParts?.firstOrNull { it.id == partId || it.publicId == partId }
            ?: remoteCodeSearchParts?.firstOrNull { it.id == partId || it.publicId == partId }
            ?: assistantParts.firstOrNull { it.id == partId || it.publicId == partId }
    }

    val totalCartQuantity: Int
        get() = cartItems.sumOf { it.quantity }

    val totalCartUsd: String
        get() = BimonetaryCalculator.sumLinesUsd(
            cartItems.map { it.unitPriceUsd to it.quantity }
        )

    val formattedTotalCartUsd: String
        get() = BimonetaryCalculator.formatUsd(totalCartUsd)

    val formattedTotalCartVes: String?
        get() = currentBcvRate?.let { BimonetaryCalculator.formatVes(totalCartUsd, it, 1) }

    val ordersAttentionCount: Int
        get() = if (isGuest) {
            0
        } else {
            val localAttention = orders.count {
                it.status == OrderSyncStatus.PENDING_OFFLINE ||
                    it.status == OrderSyncStatus.PENDING_CONFLICT
            }
            val remoteAttention = remoteOrdersState.orders.count {
                it.status != CustomerOrderStatus.CANCELLED &&
                    it.paymentStatus == CustomerOrderPaymentStatus.REJECTED
            }
            localAttention + remoteAttention
        }

    val catalogSectionHeading: String
        get() = when {
            searchQuery.isNotBlank() && activeVehicleFilter != null ->
                "Resultados · ${activeVehicleFilter.brand} ${activeVehicleFilter.model}"
            searchQuery.isNotBlank() ->
                "Resultados de búsqueda"
            activeVehicleFilter != null ->
                "Compatibles · ${activeVehicleFilter.brand} ${activeVehicleFilter.model}"
            activeCategory != PartCategory.ALL ->
                "Categoría: ${activeCategory.displayName}"
            else -> "Catálogo de productos"
        }

    fun resolvedVariantForPart(part: PartItem): String {
        val filter = activeVehicleFilter
        if (filter != null &&
            filter.brand == part.brand &&
            filter.model == part.model &&
            filter.variantValue.isNotBlank()
        ) {
            return filter.variantValue
        }
        return inlinePartVariants[part.id].orEmpty()
    }

    private fun partMatchesCategory(part: PartItem, category: PartCategory): Boolean {
        return when (category) {
            PartCategory.ALL -> true
            PartCategory.UNIVERSAL -> part.isUniversal || part.category == PartCategory.UNIVERSAL
            else -> part.category == category
        }
    }

    private fun partMatchesText(
        part: PartItem,
        query: String,
        normalizedCodeQuery: String
    ): Boolean {
        val normOem = part.oemCode.lowercase().replace("-", "").replace(" ", "")
        val normAlt = part.alternateCode.lowercase().replace("-", "").replace(" ", "")
        val normSku = part.internalSku.lowercase().replace("-", "").replace(" ", "")
        return part.name.lowercase().contains(query) ||
            part.oemCode.lowercase().contains(query) ||
            part.alternateCode.lowercase().contains(query) ||
            part.internalSku.lowercase().contains(query) ||
            part.equivalence.lowercase().contains(query) ||
            part.brand.lowercase().contains(query) ||
            part.model.lowercase().contains(query) ||
            part.manufacturerBrand.lowercase().contains(query) ||
            (
                normalizedCodeQuery.isNotEmpty() && (
                    normOem.contains(normalizedCodeQuery) ||
                        normAlt.contains(normalizedCodeQuery) ||
                        normSku.contains(normalizedCodeQuery)
                    )
                )
    }

    companion object {
        const val DEFAULT_CART_CONTEXT = "Compra directa desde catálogo"
    }
}
