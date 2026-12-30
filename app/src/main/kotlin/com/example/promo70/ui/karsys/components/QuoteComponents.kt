package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.model.Quote
import com.example.promo70.model.QuoteStatus
import com.example.promo70.ui.karsys.QuotesState
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderHairline
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSurfacePrimarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSecondarySoft
import com.example.promo70.ui.theme.KarsysTextSecondary
import com.example.promo70.ui.theme.KarsysTurquoise
import com.example.promo70.ui.theme.KarsysWhite

@Composable
fun QuotesModalSheet(
    quotesState: QuotesState,
    isOffline: Boolean,
    onDismiss: () -> Unit,
    onOpenQuote: (String) -> Unit,
    onConvert: (String) -> Unit,
    onRequote: (String) -> Unit,
    onDismissRequote: () -> Unit
) {
    KarsysSheetContainer(title = "Mis cotizaciones", onDismiss = onDismiss) {
        if (quotesState.fromCache && !quotesState.updatedAtLabel.isNullOrBlank()) {
            Text(
                text = "Actualizado: ${quotesState.updatedAtLabel}",
                fontSize = 12.sp,
                color = KarsysTextSecondary
            )
        }
        if (isOffline) {
            Text(
                text = "Requiere conexión",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = KarsysBurgundy
            )
        }
        quotesState.requoteOfferFor?.let { expiredId ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = KarsysSurfaceSecondarySoft,
                border = BorderStroke(1.dp, KarsysBurgundy)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Esta cotización venció. ¿Recotizar a precios de hoy?",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysBlack
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onRequote(expiredId) },
                            enabled = !isOffline && quotesState.busyQuoteId == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KarsysTurquoise,
                                contentColor = KarsysWhite
                            )
                        ) {
                            Text("Recotizar a precios de hoy")
                        }
                        OutlinedButton(onClick = onDismissRequote) {
                            Text("Ahora no", color = KarsysBlack)
                        }
                    }
                }
            }
        }
        if (quotesState.quotes.isEmpty() && !quotesState.isLoading) {
            Text(
                text = "Todavía no tienes cotizaciones.",
                fontSize = 13.sp,
                color = KarsysTextSecondary
            )
        }
        quotesState.quotes.forEach { quote ->
            QuoteCard(
                quote = quote,
                isOffline = isOffline,
                busy = quotesState.busyQuoteId == quote.publicId,
                onOpen = { onOpenQuote(quote.publicId) },
                onConvert = { onConvert(quote.publicId) },
                onRequote = { onRequote(quote.publicId) }
            )
        }
    }
}

@Composable
fun QuoteDetailModalSheet(
    quote: Quote?,
    isOffline: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConvert: (String) -> Unit,
    onRequote: (String) -> Unit
) {
    KarsysSheetContainer(title = "Detalle de cotización", onDismiss = onDismiss) {
        if (quote == null) {
            Text("No se encontró la cotización.", color = KarsysTextSecondary, fontSize = 13.sp)
            return@KarsysSheetContainer
        }
        QuoteHeader(quote)
        quote.lines.forEach { line ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(line.name, fontWeight = FontWeight.SemiBold, color = KarsysBlack, fontSize = 13.sp)
                Text(
                    text = "${line.oemCode} · ${line.quantity} u · ${BimonetaryCalculator.formatUsd(line.unitPriceUsd)}",
                    fontSize = 12.sp,
                    color = KarsysTextSecondary
                )
                Text(
                    text = "Subtotal ${BimonetaryCalculator.formatUsd(line.subtotalUsd)} · ${line.subtotalVes} VES",
                    fontSize = 12.sp,
                    color = KarsysTextSecondary
                )
                val taxLineLabel = if (line.hasTax) {
                    "Impuesto (${line.taxPct}%): ${BimonetaryCalculator.formatUsd(line.taxAmountUsd)} · ${line.taxAmountVes} VES"
                } else {
                    "Exento de impuesto"
                }
                Text(
                    text = taxLineLabel,
                    fontSize = 11.5.sp,
                    color = KarsysTextSecondary
                )
            }
        }
        QuoteActions(
            quote = quote,
            isOffline = isOffline,
            busy = busy,
            onConvert = { onConvert(quote.publicId) },
            onRequote = { onRequote(quote.publicId) }
        )
    }
}

