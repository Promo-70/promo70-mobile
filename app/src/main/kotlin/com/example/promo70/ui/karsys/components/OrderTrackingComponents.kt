package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.KarsysFormValidators
import com.example.promo70.model.CustomerOrder
import com.example.promo70.model.CustomerOrderPaymentStatus
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.CustomerReceipt
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.PurchaseHistoryItem
import com.example.promo70.ui.karsys.OrderDetailState
import com.example.promo70.ui.karsys.QuoteConvertCheckoutState
import com.example.promo70.ui.karsys.RepeatDraftCheckoutState
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderDefault
import com.example.promo70.ui.theme.KarsysBorderHairline
import com.example.promo70.ui.theme.KarsysBorderPrimary
import com.example.promo70.ui.theme.KarsysBorderSecondary
import com.example.promo70.ui.theme.KarsysBorderStrong
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSurfacePrimarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSecondarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSubtle
import com.example.promo70.ui.theme.KarsysTextMuted
import com.example.promo70.ui.theme.KarsysTextSecondary
import com.example.promo70.ui.theme.KarsysTurquoise
import com.example.promo70.ui.theme.KarsysWhite
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Tarjeta de pedido en línea proveniente del backend (`myOrders`, `GC-08` / `GC-09`).
 */
@Composable
fun RemoteOrderCard(
    order: CustomerOrder,
    isBusy: Boolean,
    isOffline: Boolean,
    onOpenDetail: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCancelled = order.status == CustomerOrderStatus.CANCELLED
    val hasPaymentIssue = order.paymentStatus == CustomerOrderPaymentStatus.REJECTED && !isCancelled

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isCancelled) 0.72f else 1f)
            .clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(18.dp),
        color = if (hasPaymentIssue) KarsysSurfaceSecondarySoft else KarsysWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasPaymentIssue) KarsysBurgundy else KarsysBorderHairline
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.orderNumber,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    Text(
                        text = "${formatOrderTimestamp(order.receivedAt)} · ${order.deliveryType.displayName}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                RemoteOrderStatusBadge(status = order.status)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PaymentStatusBadge(status = order.paymentStatus)
                if (order.isCreditSale) {
                    SectionCountPill(text = "Crédito")
                }
                if (order.lines.isNotEmpty()) {
                    SectionCountPill(
                        text = "${order.lines.size} ${if (order.lines.size == 1) "línea" else "líneas"}"
                    )
                }
            }

            if (order.lines.isNotEmpty()) {
                val summary = order.lines.take(2).joinToString(" + ") { "${it.name} (×${it.qty})" } +
                    if (order.lines.size > 2) " +${order.lines.size - 2} más" else ""
                Text(
                    text = summary,
                    fontSize = 12.sp,
                    color = KarsysTextSecondary,
                    lineHeight = 16.sp
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SummaryRow(
                    label = "Subtotal",
                    value = "${BimonetaryCalculator.formatUsd(order.subtotalUsd)} · ${order.subtotalVes} VES"
                )
                SummaryRow(
                    label = "Impuestos",
                    value = if (order.hasTax) {
                        "${BimonetaryCalculator.formatUsd(order.taxTotalUsd)} · ${order.taxTotalVes} VES"
                    } else {
                        "${BimonetaryCalculator.formatUsd("0.00")} (Exento)"
                    }
                )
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
                        text = "${order.totalVes} VES",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysTextSecondary
                    )
                }
                Text(
                    text = "Tasa congelada ${BimonetaryCalculator.formatBcvRate(order.exchangeRateVes)} VES / USD",
                    fontSize = 10.5.sp,
                    color = KarsysTextMuted
                )
            }

            if (order.hasPendingBalance && !isCancelled) {
                OrderInfoNoteBox(
                    text = "Saldo pendiente: ${BimonetaryCalculator.formatUsd(order.balanceDueUsd)}" +
                        (order.dueDate?.let { " · Vence: ${formatOrderDateOnly(it)}" } ?: ""),
                    containerColor = KarsysSurfacePrimarySoft,
                    borderColor = KarsysBorderPrimary,
                    textColor = KarsysBlack
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenDetail,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysTurquoise)
                ) {
                    Text(text = "Ver seguimiento", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                if (order.canCustomerCancel) {
                    OutlinedButton(
                        onClick = onCancelClick,
                        enabled = !isBusy && !isOffline,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, KarsysBorderSecondary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysBurgundy)
                    ) {
                        Text(
                            text = if (isBusy) "Cancelando…" else "Cancelar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Hoja modal de detalle y seguimiento de un pedido remoto con línea de tiempo,
 * impuestos, pagos, recompra rápida y comprobante FC (`GC-08`, `GC-09`, `AF-06`).
 */
@Composable
fun RemoteOrderDetailModalSheet(
    detailState: OrderDetailState,
    isOffline: Boolean,
    onDismiss: () -> Unit,
    onLoadReceipt: (String) -> Unit,
    onRepeatOrder: (CustomerOrder) -> Unit,
    onRequestCancel: (publicId: String, orderNumber: String) -> Unit
) {
    val order = detailState.order
    KarsysSheetContainer(
        title = order?.orderNumber ?: "Seguimiento de pedido",
        onDismiss = onDismiss
    ) {
        if (detailState.isLoading && order == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = KarsysTurquoise, strokeWidth = 2.5.dp)
            }
            return@KarsysSheetContainer
        }

        if (order == null) {
            Text(
                text = "No se pudo cargar la información del pedido.",
                fontSize = 13.sp,
                color = KarsysTextSecondary
            )
            return@KarsysSheetContainer
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RemoteOrderStatusBadge(status = order.status)
                PaymentStatusBadge(status = order.paymentStatus)
            }

            if (detailState.isLoading) {
                Text(
                    text = "Actualizando información del pedido…",
                    fontSize = 11.5.sp,
                    color = KarsysTextSecondary
                )
            }

            // Línea de tiempo
            if (order.timeline.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = KarsysSurfaceSubtle,
                    border = BorderStroke(1.dp, KarsysBorderHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Línea de tiempo",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = KarsysBlack
                        )
                        order.timeline.forEach { event ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (event.status == CustomerOrderStatus.CANCELLED) {
                                                KarsysBurgundy
                                            } else {
                                                KarsysTurquoise
                                            }
                                        )
                                )
                                Text(
                                    text = event.status.displayLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KarsysBlack,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatOrderTimestamp(event.at),
                                    fontSize = 11.5.sp,
                                    color = KarsysTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Entrega
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = KarsysWhite,
                border = BorderStroke(1.dp, KarsysBorderHairline)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Entrega · ${order.deliveryType.displayName}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    if (!order.deliveryAddress.isNullOrBlank()) {
                        Text(
                            text = "Dirección: ${order.deliveryAddress}",
                            fontSize = 12.sp,
                            color = KarsysTextSecondary
                        )
                    }
                    if (!order.authorizedReceiver.isNullOrBlank()) {
                        Text(
                            text = "Recibe: ${order.authorizedReceiver}",
                            fontSize = 12.sp,
                            color = KarsysTextSecondary
                        )
                    }
                    if (!order.cancelReason.isNullOrBlank()) {
                        Text(
                            text = "Motivo de cancelación: ${order.cancelReason}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KarsysBurgundy
                        )
                    }
                }
            }

            // Repuestos e impuestos
            if (order.lines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Repuestos (${order.lines.size})",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    order.lines.forEach { line ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = KarsysWhite,
                            border = BorderStroke(1.dp, KarsysBorderHairline)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = line.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KarsysBlack
                                )
                                Text(
                                    text = "${line.internalSku} · Cant. ${line.qty} · ${BimonetaryCalculator.formatUsd(line.unitPriceUsd)}",
                                    fontSize = 11.5.sp,
                                    color = KarsysTextSecondary
                                )
                                Text(
                                    text = "Subtotal ${BimonetaryCalculator.formatUsd(line.subtotalUsd)} · ${line.subtotalVes} VES",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KarsysBlack
                                )
                                Text(
                                    text = if (line.hasTax) {
                                        "Impuesto (${line.taxPct}%): ${BimonetaryCalculator.formatUsd(line.taxAmountUsd)} · ${line.taxAmountVes} VES"
                                    } else {
                                        "Exento de impuesto"
                                    },
                                    fontSize = 11.sp,
                                    color = KarsysTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Resumen bimonetario e impuestos
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = KarsysSurfacePrimarySoft,
                border = BorderStroke(1.dp, KarsysBorderPrimary)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SummaryRow(
                        "Subtotal",
                        "${BimonetaryCalculator.formatUsd(order.subtotalUsd)} · ${order.subtotalVes} VES"
                    )
                    SummaryRow(
                        "Impuestos",
                        if (order.hasTax) {
                            "${BimonetaryCalculator.formatUsd(order.taxTotalUsd)} · ${order.taxTotalVes} VES"
                        } else {
                            "${BimonetaryCalculator.formatUsd("0.00")} (Exento)"
                        }
                    )
                    HorizontalDivider(thickness = 1.dp, color = KarsysBorderPrimary)
                    SummaryRow(
                        "Total USD",
                        BimonetaryCalculator.formatUsd(order.totalUsd),
                        emphasize = true
                    )
                    SummaryRow("Total VES", "${order.totalVes} VES")
                    SummaryRow(
                        "Tasa BCV congelada",
                        "${BimonetaryCalculator.formatBcvRate(order.exchangeRateVes)} VES / USD"
                    )
                    if (order.hasPendingBalance) {
                        SummaryRow(
                            "Saldo pendiente",
                            BimonetaryCalculator.formatUsd(order.balanceDueUsd),
                            emphasize = true
                        )
                    }
                    if (!order.dueDate.isNullOrBlank()) {
                        SummaryRow("Vencimiento crédito", formatOrderDateOnly(order.dueDate))
                    }
                }
            }

            // Pagos reportados
            if (order.payments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Pagos reportados (${order.payments.size})",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    order.payments.forEach { payment ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = KarsysWhite,
                            border = BorderStroke(
                                1.dp,
                                if (payment.status == CustomerOrderPaymentStatus.REJECTED) {
                                    KarsysBorderSecondary
                                } else {
                                    KarsysBorderHairline
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = BimonetaryCalculator.formatUsd(payment.amountUsdEquivalent),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = KarsysBlack
                                    )
                                    PaymentStatusBadge(status = payment.status)
                                }
                                Text(
                                    text = "Fecha: ${formatOrderTimestamp(payment.paymentDate)}" +
                                        (payment.referenceNumber?.let { " · Ref: $it" } ?: ""),
                                    fontSize = 11.5.sp,
                                    color = KarsysTextSecondary
                                )
                                if (!payment.rejectionReason.isNullOrBlank()) {
                                    Text(
                                        text = "Motivo de rechazo: ${payment.rejectionReason}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = KarsysBurgundy
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Comprobante FC (AF-06)
            if (order.status != CustomerOrderStatus.CANCELLED) {
                ReceiptSectionCard(
                    receipt = detailState.receipt,
                    isLoading = detailState.isLoadingReceipt,
                    errorMessage = detailState.receiptErrorMessage,
                    isOffline = isOffline,
                    onLoadReceipt = { onLoadReceipt(order.publicId) }
                )
            }

            // Acciones finales
            if (order.lines.isNotEmpty()) {
                Button(
                    onClick = { onRepeatOrder(order) },
                    enabled = !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text(
                        text = if (isOffline) "Requiere conexión para repetir" else "Repetir estos repuestos",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (order.canCustomerCancel) {
                OutlinedButton(
                    onClick = { onRequestCancel(order.publicId, order.orderNumber) },
                    enabled = !isOffline && !detailState.isCancelling,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderSecondary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysBurgundy)
                ) {
                    Text(
                        text = if (detailState.isCancelling) "Cancelando pedido…" else "Cancelar pedido",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiptSectionCard(
    receipt: CustomerReceipt?,
    isLoading: Boolean,
    errorMessage: String?,
    isOffline: Boolean,
    onLoadReceipt: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderDefault)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Comprobante interno FC",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                if (receipt != null) {
                    SectionCountPill(text = receipt.documentNumber)
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                KarsysErrorBanner(message = errorMessage)
            }

            if (receipt == null) {
                OutlinedButton(
                    onClick = onLoadReceipt,
                    enabled = !isLoading && !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysTurquoise)
                ) {
                    Text(
                        text = when {
                            isLoading -> "Consultando comprobante…"
                            isOffline -> "Requiere conexión"
                            else -> "Consultar comprobante FC"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text(
                    text = "Emitido: ${formatOrderTimestamp(receipt.issueDate)} · Tasa ${BimonetaryCalculator.formatBcvRate(receipt.exchangeRateVes)} VES / USD",
                    fontSize = 11.5.sp,
                    color = KarsysTextSecondary
                )
                receipt.lines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = line.productName.ifBlank { "Repuesto #${line.productId}" },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KarsysBlack
                            )
                            Text(
                                text = "${line.oemCode.ifBlank { "SKU" }} · ×${line.qty} · Imp. ${BimonetaryCalculator.formatUsd(line.taxAmountUsd)}",
                                fontSize = 11.sp,
                                color = KarsysTextSecondary
                            )
                        }
                        Text(
                            text = BimonetaryCalculator.formatUsd(line.totalUsd),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = KarsysBlack
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)
                SummaryRow("Subtotal comprobante", BimonetaryCalculator.formatUsd(receipt.subtotalUsd))
                SummaryRow(
                    "Impuestos",
                    if (receipt.hasTax) {
                        BimonetaryCalculator.formatUsd(receipt.taxTotalUsd)
                    } else {
                        "${BimonetaryCalculator.formatUsd("0.00")} (Exento)"
                    }
                )
                SummaryRow(
                    "Total comprobante",
                    "${BimonetaryCalculator.formatUsd(receipt.totalUsd)} · ${receipt.totalVes} VES",
                    emphasize = true
                )
            }
        }
    }
}

/**
 * Modal de confirmación para cancelar un pedido en línea mediante `cancelMyOrder` (`GC-09`).
 */
@Composable
fun CancelRemoteOrderModalSheet(
    orderNumber: String,
    isCancelling: Boolean,
    onDismiss: () -> Unit,
    onConfirmCancel: () -> Unit
) {
    KarsysSheetContainer(title = "Cancelar $orderNumber", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OrderInfoNoteBox(
                text = "Al cancelar el pedido se liberarán las reservas de inventario asociadas. Esta acción solo aplica mientras el pedido esté en estado Recibido y sin pago verificado.",
                containerColor = KarsysSurfaceSecondarySoft,
                borderColor = KarsysBorderSecondary,
                textColor = KarsysBlack
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isCancelling,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderDefault),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KarsysBlack)
                ) {
                    Text(text = "Mantener", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onConfirmCancel,
                    enabled = !isCancelling,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysBurgundy,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text(
                        text = if (isCancelling) "Cancelando…" else "Confirmar cancelación",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Hoja modal de recompra valorizada (`orderDraft`) y confirmación (`placeOrder`, `GC-05` / `GC-06`).
 */
@Composable
fun RepeatOrderDraftModalSheet(
    state: RepeatDraftCheckoutState,
    isOffline: Boolean,
    onDismiss: () -> Unit,
    onUpdateLineQty: (productId: String, delta: Int) -> Unit,
    onSelectDeliveryMode: (DeliveryMode) -> Unit,
    onAddressChange: (String) -> Unit,
    onReceiverChange: (String) -> Unit,
    onConfirmOrder: () -> Unit
) {
    KarsysSheetContainer(
        title = state.sourceTitle.ifBlank { "Repetir compra" },
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.errorMessage.isNullOrBlank()) {
                KarsysErrorBanner(message = state.errorMessage)
            }

            if (state.isLoadingDraft && state.draft == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = KarsysTurquoise, strokeWidth = 2.5.dp)
                }
                return@KarsysSheetContainer
            }

            val draft = state.draft
            if (draft != null) {
                if (draft.omittedProductIds.isNotEmpty()) {
                    OrderInfoNoteBox(
                        text = "Se omitieron ${draft.omittedProductIds.size} repuesto(s) que ya no están activos en catálogo.",
                        containerColor = KarsysSurfaceSecondarySoft,
                        borderColor = KarsysBorderSecondary,
                        textColor = KarsysBlack
                    )
                }

                if (draft.lines.isEmpty()) {
                    OrderInfoNoteBox(
                        text = "Ninguno de los repuestos seleccionados está disponible en este momento.",
                        containerColor = KarsysSurfaceSubtle,
                        borderColor = KarsysBorderHairline,
                        textColor = KarsysTextSecondary
                    )
                } else {
                    draft.lines.forEach { line ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = KarsysWhite,
                            border = BorderStroke(
                                1.dp,
                                if (line.inStock) KarsysBorderHairline else KarsysBorderSecondary
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = line.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = KarsysBlack
                                        )
                                        Text(
                                            text = "${line.internalSku} · ${BimonetaryCalculator.formatUsd(line.unitPriceUsd)} c/u",
                                            fontSize = 11.5.sp,
                                            color = KarsysTextSecondary
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (line.inStock) KarsysSurfacePrimarySoft else KarsysSurfaceSecondarySoft
                                    ) {
                                        Text(
                                            text = if (line.inStock) "Disponible" else "Sin disponibilidad",
                                            color = if (line.inStock) KarsysTurquoise else KarsysBurgundy,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onUpdateLineQty(line.productId, -1) },
                                            enabled = !state.isLoadingDraft && !state.isSubmitting,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("-", fontWeight = FontWeight.ExtraBold, color = KarsysBlack)
                                        }
                                        Text(
                                            text = line.qty,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = KarsysBlack
                                        )
                                        OutlinedButton(
                                            onClick = { onUpdateLineQty(line.productId, 1) },
                                            enabled = !state.isLoadingDraft && !state.isSubmitting,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("+", fontWeight = FontWeight.ExtraBold, color = KarsysBlack)
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = BimonetaryCalculator.formatUsd(line.subtotalUsd),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = KarsysBlack
                                        )
                                        Text(
                                            text = if (line.hasTax) {
                                                "+ Imp. (${line.taxPct}%): ${BimonetaryCalculator.formatUsd(line.taxAmountUsd)}"
                                            } else {
                                                "Exento"
                                            },
                                            fontSize = 10.5.sp,
                                            color = KarsysTextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Totales del borrador
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = KarsysSurfacePrimarySoft,
                        border = BorderStroke(1.dp, KarsysBorderPrimary)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SummaryRow(
                                "Subtotal",
                                "${BimonetaryCalculator.formatUsd(draft.subtotalUsd)} · ${draft.subtotalVes} VES"
                            )
                            SummaryRow(
                                "Impuestos",
                                if (draft.hasTax) {
                                    "${BimonetaryCalculator.formatUsd(draft.taxTotalUsd)} · ${draft.taxTotalVes} VES"
                                } else {
                                    "${BimonetaryCalculator.formatUsd("0.00")} (Exento)"
                                }
                            )
                            HorizontalDivider(thickness = 1.dp, color = KarsysBorderPrimary)
                            SummaryRow(
                                "Total a pagar",
                                "${BimonetaryCalculator.formatUsd(draft.totalUsd)} · ${draft.totalVes} VES",
                                emphasize = true
                            )
                            SummaryRow(
                                "Tasa BCV vigente",
                                "${BimonetaryCalculator.formatBcvRate(draft.rate.value)} VES / USD"
                            )
                        }
                    }

                    // Modalidad de entrega
                    DeliveryDetailsSection(
                        deliveryMode = state.deliveryMode,
                        deliveryAddress = state.deliveryAddress,
                        authorizedReceiver = state.authorizedReceiver,
                        fieldErrors = state.fieldErrors,
                        enabled = !state.isSubmitting,
                        onSelectDeliveryMode = onSelectDeliveryMode,
                        onAddressChange = onAddressChange,
                        onReceiverChange = onReceiverChange
                    )

                    Button(
                        onClick = onConfirmOrder,
                        enabled = !isOffline && !state.isLoadingDraft && !state.isSubmitting && draft.allInStock,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KarsysTurquoise,
                            contentColor = KarsysWhite
                        )
                    ) {
                        Text(
                            text = when {
                                state.isSubmitting -> "Confirmando pedido…"
                                isOffline -> "Requiere conexión"
                                !draft.allInStock -> "Sin disponibilidad suficiente"
                                else -> "Confirmar pedido · ${BimonetaryCalculator.formatUsd(draft.totalUsd)}"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Hoja modal para elegir modalidad de entrega al convertir una cotización en pedido (`placeOrder(quotePublicId)`).
 */
@Composable
fun ConvertQuoteCheckoutModalSheet(
    state: QuoteConvertCheckoutState,
    isOffline: Boolean,
    onDismiss: () -> Unit,
    onSelectDeliveryMode: (DeliveryMode) -> Unit,
    onAddressChange: (String) -> Unit,
    onReceiverChange: (String) -> Unit,
    onConfirmConvert: () -> Unit
) {
    KarsysSheetContainer(
        title = "Confirmar ${state.orderNumber}",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Selecciona cómo deseas recibir tu pedido antes de confirmar la cotización.",
                fontSize = 12.5.sp,
                color = KarsysTextSecondary
            )

            DeliveryDetailsSection(
                deliveryMode = state.deliveryMode,
                deliveryAddress = state.deliveryAddress,
                authorizedReceiver = state.authorizedReceiver,
                fieldErrors = state.fieldErrors,
                enabled = !state.isSubmitting,
                onSelectDeliveryMode = onSelectDeliveryMode,
                onAddressChange = onAddressChange,
                onReceiverChange = onReceiverChange
            )

            Button(
                onClick = onConfirmConvert,
                enabled = !isOffline && !state.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(
                    text = when {
                        state.isSubmitting -> "Confirmando pedido…"
                        isOffline -> "Requiere conexión"
                        else -> "Confirmar pedido en línea"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Tarjeta de producto del historial remoto de compras (`myPurchaseHistory`, `GC-06`).
 */
@Composable
fun RemotePurchaseHistoryCard(
    item: PurchaseHistoryItem,
    isOffline: Boolean,
    onOpenRepeatDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderHairline),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.internalSku,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysTextMuted,
                        letterSpacing = 0.4.sp
                    )
                    Text(
                        text = item.name,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysBlack
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SectionCountPill(
                    text = "${item.timesPurchased} ${if (item.timesPurchased == 1) "compra" else "compras"}"
                )
            }

            Text(
                text = "Última cantidad: ${item.lastQty} u · Total acumulado: ${item.totalQty} u · Última compra: ${formatOrderDateOnly(item.lastPurchasedAt)}",
                fontSize = 11.5.sp,
                color = KarsysTextSecondary
            )

            Button(
                onClick = onOpenRepeatDraft,
                enabled = !isOffline,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(
                    text = if (isOffline) "Requiere conexión para cotizar" else "Cotizar y repetir",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun DeliveryDetailsSection(
    deliveryMode: DeliveryMode,
    deliveryAddress: String,
    authorizedReceiver: String,
    fieldErrors: Map<String, String>,
    enabled: Boolean,
    onSelectDeliveryMode: (DeliveryMode) -> Unit,
    onAddressChange: (String) -> Unit,
    onReceiverChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Modalidad de entrega",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = KarsysBlack
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeliveryModeOptionChip(
                label = DeliveryMode.STORE_PICKUP.displayName,
                selected = deliveryMode == DeliveryMode.STORE_PICKUP,
                enabled = enabled,
                onClick = { onSelectDeliveryMode(DeliveryMode.STORE_PICKUP) },
                modifier = Modifier.weight(1f)
            )
            DeliveryModeOptionChip(
                label = DeliveryMode.DISPATCH.displayName,
                selected = deliveryMode == DeliveryMode.DISPATCH,
                enabled = enabled,
                onClick = { onSelectDeliveryMode(DeliveryMode.DISPATCH) },
                modifier = Modifier.weight(1f)
            )
        }

        if (deliveryMode == DeliveryMode.DISPATCH) {
            val addressError = fieldErrors[KarsysFormValidators.FIELD_ADDRESS]
            val receiverError = fieldErrors[KarsysFormValidators.FIELD_AUTHORIZED_RECEIVER]

            Column {
                OutlinedTextField(
                    value = deliveryAddress,
                    onValueChange = onAddressChange,
                    enabled = enabled,
                    isError = !addressError.isNullOrBlank(),
                    label = { Text("Dirección de entrega") },
                    placeholder = { Text("Av. Lara con Calle 5, Barquisimeto") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = KarsysTurquoise,
                        unfocusedBorderColor = KarsysBorderDefault,
                        errorBorderColor = KarsysBurgundy,
                        focusedLabelColor = KarsysTurquoise
                    )
                )
                KarsysFieldErrorText(error = addressError)
            }

            Column {
                OutlinedTextField(
                    value = authorizedReceiver,
                    onValueChange = onReceiverChange,
                    enabled = enabled,
                    singleLine = true,
                    isError = !receiverError.isNullOrBlank(),
                    label = { Text("Persona autorizada para recibir") },
                    placeholder = { Text("Nombre y apellido") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = KarsysTurquoise,
                        unfocusedBorderColor = KarsysBorderDefault,
                        errorBorderColor = KarsysBurgundy,
                        focusedLabelColor = KarsysTurquoise
                    )
                )
                KarsysFieldErrorText(error = receiverError)
            }
        }
    }
}

@Composable
private fun DeliveryModeOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) KarsysSurfacePrimarySoft else KarsysWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) KarsysTurquoise else KarsysBorderDefault
        )
    ) {
        Text(
            text = label,
            color = if (selected) KarsysTurquoise else KarsysBlack,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun RemoteOrderStatusBadge(
    status: CustomerOrderStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg, border) = when (status) {
        CustomerOrderStatus.RECEIVED -> Triple(KarsysSurfacePrimarySoft, KarsysTurquoise, KarsysBorderPrimary)
        CustomerOrderStatus.SENT -> Triple(KarsysTurquoise, KarsysWhite, KarsysTurquoise)
        CustomerOrderStatus.DELIVERED -> Triple(KarsysBlack, KarsysWhite, KarsysBlack)
        CustomerOrderStatus.CANCELLED -> Triple(KarsysSurfaceSubtle, KarsysTextSecondary, KarsysBorderStrong)
    }
    Surface(
        modifier = modifier,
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
fun PaymentStatusBadge(
    status: CustomerOrderPaymentStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg, border) = when (status) {
        CustomerOrderPaymentStatus.NONE -> Triple(KarsysSurfaceSubtle, KarsysTextSecondary, KarsysBorderHairline)
        CustomerOrderPaymentStatus.REPORTED -> Triple(KarsysSurfacePrimarySoft, KarsysTurquoise, KarsysBorderPrimary)
        CustomerOrderPaymentStatus.VERIFIED -> Triple(KarsysTurquoise, KarsysWhite, KarsysTurquoise)
        CustomerOrderPaymentStatus.REJECTED -> Triple(KarsysBurgundy, KarsysWhite, KarsysBurgundy)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = status.displayLabel,
            color = fg,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = if (emphasize) 12.5.sp else 11.5.sp,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasize) KarsysBlack else KarsysTextSecondary
        )
        Text(
            text = value,
            fontSize = if (emphasize) 13.sp else 11.5.sp,
            fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = KarsysBlack
        )
    }
}

private fun formatOrderTimestamp(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(raw.take(19))
        if (parsed != null) {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(parsed)
        } else {
            raw
        }
    }.getOrDefault(raw)
}

private fun formatOrderDateOnly(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(raw.take(10))
        if (parsed != null) {
            SimpleDateFormat("dd/MM/yyyy", Locale.US).format(parsed)
        } else {
            raw
        }
    }.getOrDefault(raw)
}
