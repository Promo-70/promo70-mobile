package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import com.example.promo70.model.NetworkSimulationMode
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
 * Barra superior de entorno de demostración para alternar estados de red (`En línea`,
 * `Sin conexión`, `Reconectar (Conflicto)`).
 */
@Composable
fun KarsysSimulationTopBar(
    networkMode: NetworkSimulationMode,
    onSelectMode: (NetworkSimulationMode) -> Unit,
    modifier: Modifier = Modifier,
    serverReachable: Boolean? = null,
    onOpenServerConfig: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KarsysBlack)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (networkMode == NetworkSimulationMode.OFFLINE) {
                                KarsysBurgundy
                            } else {
                                KarsysTurquoise
                            }
                        )
                )
                Text(
                    text = "Karsys Mobile · Entorno de demostración",
                    color = KarsysWhite.copy(alpha = 0.88f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            val apiDotColor = when (serverReachable) {
                true -> KarsysTurquoise
                false -> KarsysBurgundy
                null -> KarsysSilverGray
            }
            Surface(
                onClick = onOpenServerConfig,
                shape = RoundedCornerShape(999.dp),
                color = KarsysWhite.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, KarsysSilverGray.copy(alpha = 0.30f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(apiDotColor)
                    )
                    Text(
                        text = "API / Servidor",
                        color = KarsysWhite.copy(alpha = 0.92f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .clip(RoundedCornerShape(9.dp))
                .background(KarsysWhite.copy(alpha = 0.08f))
                .border(1.dp, KarsysSilverGray.copy(alpha = 0.24f), RoundedCornerShape(9.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NetworkSimulationMode.entries.forEach { mode ->
                val isSelected = networkMode == mode
                val bgColor = when {
                    !isSelected -> KarsysBlack.copy(alpha = 0f)
                    mode == NetworkSimulationMode.ONLINE_OK -> KarsysTurquoise
                    else -> KarsysBurgundy
                }
                val textColor = if (isSelected) KarsysWhite else KarsysWhite.copy(alpha = 0.76f)

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(bgColor)
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = mode.label,
                        color = textColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Cabecera institucional de Karsys Motriz con emblema y botón de cuenta/sesión.
 */
@Composable
fun KarsysBrandHeader(
    customer: CustomerProfile?,
    onAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().background(KarsysWhite)) {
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
        HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)
    }
}

/**
 * Franja compacta de estado operativo y tasa oficial vigente del BCV (RN-04, RNF-04).
 */
@Composable
fun KarsysStatusAndBcvStrip(
    isOffline: Boolean,
    bcvRate: String,
    modifier: Modifier = Modifier,
    serverReachable: Boolean? = null
) {
    val containerColor = if (isOffline) KarsysSurfaceSecondarySoft else KarsysWhite
    val borderColor = if (isOffline) KarsysBorderSecondary else KarsysBorderHairline
    val statusTextColor = if (isOffline) KarsysBurgundy else KarsysTextSecondary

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isOffline) 7.dp else 9.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOffline) KarsysBurgundy else KarsysSurfacePrimaryMid
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isOffline) {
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
                    isOffline -> "Sin conexión · Stock estimado (08:30)"
                    serverReachable == true -> "Backend conectado · Catálogo en vivo"
                    else -> "Modo local / sin servidor"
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

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isOffline) KarsysWhite else KarsysSurfaceSubtle,
                border = if (isOffline) BorderStroke(1.dp, KarsysBorderSecondary) else null
            ) {
                Text(
                    text = "BCV ${BimonetaryCalculator.formatBcvRate(bcvRate)} Bs/$",
                    color = if (isOffline) KarsysBurgundy else KarsysBlack,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(0.dp))
        HorizontalDivider(thickness = 1.dp, color = borderColor)
    }
}
