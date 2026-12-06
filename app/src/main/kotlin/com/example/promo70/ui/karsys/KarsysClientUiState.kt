package com.example.promo70.ui.karsys

import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.model.ActiveVehicleFilter
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.CartItem
import com.example.promo70.model.CustomerProfile
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.NetworkSimulationMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleModelSpec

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
    ADD_NEW_VEHICLE
}

/**
 * Pestaña activa dentro del modal de autenticación.
 */
enum class AuthSheetTab {
    LOGIN,
    REGISTER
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
        val response: AssistantQueryResponse? = null
    ) : KarsysActiveModal
    data class CancelOrder(val sequenceNumber: Int) : KarsysActiveModal
    data object ServerConfig : KarsysActiveModal
}

/**
 * Estado inmutable de la interfaz de usuario para el flujo de clientes de Karsys Motriz (UDF).
 */
data class KarsysClientUiState(
    val networkMode: NetworkSimulationMode = NetworkSimulationMode.ONLINE_OK,
    val isSyncingOrders: Boolean = false,
    val isLoadingCatalog: Boolean = false,
    val isCheckingServer: Boolean = false,
    val serverBaseUrl: String = "http://10.0.2.2:3000",
    val serverReachable: Boolean? = null,
    val activeTab: KarsysBottomTab = KarsysBottomTab.CATALOG,
    val currentBcvRate: String = BimonetaryCalculator.RATE_BCV_BASE,
    val customer: CustomerProfile? = null,
    val savedVehicles: List<SavedVehicle> = emptyList(),
    val repeatHistory: List<RepeatPurchaseRecord> = emptyList(),
    val orders: List<SalesOrder> = emptyList(),
    val partsCatalog: List<PartItem> = emptyList(),
    val vehicleCatalog: List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog,
    val backendCategories: List<BackendCategoryRef> = emptyList(),
    val vehicleSearchParts: List<PartItem>? = null,
    val remoteCodeSearchParts: List<PartItem>? = null,
    val pendingVariantPrompt: VariantPromptState? = null,
    val activeVehicleFilter: ActiveVehicleFilter? = null,
    val activeCategory: PartCategory = PartCategory.ALL,
    val inlinePartVariants: Map<String, String> = emptyMap(),
    val searchQuery: String = "",
    val cartItems: List<CartItem> = emptyList(),
    val cartContextLabel: String = DEFAULT_CART_CONTEXT,
    val selectedDeliveryMode: DeliveryMode = DeliveryMode.STORE_PICKUP,
    val deliveryAddress: String = "",
    val activeModal: KarsysActiveModal = KarsysActiveModal.None,
    val authErrorMessage: String? = null,
    val addVehicleVariantError: String? = null,
    val toastMessage: String? = null
) {
    val isOffline: Boolean
        get() = networkMode == NetworkSimulationMode.OFFLINE

    val isGuest: Boolean
        get() = customer == null

    /**
     * Lista de repuestos filtrada por vehículo compatible (o universal), categoría y consulta textual.
     */
    val filteredCatalogParts: List<PartItem>
        get() {
            val query = searchQuery.trim().lowercase()
            val normalizedCodeQuery = query.replace("-", "").replace(" ", "")

            if (query.isNotEmpty() && remoteCodeSearchParts != null) {
                val merged = (remoteCodeSearchParts + partsCatalog).distinctBy { it.publicId }
                return merged.filter { part ->
                    val matchesRemoteHit = remoteCodeSearchParts.any { it.publicId == part.publicId }
                    val matchesLocalText = partMatchesText(part, query, normalizedCodeQuery)
                    val matchesCategory = partMatchesCategory(part, activeCategory)
                    val matchesVehicle = activeVehicleFilter?.let { filter ->
                        partMatchesVehicle(part, filter)
                    } ?: true
                    (matchesRemoteHit || matchesLocalText) && matchesCategory && matchesVehicle
                }
            }

            if (activeVehicleFilter != null && vehicleSearchParts != null) {
                return vehicleSearchParts.filter { part ->
                    partMatchesCategory(part, activeCategory) &&
                        (query.isEmpty() || partMatchesText(part, query, normalizedCodeQuery))
                }
            }

            return partsCatalog.filter { part ->
                val matchesVehicle = activeVehicleFilter?.let { filter ->
                    partMatchesVehicle(part, filter)
                } ?: true

                val matchesCategory = partMatchesCategory(part, activeCategory)
                val matchesSearch = query.isEmpty() || partMatchesText(part, query, normalizedCodeQuery)

                matchesVehicle && matchesCategory && matchesSearch
            }
        }

    val totalCartQuantity: Int
        get() = cartItems.sumOf { it.quantity }

    val totalCartUsd: String
        get() = BimonetaryCalculator.sumLinesUsd(
            cartItems.map { it.unitPriceUsd to it.quantity }
        )

    val formattedTotalCartUsd: String
        get() = BimonetaryCalculator.formatUsd(totalCartUsd)

    val formattedTotalCartVes: String
        get() = BimonetaryCalculator.formatVes(totalCartUsd, currentBcvRate, 1)

    val ordersAttentionCount: Int
        get() = if (isGuest) {
            0
        } else {
            orders.count {
                it.status == OrderSyncStatus.PENDING_OFFLINE ||
                    it.status == OrderSyncStatus.PENDING_CONFLICT
            }
        }

    val catalogSectionHeading: String
        get() = when {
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

    private fun partMatchesVehicle(part: PartItem, filter: ActiveVehicleFilter): Boolean {
        if (part.isUniversal) return true
        if (filter.carId != null && filter.carId in part.compatibleCarIds) return true
        if (part.brand == filter.brand && part.model == filter.model) return true
        return part.compatibleVehiclesLabel.contains("${filter.brand} ${filter.model}", ignoreCase = true)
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
        return part.name.lowercase().contains(query) ||
            part.oemCode.lowercase().contains(query) ||
            part.alternateCode.lowercase().contains(query) ||
            part.equivalence.lowercase().contains(query) ||
            part.brand.lowercase().contains(query) ||
            part.model.lowercase().contains(query) ||
            part.manufacturerBrand.lowercase().contains(query) ||
            (normalizedCodeQuery.isNotEmpty() && (normOem.contains(normalizedCodeQuery) || normAlt.contains(normalizedCodeQuery)))
    }

    companion object {
        const val DEFAULT_CART_CONTEXT = "Compra directa desde catálogo"
    }
}
