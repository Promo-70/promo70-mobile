package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.PurchaseHistoryItem
import com.example.promo70.model.RepeatPurchaseRecord
import com.example.promo70.model.SalesOrder
import com.example.promo70.model.SavedVehicle
import com.example.promo70.model.VehicleFilterSource
import com.example.promo70.ui.karsys.KarsysBottomTab
import com.example.promo70.ui.karsys.KarsysClientUiState
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderDefault
import com.example.promo70.ui.theme.KarsysBorderHairline
import com.example.promo70.ui.theme.KarsysBorderPrimary
import com.example.promo70.ui.theme.KarsysBorderSecondary
import com.example.promo70.ui.theme.KarsysBorderStrong
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSilverGray
import com.example.promo70.ui.theme.KarsysSurfaceApp
import com.example.promo70.ui.theme.KarsysSurfacePrimaryMid
import com.example.promo70.ui.theme.KarsysSurfacePrimarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSecondarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSubtle
import com.example.promo70.ui.theme.KarsysTextMuted
import com.example.promo70.ui.theme.KarsysTextSecondary
import com.example.promo70.ui.theme.KarsysTurquoise
import com.example.promo70.ui.theme.KarsysWhite

/**
 * Contenido de la pestaña 2: Mis Vehículos (con Auth Gate para visitantes).
 */