@Composable
private fun QuoteCard(
    quote: Quote,
    isOffline: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onConvert: () -> Unit,
    onRequote: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(12.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderHairline)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuoteHeader(quote)
            QuoteActions(
                quote = quote,
                isOffline = isOffline,
                busy = busy,
                onConvert = onConvert,
                onRequote = onRequote
            )
        }
    }
}

@Composable
private fun QuoteHeader(quote: Quote) {
    val statusColor = when (quote.status) {
        QuoteStatus.ACTIVE, QuoteStatus.CONFIRMED -> KarsysTurquoise
        QuoteStatus.EXPIRED, QuoteStatus.CANCELLED -> KarsysBurgundy
    }
    Text(
        text = quote.orderNumber,
        fontSize = 15.sp,
        fontWeight = FontWeight.ExtraBold,
        color = KarsysBlack
    )
    Text(
        text = quote.status.displayLabel,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = statusColor
    )
    if (!quote.validUntil.isNullOrBlank()) {
        Text(
            text = "Vigente hasta ${quote.validUntil}",
            fontSize = 12.sp,
            color = KarsysTextSecondary
        )
    }
    Text(
        text = "Subtotal ${BimonetaryCalculator.formatUsd(quote.effectiveSubtotalUsd)} · ${quote.effectiveSubtotalVes} VES",
        fontSize = 11.5.sp,
        color = KarsysTextSecondary
    )
    Text(
        text = if (quote.hasTax) {
            "Impuestos ${BimonetaryCalculator.formatUsd(quote.taxTotalUsd)} · ${quote.taxTotalVes} VES"
        } else {
            "Impuestos ${BimonetaryCalculator.formatUsd("0.00")} (Exento)"
        },
        fontSize = 11.5.sp,
        color = KarsysTextSecondary
    )
    Text(
        text = "Total ${BimonetaryCalculator.formatUsd(quote.totalUsd)} · ${quote.totalVes} VES",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = KarsysBlack
    )
    Text(
        text = "Tasa congelada ${quote.exchangeRateVes}",
        fontSize = 11.5.sp,
        color = KarsysTextSecondary
    )
}

@Composable
private fun QuoteActions(
    quote: Quote,
    isOffline: Boolean,
    busy: Boolean,
    onConvert: () -> Unit,
    onRequote: () -> Unit
) {
    Spacer(modifier = Modifier.height(4.dp))
    when (quote.status) {
        QuoteStatus.ACTIVE -> {
            Button(
                onClick = onConvert,
                enabled = !isOffline && !busy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(if (isOffline) "Requiere conexión" else "Convertir en pedido")
            }
        }
        QuoteStatus.EXPIRED -> {
            Button(
                onClick = onRequote,
                enabled = !isOffline && !busy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(if (isOffline) "Requiere conexión" else "Recotizar")
            }
        }
        QuoteStatus.CONFIRMED, QuoteStatus.CANCELLED -> Unit
    }
}

@Composable
fun QuoteRequestButton(
    quotesEnabled: Boolean,
    isOffline: Boolean,
    onRequestQuote: () -> Unit
) {
    val label = when {
        !quotesEnabled -> "Cotizaciones disponibles próximamente"
        isOffline -> "Requiere conexión"
        else -> "Solicitar cotización"
    }
    Button(
        onClick = onRequestQuote,
        enabled = quotesEnabled && !isOffline,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = KarsysTurquoise,
            contentColor = KarsysWhite,
            disabledContainerColor = KarsysSurfacePrimarySoft,
            disabledContentColor = KarsysTextSecondary
        )
    ) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}
