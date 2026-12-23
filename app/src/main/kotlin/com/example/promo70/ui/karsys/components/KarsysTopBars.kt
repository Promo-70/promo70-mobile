package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.model.CustomerProfile
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderHairline
import com.example.promo70.ui.theme.KarsysBorderPrimary
import com.example.promo70.ui.theme.KarsysBorderSecondary
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysSilverGray
import com.example.promo70.ui.theme.KarsysSurfacePrimaryHover
import com.example.promo70.ui.theme.KarsysSurfacePrimaryMid
import com.example.promo70.ui.theme.KarsysSurfacePrimarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSecondarySoft
import com.example.promo70.ui.theme.KarsysSurfaceSubtle
import com.example.promo70.ui.theme.KarsysTextSecondary
import com.example.promo70.ui.theme.KarsysTurquoise
import com.example.promo70.ui.theme.KarsysWhite

/**
 * Cabecera institucional de Karsys Motriz con emblema y botón opcional de cuenta/sesión.
 */
@Composable
fun KarsysBrandHeader(
    customer: CustomerProfile?,
    onAccountClick: () -> Unit,
    modifier: Modifier = Modifier,
    showAccountAction: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KarsysWhite)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(KarsysTurquoise, KarsysSurfacePrimaryHover)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "K",
                        color = KarsysWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column {
                    Text(
                        text = "Karsys",
                        style = MaterialTheme.typography.titleLarge,
                        color = KarsysBlack,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Autopartes y compatibilidad",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = KarsysTextSecondary
                    )
                }
            }

            if (showAccountAction) {
                Spacer(modifier = Modifier.width(8.dp))

                val isGuest = customer == null
                Surface(
                    onClick = onAccountClick,
                    shape = RoundedCornerShape(999.dp),
                    color = if (isGuest) KarsysBlack else KarsysSurfacePrimarySoft,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isGuest) KarsysBlack else KarsysBorderPrimary
                    ),
                    modifier = Modifier.widthIn(max = 185.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = if (isGuest) KarsysWhite else KarsysTurquoise,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = customer?.name ?: "Iniciar sesión",
                            color = if (isGuest) KarsysWhite else KarsysTurquoise,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)
    }
}

/**
 * Franja compacta de estado real de conectividad/servidor y tasa oficial vigente del BCV (RN-04, RNF-04).
 */
@Composable
fun KarsysStatusAndBcvStrip(
    isOffline: Boolean,
    bcvRate: String?,
    rateDateLabel: String? = null,
    rateFromCache: Boolean = false,
    modifier: Modifier = Modifier,
    serverReachable: Boolean? = null,
    lastSyncedAtLabel: String? = null,
    onStatusClick: () -> Unit = {},
    isInteractive: Boolean = true
) {
    val isAlertState = isOffline || serverReachable == false
    val containerColor = if (isAlertState) KarsysSurfaceSecondarySoft else KarsysWhite
    val borderColor = if (isAlertState) KarsysBorderSecondary else KarsysBorderHairline
    val statusTextColor = if (isAlertState) KarsysBurgundy else KarsysTextSecondary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val statusRowModifier = if (isInteractive) {
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onStatusClick)
                    .padding(vertical = 2.dp)
            } else {
                Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = statusRowModifier
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isAlertState) 7.dp else 9.dp)
                        .clip(CircleShape)
                        .background(
                            if (isAlertState) KarsysBurgundy else KarsysSurfacePrimaryMid
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isAlertState) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (serverReachable == true) KarsysTurquoise else KarsysSilverGray
                                )
                        )
                    }
                }
                val statusLabel = when {
                    isOffline && !lastSyncedAtLabel.isNullOrBlank() ->
                        "Sin conexión · Datos locales ($lastSyncedAtLabel)"
                    isOffline ->
                        "Sin conexión · Modo local"
                    serverReachable == true ->
                        "Catálogo conectado en tiempo real"
                    serverReachable == false && isInteractive ->
                        "Servidor sin respuesta · Configurar"
                    serverReachable == false ->
                        "Servidor sin respuesta"
                    else ->
                        "Conectando con el servidor..."
                }
                Text(
                    text = statusLabel,
                    color = statusTextColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (bcvRate != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isAlertState) KarsysWhite else KarsysSurfaceSubtle,
                    border = if (isAlertState) BorderStroke(1.dp, KarsysBorderSecondary) else null
                ) {
                    val dateSuffix = rateDateLabel?.let { " · $it" }.orEmpty()
                    val cacheSuffix = if (rateFromCache) " (sin conexión)" else ""
                    Text(
                        text = "Tasa BCV ${BimonetaryCalculator.formatBcvRate(bcvRate)}$dateSuffix$cacheSuffix",
                        color = if (isAlertState) KarsysBurgundy else KarsysBlack,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = borderColor)
    }
}