@Composable
fun VehiclesTabContent(
    uiState: KarsysClientUiState,
    onOpenAuth: () -> Unit,
    onBackToCatalog: () -> Unit,
    onOpenAddVehicle: () -> Unit,
    onUseVehicleFilter: (String) -> Unit,
    onDeleteVehicle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mis Vehículos",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                if (!uiState.isGuest) {
                    Button(
                        onClick = onOpenAddVehicle,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KarsysTurquoise,
                            contentColor = KarsysWhite
                        )
                    ) {
                        Text(
                            text = "+ Agregar vehículo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (uiState.isGuest) {
            item {
                AuthGateCard(
                    title = "Tus carros listos en un toque",
                    description = "El catálogo es abierto sin cuenta. Al iniciar sesión o registrarte puedes guardar tus vehículos (o los de tus clientes si eres taller) para consultar repuestos compatibles al instante.",
                    primaryActionLabel = "Iniciar sesión o crear cuenta",
                    onPrimaryAction = onOpenAuth,
                    secondaryActionLabel = "Seguir viendo el catálogo",
                    onSecondaryAction = onBackToCatalog,
                    icon = { CarVectorIcon(tint = KarsysTurquoise, size = 24.dp) }
                )
            }
        } else if (uiState.savedVehicles.isEmpty()) {
            item {
                DashedEmptyStateCard(
                    message = "Aún no tienes carros en Mis Vehículos.\nPulsa + Agregar vehículo para guardar el primero."
                )
            }
        } else {
            items(uiState.savedVehicles, key = { it.publicId }) { vehicle ->
                val isFiltering = uiState.activeVehicleFilter?.source == VehicleFilterSource.SAVED &&
                    uiState.activeVehicleFilter.id == vehicle.publicId

                SavedVehicleCard(
                    vehicle = vehicle,
                    isFiltering = isFiltering,
                    onSearchParts = { onUseVehicleFilter(vehicle.publicId) },
                    onDelete = { onDeleteVehicle(vehicle.publicId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(64.dp)) }
    }
}

@Composable
private fun SavedVehicleCard(
    vehicle: SavedVehicle,
    isFiltering: Boolean,
    onSearchParts: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KarsysWhite,
        border = BorderStroke(
            width = if (isFiltering) 1.5.dp else 1.dp,
            color = if (isFiltering) KarsysTurquoise else KarsysBorderHairline
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(KarsysSurfacePrimaryMid),
                    contentAlignment = Alignment.Center
                ) {
                    CarVectorIcon(tint = KarsysTurquoise, size = 20.dp)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (vehicle.alias.ifBlank { "Vehículo guardado" }).uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = KarsysTextMuted,
                            letterSpacing = 0.4.sp
                        )
                        if (isFiltering) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = KarsysSurfacePrimarySoft
                            ) {
                                Text(
                                    text = "Filtrando",
                                    color = KarsysTurquoise,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${vehicle.brand} ${vehicle.model} ${vehicle.year}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysBlack
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val variantInfo = when {
                    vehicle.variantName == null -> "Todas las variantes"
                    vehicle.variantValue.isNotBlank() -> "${vehicle.variantName}: ${vehicle.variantValue}"
                    else -> "${vehicle.variantName}: pendiente"
                }
                CompatibilityChip(text = variantInfo, isPrimaryHighlight = true)

                if (vehicle.plate.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = KarsysSurfaceSubtle,
                        border = BorderStroke(1.dp, KarsysBorderStrong)
                    ) {
                        Text(
                            text = vehicle.plate,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = KarsysBlack,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Sin placa",
                        fontSize = 11.sp,
                        color = KarsysTextMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSearchParts,
                    modifier = Modifier.weight(2f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text(text = "Buscar repuestos", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderSecondary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysBurgundy)
                ) {
                    Text(text = "Eliminar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Contenido de la pestaña 3: Repetir compras anteriores (`GC-06`).
 */
@Composable
fun RepeatTabContent(
    uiState: KarsysClientUiState,
    onOpenAuth: () -> Unit,
    onRepeatPurchase: (String) -> Unit,
    onRefreshRemoteHistory: () -> Unit = {},
    onOpenRepeatPurchaseDraft: (PurchaseHistoryItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val remoteHistory = uiState.remoteRepeatHistoryState

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Compras anteriores",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                if (!uiState.isGuest && !uiState.isOffline) {
                    Surface(
                        onClick = onRefreshRemoteHistory,
                        enabled = !remoteHistory.isLoading,
                        shape = RoundedCornerShape(999.dp),
                        color = KarsysSurfacePrimarySoft,
                        border = BorderStroke(1.dp, KarsysBorderPrimary)
                    ) {
                        Text(
                            text = if (remoteHistory.isLoading) "Actualizando…" else "Actualizar",
                            color = KarsysTurquoise,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    SectionCountPill(text = "Recompra rápida")
                }
            }
        }

        if (uiState.isGuest) {
            item {
                AuthGateCard(
                    title = "Recompra en segundos",
                    description = "¿Haces mantenimiento periódico o compras para tu taller? Inicia sesión para consultar tu historial y repetir cualquier compra previa con precios actualizados.",
                    primaryActionLabel = "Iniciar sesión o crear cuenta",
                    onPrimaryAction = onOpenAuth,
                    icon = { RepeatCycleIcon(tint = KarsysTurquoise, size = 23.dp) }
                )
            }
        } else {
            if (remoteHistory.fromCache && !remoteHistory.updatedAtLabel.isNullOrBlank()) {
                item {
                    OrderInfoNoteBox(
                        text = "Mostrando historial en caché · Actualizado: ${remoteHistory.updatedAtLabel}",
                        containerColor = KarsysSurfaceSubtle,
                        borderColor = KarsysBorderHairline,
                        textColor = KarsysTextSecondary
                    )
                }
            }

            if (!remoteHistory.errorMessage.isNullOrBlank()) {
                item {
                    KarsysErrorBanner(message = remoteHistory.errorMessage)
                }
            }

            if (remoteHistory.isLoading && remoteHistory.items.isEmpty() && uiState.repeatHistory.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = KarsysTurquoise, strokeWidth = 2.5.dp)
                    }
                }
            } else if (remoteHistory.items.isEmpty() && uiState.repeatHistory.isEmpty()) {
                item {
                    DashedEmptyStateCard(
                        message = "Aún no tienes compras anteriores en tu historial para repetir."
                    )
                }
            } else {
                if (remoteHistory.items.isNotEmpty()) {
                    items(remoteHistory.items, key = { "remote-${it.productId}" }) { item ->
                        RemotePurchaseHistoryCard(
                            item = item,
                            isOffline = uiState.isOffline,
                            onOpenRepeatDraft = { onOpenRepeatPurchaseDraft(item) }
                        )
                    }
                }

                if (uiState.repeatHistory.isNotEmpty()) {
                    if (remoteHistory.items.isNotEmpty()) {
                        item {
                            Text(
                                text = "Historial local en dispositivo",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = KarsysTextSecondary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    items(uiState.repeatHistory, key = { it.id }) { record ->
                        RepeatHistoryCard(
                            record = record,
                            currentBcvRate = uiState.currentBcvRate,
                            onRepeat = { onRepeatPurchase(record.id) }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(64.dp)) }
    }
}

@Composable
private fun RepeatHistoryCard(
    record: RepeatPurchaseRecord,
    currentBcvRate: String?,
    onRepeat: () -> Unit
) {
    val totalUsd = BimonetaryCalculator.sumLinesUsd(
        record.items.map { it.unitPriceUsd to it.quantity }
    )
    val totalVes = currentBcvRate?.let { BimonetaryCalculator.formatVes(totalUsd, it, 1) }
    val summary = record.items.joinToString(" + ") { "${it.name} (×${it.quantity})" }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderHairline),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "COMPRA REGISTRADA",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysTextMuted,
                        letterSpacing = 0.4.sp
                    )
                    Text(
                        text = record.vehicleLabel,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysBlack
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SectionCountPill(text = record.dateLabel)
            }

            Text(
                text = "Piezas: $summary",
                fontSize = 12.sp,
                color = KarsysTextSecondary
            )

            HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = BimonetaryCalculator.formatUsd(totalUsd),
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    Text(
                        text = if (totalVes != null) "$totalVes VES hoy" else "VES no disponible",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysTextSecondary
                    )
                }

                Button(
                    onClick = onRepeat,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text(text = "Repetir compra", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Contenido de la pestaña 4: Mis Pedidos (seguimiento en línea `GC-08`/`GC-09` y pedidos locales).
 */
@Composable
fun OrdersTabContent(
    uiState: KarsysClientUiState,
    onOpenAuth: () -> Unit,
    onOpenCartCheckout: () -> Unit,
    onCancelOrder: (Int) -> Unit,
    onRefreshRemoteOrders: () -> Unit = {},
    onSelectRemoteOrderFilter: (CustomerOrderStatus?) -> Unit = {},
    onOpenRemoteOrderDetail: (String) -> Unit = {},
    onCancelRemoteOrder: (publicId: String, orderNumber: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val remoteOrders = uiState.remoteOrdersState
    val totalCount = remoteOrders.orders.size + uiState.orders.size

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mis Pedidos",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!uiState.isGuest && !uiState.isOffline) {
                        Surface(
                            onClick = onRefreshRemoteOrders,
                            enabled = !remoteOrders.isLoading,
                            shape = RoundedCornerShape(999.dp),
                            color = KarsysSurfacePrimarySoft,
                            border = BorderStroke(1.dp, KarsysBorderPrimary)
                        ) {
                            Text(
                                text = if (remoteOrders.isLoading) "Actualizando…" else "Actualizar",
                                color = KarsysTurquoise,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                    val countLabel = if (uiState.isGuest) {
                        "Invitado"
                    } else {
                        "$totalCount ${if (totalCount == 1) "pedido" else "pedidos"}"
                    }
                    SectionCountPill(text = countLabel)
                }
            }
        }

        if (uiState.isGuest) {
            item {
                val cartCount = uiState.totalCartQuantity
                AuthGateCard(
                    title = "Seguimiento de tus pedidos",
                    description = "Para confirmar compras, reservar repuestos y consultar el estado de tus entregas, inicia sesión o regístrate gratis.",
                    primaryActionLabel = if (cartCount > 0) {
                        "Ver mi carrito ($cartCount) y comprar"
                    } else {
                        "Iniciar sesión o crear cuenta"
                    },
                    onPrimaryAction = if (cartCount > 0) onOpenCartCheckout else onOpenAuth,
                    icon = { OrdersBagIcon(tint = KarsysTurquoise, size = 23.dp) }
                )
            }
        } else {
            if (remoteOrders.orders.isNotEmpty() || remoteOrders.statusFilter != null) {
                item {
                    val filterOptions: List<CustomerOrderStatus?> = listOf(null) + CustomerOrderStatus.entries
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(filterOptions) { status ->
                            val selected = remoteOrders.statusFilter == status
                            Surface(
                                onClick = { onSelectRemoteOrderFilter(status) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) KarsysTurquoise else KarsysWhite,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) KarsysTurquoise else KarsysBorderDefault
                                )
                            ) {
                                Text(
                                    text = status?.displayLabel ?: "Todos",
                                    color = if (selected) KarsysWhite else KarsysBlack,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (remoteOrders.fromCache && !remoteOrders.updatedAtLabel.isNullOrBlank()) {
                item {
                    OrderInfoNoteBox(
                        text = "Mostrando pedidos en caché · Actualizado: ${remoteOrders.updatedAtLabel}",
                        containerColor = KarsysSurfaceSubtle,
                        borderColor = KarsysBorderHairline,
                        textColor = KarsysTextSecondary
                    )
                }
            }

            if (!remoteOrders.errorMessage.isNullOrBlank()) {
                item {
                    KarsysErrorBanner(message = remoteOrders.errorMessage)
                }
            }

            if (remoteOrders.isLoading && remoteOrders.orders.isEmpty() && uiState.orders.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = KarsysTurquoise, strokeWidth = 2.5.dp)
                    }
                }
            } else if (remoteOrders.orders.isEmpty() && uiState.orders.isEmpty()) {
                item {
                    DashedEmptyStateCard(
                        message = "Aún no tienes pedidos activos.\nAgrega repuestos desde el catálogo para comprar."
                    )
                }
            } else {
                val filteredRemote = remoteOrders.filteredOrders
                if (remoteOrders.orders.isNotEmpty() && filteredRemote.isEmpty()) {
                    item {
                        DashedEmptyStateCard(
                            message = "No tienes pedidos en estado ${remoteOrders.statusFilter?.displayLabel.orEmpty()}."
                        )
                    }
                } else {
                    items(filteredRemote, key = { "remote-${it.publicId}" }) { order ->
                        RemoteOrderCard(
                            order = order,
                            isBusy = remoteOrders.busyOrderPublicId == order.publicId,
                            isOffline = uiState.isOffline,
                            onOpenDetail = { onOpenRemoteOrderDetail(order.publicId) },
                            onCancelClick = { onCancelRemoteOrder(order.publicId, order.orderNumber) }
                        )
                    }
                }

                if (uiState.orders.isNotEmpty()) {
                    if (remoteOrders.orders.isNotEmpty()) {
                        item {
                            Text(
                                text = "Pedidos locales en dispositivo",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = KarsysTextSecondary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    items(uiState.orders, key = { it.publicId }) { order ->
                        SalesOrderCard(
                            order = order,
                            onCancelClick = { onCancelOrder(order.sequenceNumber) }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(64.dp)) }
    }
}

@Composable
private fun SalesOrderCard(
    order: SalesOrder,
    onCancelClick: () -> Unit
) {
    val isConflict = order.status == OrderSyncStatus.PENDING_CONFLICT
    val isCancelled = order.status == OrderSyncStatus.CANCELLED
    val vesText = BimonetaryCalculator.formatVes(order.totalUsd, order.rateSnapshot, 1)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isCancelled) 0.68f else 1f),
        shape = RoundedCornerShape(18.dp),
        color = if (isConflict) KarsysSurfaceSecondarySoft else KarsysWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (isConflict) KarsysBurgundy else KarsysBorderHairline
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysBlack
                    )
                    Text(
                        text = "${order.createdAtLabel} · ${order.deliveryMode.displayName}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OrderStatusChip(status = order.status)
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = order.itemsSummary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = KarsysBlack
                )
                Text(
                    text = "Ref: ${order.vehicleReference}",
                    fontSize = 11.5.sp,
                    color = KarsysTextSecondary
                )
                Text(
                    text = "Idempotency-Key (UUIDv7): ${order.publicId.take(18)}…",
                    fontSize = 10.sp,
                    color = KarsysTextMuted
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = BimonetaryCalculator.formatUsd(order.totalUsd),
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                Text(
                    text = "$vesText VES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysTextSecondary
                )
            }

            when (order.status) {
                OrderSyncStatus.PENDING_OFFLINE -> {
                    OrderInfoNoteBox(
                        text = "Guardado localmente. Se sincronizará apenas recuperes conexión.",
                        containerColor = KarsysSurfaceSubtle,
                        borderColor = KarsysBorderHairline,
                        textColor = KarsysTextSecondary
                    )
                }
                OrderSyncStatus.RESERVED -> {
                    OrderInfoNoteBox(
                        text = "Tasa BCV garantizada: ${BimonetaryCalculator.formatBcvRate(order.rateSnapshot)} VES / USD mientras se valida tu pago.",
                        containerColor = KarsysSurfacePrimarySoft,
                        borderColor = KarsysBorderPrimary,
                        textColor = KarsysBlack
                    )
                }
                OrderSyncStatus.PENDING_CONFLICT -> {
                    val codePrefix = if (order.conflictCode.isNotBlank()) "[${order.conflictCode}] " else ""
                    OrderInfoNoteBox(
                        title = "${codePrefix}Discrepancia al sincronizar",
                        text = order.conflictReason,
                        containerColor = KarsysWhite,
                        borderColor = KarsysBorderSecondary,
                        textColor = KarsysBlack,
                        titleColor = KarsysBurgundy
                    )
                }
                OrderSyncStatus.CANCELLED -> {
                    val suffix = if (order.cancelReason.isNotBlank()) " Motivo: ${order.cancelReason}" else ""
                    OrderInfoNoteBox(
                        text = "Pedido anulado.$suffix",
                        containerColor = KarsysSurfaceSubtle,
                        borderColor = KarsysBorderHairline,
                        textColor = KarsysTextSecondary
                    )
                }
            }

            if (order.status != OrderSyncStatus.CANCELLED) {
                OutlinedButton(
                    onClick = onCancelClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderSecondary),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = KarsysWhite,
                        contentColor = KarsysBurgundy
                    )
                ) {
                    Text(text = "Cancelar pedido", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun OrderStatusChip(status: OrderSyncStatus) {
    val (bg, fg, border) = when (status) {
        OrderSyncStatus.PENDING_OFFLINE -> Triple(KarsysSurfaceSubtle, KarsysBlack, KarsysBorderStrong)
        OrderSyncStatus.RESERVED -> Triple(KarsysTurquoise, KarsysWhite, KarsysTurquoise)
        OrderSyncStatus.PENDING_CONFLICT -> Triple(KarsysBurgundy, KarsysWhite, KarsysBurgundy)
        OrderSyncStatus.CANCELLED -> Triple(KarsysSurfaceSubtle, KarsysTextSecondary, KarsysBorderDefault)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = status.displayLabel,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun OrderInfoNoteBox(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color,
    title: String? = null,
    titleColor: androidx.compose.ui.graphics.Color = KarsysBlack,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            lineHeight = 16.5.sp
        )
    }
}

@Composable
fun SectionCountPill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = KarsysSurfaceSubtle
    ) {
        Text(
            text = text,
            color = KarsysTextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun AuthGateCard(
    title: String,
    description: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    icon: @Composable () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderDefault),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(KarsysWhite, KarsysSurfaceApp)))
                .padding(horizontal = 18.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(KarsysSurfacePrimarySoft)
                    .border(1.dp, KarsysBorderPrimary, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }

            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = KarsysBlack,
                textAlign = TextAlign.Center
            )

            Text(
                text = description,
                fontSize = 12.5.sp,
                color = KarsysTextSecondary,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = onPrimaryAction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(
                    text = primaryActionLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (secondaryActionLabel != null && onSecondaryAction != null) {
                OutlinedButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderDefault),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysBlack)
                ) {
                    Text(
                        text = secondaryActionLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Barra flotante del carrito estilo cápsula moderna sobre la navegación inferior.
 */
@Composable
fun FloatingQuickCartBar(
    totalQuantity: Int,
    formattedTotalUsd: String,
    formattedTotalVes: String?,
    onOpenCart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = KarsysBlack,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$totalQuantity ${if (totalQuantity == 1) "producto" else "productos"} · $formattedTotalUsd",
                    color = KarsysWhite,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (formattedTotalVes != null) {
                    Text(
                        text = "$formattedTotalVes VES",
                        color = KarsysSilverGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Button(
                onClick = onOpenCart,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(
                    text = "Ver carrito →",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Barra de navegación inferior de 4 pestañas con píldora activa y badge de atención en Pedidos.
 */
@Composable
fun KarsysBottomNavigationBar(
    activeTab: KarsysBottomTab,
    ordersAttentionCount: Int,
    onSelectTab: (KarsysBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KarsysWhite)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            KarsysBottomTab.entries.forEach { tab ->
                val isSelected = activeTab == tab
                val tint = if (isSelected) KarsysTurquoise else KarsysSilverGray

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isSelected) KarsysSurfacePrimarySoft else KarsysWhite
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when (tab) {
                                    KarsysBottomTab.CATALOG -> CatalogGridIcon(tint = tint, size = 18.dp)
                                    KarsysBottomTab.VEHICLES -> CarVectorIcon(tint = tint, size = 19.dp)
                                    KarsysBottomTab.REPEAT -> RepeatCycleIcon(tint = tint, size = 18.dp)
                                    KarsysBottomTab.ORDERS -> OrdersBagIcon(tint = tint, size = 18.dp)
                                }
                            }

                            if (tab == KarsysBottomTab.ORDERS && ordersAttentionCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 4.dp, y = (-3).dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(KarsysBurgundy)
                                        .border(1.5.dp, KarsysWhite, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ordersAttentionCount.toString(),
                                        color = KarsysWhite,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        Text(
                            text = tab.label,
                            color = tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
