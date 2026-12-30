package com.example.promo70.ui.karsys.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.model.ActiveVehicleFilter
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.VehicleFilterSource
import com.example.promo70.model.VehicleModelSpec
import com.example.promo70.ui.karsys.PartCompatibilityStatus
import com.example.promo70.ui.karsys.VariantPromptOption
import com.example.promo70.ui.karsys.VariantPromptState
import com.example.promo70.ui.theme.GgSansFontFamily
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
 * Tarjeta compacta de filtro vehicular activo o exploración abierta sin cuenta.
 */
@Composable
fun ActiveVehicleFilterCard(
    filter: ActiveVehicleFilter?,
    savedVehiclesCount: Int,
    isAuthenticated: Boolean,
    onOpenPicker: () -> Unit,
    onClearFilter: () -> Unit,
    onSaveQuickFilter: () -> Unit,
    modifier: Modifier = Modifier,
    presentationMode: Boolean = false
) {
    val isAllCatalog = filter == null
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = KarsysWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (isAllCatalog) KarsysBorderDefault else KarsysBorderPrimary
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = if (isAllCatalog) {
                        Brush.linearGradient(listOf(KarsysWhite, KarsysWhite))
                    } else {
                        Brush.linearGradient(listOf(KarsysSurfacePrimarySoft, KarsysWhite))
                    }
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (isAllCatalog) KarsysSurfaceSubtle else KarsysSurfacePrimaryMid
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        CarVectorIcon(
                            tint = if (isAllCatalog) KarsysBlack else KarsysTurquoise,
                            size = 20.dp
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                filter == null -> "EXPLORANDO CATÁLOGO"
                                !presentationMode && filter.source == VehicleFilterSource.SAVED -> "MIS VEHÍCULOS"
                                else -> "VEHÍCULO SELECCIONADO"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = if (isAllCatalog) KarsysTextMuted else KarsysTurquoise
                        )
                        Text(
                            text = filter?.displayTitle ?: "Todos los vehículos",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = KarsysBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = if (filter == null) {
                            if (!presentationMode && isAuthenticated && savedVehiclesCount > 0) {
                                "$savedVehiclesCount guardado(s) en Mis Vehículos"
                            } else {
                                "Elige marca, modelo, año y variante para validar compatibilidad"
                            }
                        } else {
                            val parts = buildList {
                                if (!presentationMode && filter.alias.isNotBlank()) add(filter.alias)
                                if (!presentationMode && filter.plate.isNotBlank()) add("Placa ${filter.plate}")
                                if (isEmpty()) {
                                    add(
                                        if (!presentationMode && filter.source == VehicleFilterSource.SAVED) {
                                            "Vehículo guardado"
                                        } else {
                                            "Validación de compatibilidad activa"
                                        }
                                    )
                                }
                            }
                            parts.joinToString(" · ")
                        }
                        Text(
                            text = subtitle,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = KarsysTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    onClick = onOpenPicker,
                    shape = RoundedCornerShape(10.dp),
                    color = KarsysWhite,
                    border = BorderStroke(1.dp, KarsysBorderPrimary),
                    shadowElevation = 1.dp
                ) {
                    Text(
                        text = if (isAllCatalog) "Elegir vehículo" else "Cambiar",
                        color = KarsysTurquoise,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }

            if (filter != null) {
                HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val isMissingVariant = filter.variantName != null && filter.variantValue.isBlank()
                    val variantText = when {
                        filter.variantValue.isNotBlank() -> "Variante: ${filter.variantValue}"
                        filter.variantName == null -> "Todas las variantes"
                        else -> "${filter.variantName}: sin elegir"
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isMissingVariant) KarsysSurfaceSecondarySoft else KarsysWhite,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isMissingVariant) KarsysBorderSecondary else KarsysBorderDefault
                        ),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = variantText,
                            color = if (isMissingVariant) KarsysBurgundy else KarsysBlack,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!presentationMode && filter.source == VehicleFilterSource.QUICK) {
                            Text(
                                text = "+ Guardar carro",
                                color = KarsysTurquoise,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onSaveQuickFilter)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }

                        Surface(
                            onClick = onClearFilter,
                            shape = RoundedCornerShape(999.dp),
                            color = KarsysWhite,
                            border = BorderStroke(1.dp, KarsysBorderDefault)
                        ) {
                            Text(
                                text = "Quitar filtro",
                                color = KarsysTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hub unificado de búsqueda textual convencional + Asistente IA multimodal (Voz y Foto).
 */
@Composable
fun UnifiedSearchAndAssistantHub(
    searchQuery: String,
    isOffline: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenAssistant: (AssistantInputMode) -> Unit,
    modifier: Modifier = Modifier,
    showAssistantControls: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderDefault),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KarsysSurfaceApp)
                    .border(1.dp, KarsysBorderHairline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Buscar",
                    tint = KarsysTextMuted,
                    modifier = Modifier.size(17.dp)
                )

                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Buscar por código OEM, alterno, SKU o nombre...",
                            color = KarsysTextMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        cursorBrush = SolidColor(KarsysTurquoise),
                        textStyle = TextStyle(
                            fontFamily = GgSansFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = KarsysBlack
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (searchQuery.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(KarsysSurfaceSubtle)
                            .clickable(onClick = onClearSearch),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpiar búsqueda",
                            tint = KarsysTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            if (showAssistantControls) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Asistente IA",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = KarsysTextSecondary
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isOffline) KarsysSurfaceSecondarySoft else KarsysSurfacePrimarySoft
                        ) {
                            Text(
                                text = if (isOffline) "Pausado" else "Activo",
                                color = if (isOffline) KarsysBurgundy else KarsysTurquoise,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistantActionButton(
                            label = "Voz",
                            enabled = !isOffline,
                            onClick = { onOpenAssistant(AssistantInputMode.VOICE) },
                            icon = { tint -> MicrophoneVectorIcon(tint = tint, size = 13.dp) }
                        )
                        AssistantActionButton(
                            label = "Foto pieza",
                            enabled = !isOffline,
                            onClick = { onOpenAssistant(AssistantInputMode.PHOTO) },
                            icon = { tint -> CameraVectorIcon(tint = tint, size = 13.dp) }
                        )
                        AssistantActionButton(
                            label = "Describir",
                            enabled = !isOffline,
                            onClick = { onOpenAssistant(AssistantInputMode.TEXT) },
                            icon = { tint ->
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        )
                    }
                }

                if (isOffline) {
                    Text(
                        text = "Sin conexión: el asistente IA se pausa, pero la búsqueda por vehículo y código sigue activa.",
                        color = KarsysBurgundy,
                        fontSize = 11.sp,
                        lineHeight = 14.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable (androidx.compose.ui.graphics.Color) -> Unit
) {
    val contentColor = if (enabled) KarsysTurquoise else KarsysSilverGray
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        color = if (enabled) KarsysSurfacePrimarySoft else KarsysSurfaceSubtle,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) KarsysBorderPrimary else KarsysBorderDefault
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            icon(contentColor)
            Text(
                text = label,
                color = contentColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Tira horizontal de píldoras de categorías de repuestos.
 */
@Composable
fun CategoryFilterRow(
    selectedCategory: PartCategory,
    onSelectCategory: (PartCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PartCategory.entries.forEach { category ->
            val isSelected = selectedCategory == category
            Surface(
                onClick = { onSelectCategory(category) },
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) KarsysTurquoise else KarsysWhite,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) KarsysTurquoise else KarsysBorderDefault
                ),
                shadowElevation = if (isSelected) 2.dp else 0.5.dp
            ) {
                Text(
                    text = category.displayName,
                    color = if (isSelected) KarsysWhite else KarsysTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Banner interactivo para resolver desambiguación `VariantRequired` del backend (RN-01).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VariantPromptBanner(
    prompt: VariantPromptState,
    onSelectOption: (VariantPromptOption) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = KarsysSurfaceSecondarySoft,
        border = BorderStroke(1.dp, KarsysBorderSecondary),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CONFIRMA TU VARIANTE (${prompt.variable.uppercase()})",
                color = KarsysBurgundy,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp
            )
            Text(
                text = "Para garantizar compatibilidad exacta (RN-01), selecciona ${prompt.variable}:",
                color = KarsysBlack,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                prompt.options.forEach { option ->
                    Surface(
                        onClick = { onSelectOption(option) },
                        shape = RoundedCornerShape(999.dp),
                        color = KarsysWhite,
                        border = BorderStroke(1.dp, KarsysBurgundy)
                    ) {
                        Text(
                            text = option.label,
                            color = KarsysBurgundy,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tarjeta comercial de repuesto automotriz con cabecera de imagen del producto (o espacio
 * limpio en blanco si el backend no devuelve imagen), chips de compatibilidad, selector inline
 * de variable determinante (RN-01), códigos OEM/Alterno/Equivalente, fuente técnica
 * verificada (RN-02) y precios bimonetarios exactos (RN-04).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartCatalogCard(
    part: PartItem,
    bcvRate: String?,
    isOffline: Boolean,
    confirmedVariant: String,
    cartEntryIndex: Int,
    inCartQuantity: Int,
    onConfirmVariant: (String) -> Unit,
    onAddToCart: () -> Unit,
    onIncrementCart: (Int) -> Unit,
    onDecrementCart: (Int) -> Unit,
    modifier: Modifier = Modifier,
    vehicleCatalog: List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog,
    onRequestQuote: () -> Unit = {},
    compatibilityStatus: PartCompatibilityStatus = PartCompatibilityStatus.NO_VEHICLE_SELECTED,
    activeVehicleLabel: String? = null,
    showCartActions: Boolean = true,
    onOpenDetail: () -> Unit = {}
) {
    val modelSpec = remember(part.brand, part.model, part.isUniversal, vehicleCatalog) {
        if (part.isUniversal) {
            null
        } else {
            vehicleCatalog.firstOrNull {
                it.brand.equals(part.brand, ignoreCase = true) &&
                    it.model.equals(part.model, ignoreCase = true)
            } ?: KarsysSyntheticCatalog.findVehicleSpec(part.brand, part.model)
        }
    }
    val variantName = part.determinantVariableName ?: modelSpec?.variantName
    val variantOptions = part.determinantOptions.ifEmpty { modelSpec?.variants.orEmpty() }
    val needsVariantInput = showCartActions &&
        part.requiresVariant &&
        variantName != null &&
        confirmedVariant.isBlank() &&
        variantOptions.isNotEmpty()

    val cardBorderColor = when (compatibilityStatus) {
        PartCompatibilityStatus.NOT_COMPATIBLE -> KarsysBorderSecondary
        PartCompatibilityStatus.COMPATIBLE_DIRECT,
        PartCompatibilityStatus.COMPATIBLE_ENGINE,
        PartCompatibilityStatus.COMPATIBLE_UNIVERSAL -> KarsysBorderPrimary
        PartCompatibilityStatus.COMPATIBILITY_UNVERIFIED,
        PartCompatibilityStatus.NO_VEHICLE_SELECTED -> KarsysBorderHairline
    }

    Surface(
        onClick = onOpenDetail,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, cardBorderColor),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cabecera de imagen del producto (o espacio en blanco limpio) e indicadores superiores
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            ) {
                PartMediaStage(
                    part = part,
                    modifier = Modifier.matchParentSize()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = KarsysWhite.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, KarsysBorderHairline),
                        shadowElevation = 1.dp
                    ) {
                        Text(
                            text = part.category.displayName.uppercase(),
                            color = KarsysBlack,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }

                    AvailabilityBadge(
                        isAvailable = part.isAvailable,
                        isOffline = isOffline
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

            // Cuerpo técnico y comercial
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = part.name,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = KarsysBlack,
                    lineHeight = 19.5.sp
                )

                // Indicador explícito de compatibilidad frente al vehículo seleccionado
                if (compatibilityStatus != PartCompatibilityStatus.NO_VEHICLE_SELECTED) {
                    CompatibilityStatusBanner(
                        status = compatibilityStatus,
                        activeVehicleLabel = activeVehicleLabel.orEmpty(),
                        fallbackApplication = part.compatibleApplications.firstOrNull()
                            ?: part.compatibleVehiclesLabel.takeIf { it.isNotBlank() }?.let {
                                "$it (${part.yearsLabel})"
                            }
                    )
                }

                // Chips de aplicación / variante
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (part.isUniversal) {
                        CompatibilityChip(
                            text = "Universal verificado · Todos los modelos",
                            isPrimaryHighlight = true
                        )
                    } else {
                        val appLabel = if (part.compatibleVehiclesLabel.isNotBlank()) {
                            "${part.compatibleVehiclesLabel} (${part.yearsLabel})"
                        } else {
                            "${part.brand} ${part.model} (${part.yearsLabel})"
                        }
                        CompatibilityChip(
                            text = appLabel,
                            isPrimaryHighlight = false
                        )
                        val singleDeterminant = part.determinantOptions.firstOrNull()
                        if (part.determinantVariableName != null && !singleDeterminant.isNullOrBlank()) {
                            CompatibilityChip(
                                text = "${part.determinantVariableName}: $singleDeterminant",
                                isPrimaryHighlight = true
                            )
                        } else if (!part.requiresVariant && compatibilityStatus != PartCompatibilityStatus.NOT_COMPATIBLE) {
                            CompatibilityChip(
                                text = "Aplicación verificada",
                                isPrimaryHighlight = true
                            )
                        } else if (confirmedVariant.isNotBlank()) {
                            CompatibilityChip(
                                text = "$variantName: $confirmedVariant",
                                isPrimaryHighlight = true
                            )
                        }
                    }
                }

                // Bloque inline de validación de variable técnica determinante (RN-01)
                if (needsVariantInput && variantName != null) {
                    InlineDeterminantVariantBox(
                        variantName = variantName,
                        modelName = part.model,
                        options = variantOptions,
                        onSelectVariant = onConfirmVariant
                    )
                }

                // Grilla técnica 3 columnas (OEM / SKU o Alterno / Equivalencia)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(KarsysSurfaceApp)
                        .border(1.dp, KarsysBorderHairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TechnicalSpecCell(
                        label = "CÓD. OEM",
                        value = part.oemCode,
                        modifier = Modifier.weight(1f)
                    )
                    if (part.internalSku.isNotBlank()) {
                        TechnicalSpecCell(
                            label = "SKU",
                            value = part.internalSku,
                            modifier = Modifier.weight(1f)
                        )
                        TechnicalSpecCell(
                            label = "ALTERNO",
                            value = part.alternateCode.ifBlank { "—" },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        TechnicalSpecCell(
                            label = "ALTERNO",
                            value = part.alternateCode,
                            modifier = Modifier.weight(1f)
                        )
                        TechnicalSpecCell(
                            label = "EQUIVALENTE",
                            value = part.equivalence,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Fuente técnica verificada (RN-02)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VerifiedShieldIcon(tint = KarsysTurquoise, size = 14.dp)
                    Text(
                        text = part.technicalSource,
                        fontSize = 11.sp,
                        color = KarsysTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

                // Pie comercial: Precio bimonetario + Ver detalle (o acciones de carrito si están habilitadas)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (part.quoteRequired) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Precio por cotizar",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = KarsysBlack
                            )
                            Text(
                                text = "Consulta disponibilidad y monto en detalle",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = KarsysTextSecondary
                            )
                        }

                        if (showCartActions) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onRequestQuote,
                                enabled = part.isAvailable,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KarsysBlack,
                                    contentColor = KarsysWhite,
                                    disabledContainerColor = KarsysSurfaceSubtle,
                                    disabledContentColor = KarsysSilverGray
                                )
                            ) {
                                Text(
                                    text = if (part.isAvailable) "Solicitar cotización" else "Agotado",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                            ViewPartDetailPill(onClick = onOpenDetail)
                        }
                    } else {
                        Column {
                            Text(
                                text = BimonetaryCalculator.formatUsd(part.priceUsd),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = KarsysBlack
                            )
                            if (bcvRate != null) {
                                Text(
                                    text = "${BimonetaryCalculator.formatVes(part.priceUsd, bcvRate, 1)} VES",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KarsysTextSecondary
                                )
                            }
                            Text(
                                text = "Sin impuestos",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = KarsysTextMuted
                            )
                        }

                        if (!showCartActions) {
                            ViewPartDetailPill(onClick = onOpenDetail)
                        } else if (inCartQuantity > 0 && cartEntryIndex >= 0) {
                            InlineCartQuantityStepper(
                                quantity = inCartQuantity,
                                onDecrement = { onDecrementCart(cartEntryIndex) },
                                onIncrement = { onIncrementCart(cartEntryIndex) }
                            )
                        } else {
                            val isEnabled = part.isAvailable && !needsVariantInput
                            val buttonText = when {
                                !part.isAvailable -> "Agotado"
                                needsVariantInput -> "Elige $variantName"
                                else -> "+ Agregar"
                            }
                            Button(
                                onClick = onAddToCart,
                                enabled = isEnabled,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KarsysTurquoise,
                                    contentColor = KarsysWhite,
                                    disabledContainerColor = KarsysSurfaceSubtle,
                                    disabledContentColor = KarsysSilverGray
                                )
                            ) {
                                Text(
                                    text = buttonText,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompatibilityStatusBanner(
    status: PartCompatibilityStatus,
    activeVehicleLabel: String,
    modifier: Modifier = Modifier,
    fallbackApplication: String? = null
) {
    val isCompatible = status.isCompatible
    val bgColor = if (isCompatible) KarsysSurfacePrimarySoft else KarsysSurfaceSecondarySoft
    val borderColor = if (isCompatible) KarsysBorderPrimary else KarsysBorderSecondary
    val accentColor = if (isCompatible) KarsysTurquoise else KarsysBurgundy

    val title = when (status) {
        PartCompatibilityStatus.COMPATIBLE_DIRECT -> "Compatible con $activeVehicleLabel"
        PartCompatibilityStatus.COMPATIBLE_ENGINE -> "Compatible (por motor) con $activeVehicleLabel"
        PartCompatibilityStatus.COMPATIBLE_UNIVERSAL -> "Compatible universal · Aplica a $activeVehicleLabel"
        PartCompatibilityStatus.NOT_COMPATIBLE -> "No compatible con $activeVehicleLabel"
        PartCompatibilityStatus.COMPATIBILITY_UNVERIFIED -> "Sugerencia: verifica la compatibilidad con $activeVehicleLabel"
        PartCompatibilityStatus.NO_VEHICLE_SELECTED -> ""
    }

    val subtitle = when (status) {
        PartCompatibilityStatus.COMPATIBLE_DIRECT ->
            "Compatibilidad exacta verificada para esta versión y año"
        PartCompatibilityStatus.COMPATIBLE_ENGINE ->
            "Validado por código de motorización del vehículo"
        PartCompatibilityStatus.COMPATIBLE_UNIVERSAL ->
            "Repuesto de aplicación universal verificado"
        PartCompatibilityStatus.NOT_COMPATIBLE ->
            if (!fallbackApplication.isNullOrBlank()) {
                "Aplica para: $fallbackApplication"
            } else {
                "Esta pieza no corresponde al año o variante seleccionados"
            }
        PartCompatibilityStatus.COMPATIBILITY_UNVERIFIED ->
            "El asistente propone esta pieza; confirma la aplicación antes de comprar"
        PartCompatibilityStatus.NO_VEHICLE_SELECTED -> ""
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isCompatible) "✓" else "✕",
                    color = KarsysWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = accentColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 15.sp
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = KarsysTextSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewPartDetailPill(
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = KarsysSurfacePrimarySoft,
        border = BorderStroke(1.dp, KarsysBorderPrimary)
    ) {
        Text(
            text = "Ver detalle",
            color = KarsysTurquoise,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun AvailabilityBadge(
    isAvailable: Boolean,
    isOffline: Boolean,
    modifier: Modifier = Modifier
) {
    val tint = if (isAvailable) KarsysTurquoise else KarsysBurgundy
    val bgColor = if (isAvailable) KarsysSurfacePrimarySoft else KarsysSurfaceSecondarySoft
    val label = when {
        !isAvailable -> "Agotado"
        isOffline -> "Disponible (est.)"
        else -> "Disponible"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(tint)
            )
            Text(
                text = label,
                color = tint,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun CompatibilityChip(
    text: String,
    isPrimaryHighlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (isPrimaryHighlight) KarsysSurfacePrimarySoft else KarsysWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPrimaryHighlight) KarsysBorderPrimary else KarsysBorderDefault
        )
    ) {
        Text(
            text = text,
            color = if (isPrimaryHighlight) KarsysTurquoise else KarsysBlack,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun InlineDeterminantVariantBox(
    variantName: String,
    modelName: String,
    options: List<String>,
    onSelectVariant: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(KarsysSurfaceSecondarySoft)
            .border(1.dp, KarsysBorderSecondary, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Confirma $variantName de tu $modelName",
            color = KarsysBurgundy,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(8.dp),
                color = KarsysWhite,
                border = BorderStroke(1.dp, KarsysBurgundy),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Seleccionar $variantName...",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysBlack
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = KarsysBurgundy,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = KarsysWhite
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KarsysBlack
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelectVariant(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TechnicalSpecCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = KarsysTextMuted,
            letterSpacing = 0.3.sp
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = KarsysBlack,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InlineCartQuantityStepper(
    quantity: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(KarsysSurfacePrimarySoft)
            .border(1.dp, KarsysBorderPrimary, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(KarsysTurquoise)
                .clickable(onClick = onDecrement),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "−",
                color = KarsysWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = quantity.toString(),
            color = KarsysTurquoise,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(20.dp)
        )
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(KarsysTurquoise)
                .clickable(onClick = onIncrement),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                color = KarsysWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DashedEmptyStateCard(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KarsysWhite,
        border = BorderStroke(1.dp, KarsysBorderStrong)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                color = KarsysTextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text(
                        text = actionLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
