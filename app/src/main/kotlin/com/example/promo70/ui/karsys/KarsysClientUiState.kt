package com.example.promo70.ui.karsys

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
 * Hojas modales inferiores (`BottomSheet`) disponibles en el flujo del prototipo.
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
}

/**
 * Estado inmutable de la interfaz de usuario para el flujo de clientes de Karsys Motriz (UDF).
 */
data class KarsysClientUiState(
    val networkMode: NetworkSimulationMode = NetworkSimulationMode.ONLINE_OK,
    val isSyncingOrders: Boolean = false,
    val activeTab: KarsysBottomTab = KarsysBottomTab.CATALOG,
    val currentBcvRate: String = BimonetaryCalculator.RATE_BCV_BASE,
    val customer: CustomerProfile? = null,
    val savedVehicles: List<SavedVehicle> = emptyList(),
    val repeatHistory: List<RepeatPurchaseRecord> = emptyList(),
    val orders: List<SalesOrder> = emptyList(),
    val partsCatalog: List<PartItem> = emptyList(),
    val activeVehicleFilter: ActiveVehicleFilter? = null,
    val activeCategory: PartCategory = PartCategory.ALL,
    val inlinePartVariants: Map<String, String> = emptyMap(),
    val searchQuery: String = "",
    val cartItems: List<CartItem> = emptyList(),
    val cartContextLabel: String = DEFAULT_CART_CONTEXT,
    val selectedDeliveryMode: DeliveryMode = DeliveryMode.STORE_PICKUP,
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
            return partsCatalog.filter { part ->
                val matchesVehicle = activeVehicleFilter?.let { filter ->
                    part.isUniversal || (part.brand == filter.brand && part.model == filter.model)
                } ?: true

                val matchesCategory = activeCategory == PartCategory.ALL || part.category == activeCategory

                val matchesSearch = query.isEmpty() ||
                    part.name.lowercase().contains(query) ||
                    part.oemCode.lowercase().contains(query) ||
                    part.alternateCode.lowercase().contains(query) ||
                    part.equivalence.lowercase().contains(query) ||
                    part.brand.lowercase().contains(query) ||
                    part.model.lowercase().contains(query)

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

    companion object {
        const val DEFAULT_CART_CONTEXT = "Compra directa desde catálogo"
    }
}
