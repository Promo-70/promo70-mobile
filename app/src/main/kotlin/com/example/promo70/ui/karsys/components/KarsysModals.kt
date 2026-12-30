package com.example.promo70.ui.karsys.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.promo70.BuildConfig
import com.example.promo70.R
import com.example.promo70.data.repository.KarsysSyntheticCatalog
import com.example.promo70.domain.BimonetaryCalculator
import com.example.promo70.domain.KarsysFormValidators
import com.example.promo70.model.AccountType
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.AssistantResponseStatus
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import com.example.promo70.model.VehicleFilterSource
import com.example.promo70.model.VehicleModelSpec
import com.example.promo70.ui.karsys.AssistantStage
import com.example.promo70.ui.karsys.AuthNotice
import com.example.promo70.ui.karsys.AuthSheetTab
import com.example.promo70.ui.karsys.KarsysActiveModal
import com.example.promo70.ui.karsys.KarsysClientUiState
import com.example.promo70.ui.karsys.PartCompatibilityStatus
import com.example.promo70.ui.karsys.PartPriceState
import com.example.promo70.ui.karsys.PendingAuthAction
import com.example.promo70.ui.karsys.ProfileFormState
import com.example.promo70.ui.theme.KarsysBlack
import com.example.promo70.ui.theme.KarsysBorderDefault
import com.example.promo70.ui.theme.KarsysBorderHairline
import com.example.promo70.ui.theme.KarsysBorderPrimary
import com.example.promo70.ui.theme.KarsysBorderSecondary
import com.example.promo70.ui.theme.KarsysBurgundy
import com.example.promo70.ui.theme.KarsysModalOverlay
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Superposición modal de sincronización de pedidos e inventario al reconectar.
 */
@Composable
fun SyncOrdersDialogOverlay() {
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = KarsysWhite,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                CircularProgressIndicator(
                    color = KarsysTurquoise,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = "Sincronizando pedidos...",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                Text(
                    text = "Verificando disponibilidad en inventario y tasa BCV vigente.",
                    fontSize = 12.5.sp,
                    color = KarsysTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KarsysSheetContainer(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = KarsysWhite,
        scrimColor = KarsysModalOverlay,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                Surface(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = KarsysSurfacePrimaryMid,
                    border = BorderStroke(1.2.dp, KarsysBorderPrimary),
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar",
                            tint = KarsysTurquoise,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            content()
        }
    }
}

/**
 * Modal 1: Filtrar o elegir vehículo (Marca, Modelo, Año y Variante).
 */
@Composable
fun VehiclePickerModalSheet(
    uiState: KarsysClientUiState,
    onDismiss: () -> Unit,
    onApplyQuickFilter: (brand: String, model: String, year: Int, variantValue: String) -> Unit,
    onPickSavedVehicle: (String) -> Unit,
    onResetFilter: () -> Unit,
    allowSavedVehicles: Boolean = true,
    onSelectBrand: (com.example.promo70.data.remote.catalog.VehicleOptionDto) -> Unit = {},
    onSelectModel: (com.example.promo70.data.remote.catalog.VehicleOptionDto) -> Unit = {},
    onSelectYear: (Int) -> Unit = {},
    onApplySelectedVehicle: () -> Unit = {}
) {
    val hasSaved = allowSavedVehicles && !uiState.isGuest && uiState.savedVehicles.isNotEmpty()
    var mode by remember(hasSaved, uiState.activeVehicleFilter) {
        mutableStateOf(
            if (hasSaved && uiState.activeVehicleFilter?.source == VehicleFilterSource.SAVED) {
                "SAVED"
            } else {
                "QUICK"
            }
        )
    }

    val vehicleCatalog = remember(uiState.vehicleCatalog) {
        uiState.vehicleCatalog.ifEmpty { KarsysSyntheticCatalog.vehicleCatalog }
    }
    val brands = remember(vehicleCatalog) {
        vehicleCatalog.map { it.brand }.distinct()
    }
    var selectedBrand by remember(brands) {
        mutableStateOf(
            uiState.activeVehicleFilter?.brand?.takeIf { it in brands }
                ?: brands.first()
        )
    }
    val modelsForBrand = remember(selectedBrand, vehicleCatalog) {
        vehicleCatalog.filter { it.brand == selectedBrand }
            .ifEmpty { vehicleCatalog }
    }
    var selectedModel by remember(selectedBrand, modelsForBrand) {
        val currentModel = uiState.activeVehicleFilter?.model
        mutableStateOf(
            modelsForBrand.firstOrNull { it.model == currentModel }?.model
                ?: modelsForBrand.first().model
        )
    }
    val currentSpec = remember(selectedBrand, selectedModel, modelsForBrand) {
        modelsForBrand.firstOrNull { it.model == selectedModel }
            ?: modelsForBrand.first()
    }
    var selectedYear by remember(currentSpec) {
        val filterYear = uiState.activeVehicleFilter?.year
        mutableIntStateOf(
            if (filterYear != null &&
                uiState.activeVehicleFilter.brand == currentSpec.brand &&
                uiState.activeVehicleFilter.model == currentSpec.model &&
                filterYear in currentSpec.years
            ) {
                filterYear
            } else {
                currentSpec.years.firstOrNull() ?: 2020
            }
        )
    }
    val variantsForSelectedYear = remember(currentSpec, selectedYear) {
        val byYear = currentSpec.variantsForYear(selectedYear).map { it.label }.distinct()
        byYear.ifEmpty { currentSpec.variants }
    }
    var selectedVariant by remember(currentSpec, selectedYear, variantsForSelectedYear) {
        val filterVar = uiState.activeVehicleFilter?.variantValue.orEmpty()
        mutableStateOf(
            when {
                filterVar.isNotBlank() && filterVar in variantsForSelectedYear -> filterVar
                variantsForSelectedYear.isNotEmpty() -> variantsForSelectedYear.first()
                else -> ""
            }
        )
    }
    var savedSearchQuery by remember { mutableStateOf("") }

    KarsysSheetContainer(
        title = "Seleccionar vehículo",
        onDismiss = onDismiss
    ) {
        if (hasSaved) {
            SegmentedSelector(
                leftLabel = "Consulta libre",
                rightLabel = "Mis Vehículos",
                isLeftSelected = mode == "QUICK",
                onSelectLeft = { mode = "QUICK" },
                onSelectRight = { mode = "SAVED" }
            )
        }

        if (mode == "QUICK" && uiState.vehicleSelector.brands.isNotEmpty()) {
            val selector = uiState.vehicleSelector
            Text(
                text = "Selecciona marca, modelo y año. Si hay varias motorizaciones, elige una después.",
                fontSize = 12.sp,
                color = KarsysTextSecondary
            )
            DropdownSelectorField(
                label = "Marca",
                selectedText = selector.selectedBrand?.name ?: "Elige marca",
                options = selector.brands.map { it.name },
                onSelect = { name -> selector.brands.firstOrNull { it.name == name }?.let(onSelectBrand) },
                modifier = Modifier.fillMaxWidth()
            )
            DropdownSelectorField(
                label = "Modelo",
                selectedText = selector.selectedModel?.name ?: "Elige modelo",
                options = selector.models.map { it.name },
                onSelect = { name -> selector.models.firstOrNull { it.name == name }?.let(onSelectModel) },
                modifier = Modifier.fillMaxWidth()
            )
            DropdownSelectorField(
                label = "Año",
                selectedText = selector.selectedYear?.toString() ?: "Elige año",
                options = selector.years.map { it.toString() },
                onSelect = { year -> year.toIntOrNull()?.let(onSelectYear) },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = onApplySelectedVehicle,
                enabled = selector.selectedBrand != null && selector.selectedModel != null && selector.selectedYear != null,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text("Aplicar filtro", fontWeight = FontWeight.Bold)
            }
        } else if (mode == "QUICK") {
            Text(
                text = "Selecciona marca, modelo, año y variante para verificar compatibilidad exacta en el catálogo.",
                fontSize = 12.sp,
                color = KarsysTextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                DropdownSelectorField(
                    label = "Marca",
                    selectedText = selectedBrand,
                    options = brands,
                    onSelect = { selectedBrand = it },
                    modifier = Modifier.weight(1f)
                )
                DropdownSelectorField(
                    label = "Modelo",
                    selectedText = selectedModel,
                    options = modelsForBrand.map { it.model },
                    onSelect = { selectedModel = it },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                DropdownSelectorField(
                    label = "Año",
                    selectedText = selectedYear.toString(),
                    options = currentSpec.years.map { it.toString() },
                    onSelect = { selectedYear = it.toIntOrNull() ?: currentSpec.years.first() },
                    modifier = Modifier.weight(0.75f)
                )

                val variantOptions = variantsForSelectedYear.ifEmpty { listOf("Estándar") }
                DropdownSelectorField(
                    label = "Variante",
                    selectedText = selectedVariant.ifBlank { variantOptions.first() },
                    options = variantOptions,
                    onSelect = { chosen ->
                        selectedVariant = if (chosen == "Estándar" && variantsForSelectedYear.isEmpty()) "" else chosen
                    },
                    modifier = Modifier.weight(1.25f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onResetFilter,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderDefault)
                ) {
                    Text("Ver todos", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        onApplyQuickFilter(selectedBrand, selectedModel, selectedYear, selectedVariant)
                    },
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text("Aplicar filtro", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            OutlinedTextField(
                value = savedSearchQuery,
                onValueChange = { savedSearchQuery = it },
                placeholder = {
                    Text(
                        "Buscar en Mis Vehículos por marca, alias o placa...",
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = karsysTextFieldColors()
            )

            val q = savedSearchQuery.trim().lowercase()
            val matching = uiState.savedVehicles.filter { v ->
                q.isEmpty() ||
                    v.brand.lowercase().contains(q) ||
                    v.model.lowercase().contains(q) ||
                    v.year.toString().contains(q) ||
                    v.alias.lowercase().contains(q) ||
                    v.plate.lowercase().contains(q)
            }

            if (matching.isEmpty()) {
                DashedEmptyStateCard(
                    message = "No hay vehículos que coincidan con \"$savedSearchQuery\"."
                )
            } else {
                matching.forEach { v ->
                    val isActive = uiState.activeVehicleFilter?.source == VehicleFilterSource.SAVED &&
                        uiState.activeVehicleFilter.id == v.publicId
                    val varLabel = when {
                        v.variantName == null -> "Sin variante adicional"
                        v.variantValue.isNotBlank() -> "${v.variantName}: ${v.variantValue}"
                        else -> "${v.variantName}: sin especificar"
                    }

                    Surface(
                        onClick = { onPickSavedVehicle(v.publicId) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) KarsysSurfacePrimarySoft else KarsysWhite,
                        border = BorderStroke(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) KarsysTurquoise else KarsysBorderDefault
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${v.brand} ${v.model} ${v.year}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KarsysBlack
                                )
                                if (isActive) {
                                    Text(
                                        text = "Activo",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = KarsysTurquoise
                                    )
                                }
                            }
                            Text(
                                text = buildString {
                                    append(v.alias.ifBlank { "Sin alias" })
                                    if (v.plate.isNotBlank()) append(" · Placa ${v.plate}")
                                },
                                fontSize = 11.5.sp,
                                color = KarsysTextSecondary
                            )
                            Text(
                                text = varLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KarsysTurquoise
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onResetFilter,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text(
                    text = "Quitar filtro (Ver todo el catálogo)",
                    color = KarsysBlack,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Modal 2: Guardar nuevo vehículo en Mis Vehículos con validación de variable determinante (RN-01).
 */
@Composable
fun AddVehicleModalSheet(
    variantError: String?,
    onClearVariantError: () -> Unit,
    onDismiss: () -> Unit,
    onSaveVehicle: (
        brand: String,
        model: String,
        year: Int,
        variantValue: String,
        alias: String,
        plate: String
    ) -> Unit,
    vehicleCatalog: List<VehicleModelSpec> = KarsysSyntheticCatalog.vehicleCatalog,
    fieldErrors: Map<String, String> = emptyMap(),
    onClearFieldError: (String) -> Unit = {}
) {
    val catalog = remember(vehicleCatalog) {
        vehicleCatalog.ifEmpty { KarsysSyntheticCatalog.vehicleCatalog }
    }
    val brands = remember(catalog) { catalog.map { it.brand }.distinct() }
    var selectedBrand by remember(brands) { mutableStateOf(brands.first()) }
    val modelsForBrand = remember(selectedBrand, catalog) {
        catalog.filter { it.brand == selectedBrand }.ifEmpty { catalog }
    }
    var selectedModel by remember(selectedBrand, modelsForBrand) {
        mutableStateOf(modelsForBrand.first().model)
    }
    val spec = remember(selectedBrand, selectedModel, modelsForBrand) {
        modelsForBrand.firstOrNull { it.model == selectedModel } ?: modelsForBrand.first()
    }
    var selectedYear by remember(spec) { mutableIntStateOf(spec.years.firstOrNull() ?: 2020) }
    var selectedVariant by remember(spec) { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    val resolvedVariantError = fieldErrors[KarsysFormValidators.FIELD_VARIANT] ?: variantError
    val plateError = fieldErrors[KarsysFormValidators.FIELD_PLATE]

    KarsysSheetContainer(
        title = "Guardar en Mis Vehículos",
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            DropdownSelectorField(
                label = "Marca *",
                selectedText = selectedBrand,
                options = brands,
                onSelect = {
                    selectedBrand = it
                    onClearVariantError()
                    onClearFieldError(KarsysFormValidators.FIELD_VARIANT)
                },
                modifier = Modifier.weight(1f)
            )
            DropdownSelectorField(
                label = "Modelo *",
                selectedText = selectedModel,
                options = modelsForBrand.map { it.model },
                onSelect = {
                    selectedModel = it
                    onClearVariantError()
                    onClearFieldError(KarsysFormValidators.FIELD_VARIANT)
                },
                modifier = Modifier.weight(1f)
            )
        }

        DropdownSelectorField(
            label = "Año *",
            selectedText = selectedYear.toString(),
            options = spec.years.map { it.toString() },
            onSelect = { selectedYear = it.toIntOrNull() ?: spec.years.first() },
            modifier = Modifier.fillMaxWidth()
        )

        if (spec.variantName != null) {
            val placeholder = "Selecciona ${spec.variantName}..."
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DropdownSelectorField(
                    label = "${spec.variantName} *",
                    selectedText = selectedVariant.ifBlank { placeholder },
                    options = spec.variants,
                    onSelect = {
                        selectedVariant = it
                        onClearVariantError()
                        onClearFieldError(KarsysFormValidators.FIELD_VARIANT)
                    },
                    isError = resolvedVariantError != null,
                    modifier = Modifier.fillMaxWidth()
                )
                KarsysFieldErrorText(error = resolvedVariantError)
            }
        } else {
            OrderInfoNoteBox(
                text = "Este modelo no requiere variante adicional.",
                containerColor = KarsysSurfacePrimarySoft,
                borderColor = KarsysBorderPrimary,
                textColor = KarsysBlack
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FieldLabel("Alias (opcional)")
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    placeholder = { Text("Ej. Carro casa", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = karsysTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                FieldLabel("Placa (opcional)")
                OutlinedTextField(
                    value = plate,
                    onValueChange = {
                        plate = it.uppercase()
                        onClearFieldError(KarsysFormValidators.FIELD_PLATE)
                    },
                    placeholder = { Text("AB123CD", fontSize = 12.sp) },
                    singleLine = true,
                    isError = plateError != null,
                    shape = RoundedCornerShape(10.dp),
                    colors = karsysTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                KarsysFieldErrorText(error = plateError)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text("Cancelar", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = {
                    onSaveVehicle(
                        selectedBrand,
                        selectedModel,
                        selectedYear,
                        selectedVariant,
                        alias,
                        plate
                    )
                },
                modifier = Modifier.weight(2f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text("Guardar vehículo", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Modal 3: Resumen del carrito y confirmación de pedido bimonetario.
 */
@Composable
fun QuickOrderModalSheet(
    uiState: KarsysClientUiState,
    onDismiss: () -> Unit,
    onUpdateItemQty: (index: Int, delta: Int) -> Unit,
    onSelectDeliveryMode: (DeliveryMode) -> Unit,
    onSubmitOrder: () -> Unit,
    onDeliveryAddressChange: (String) -> Unit = {}
) {
    KarsysSheetContainer(
        title = "Resumen de tu carrito",
        onDismiss = onDismiss
    ) {
        OrderInfoNoteBox(
            text = "Referencia: ${uiState.cartContextLabel}",
            containerColor = KarsysSurfaceSubtle,
            borderColor = KarsysBorderHairline,
            textColor = KarsysTextSecondary
        )

        Column {
            uiState.cartItems.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = KarsysBlack
                        )
                        val varSuffix = if (item.variantLabel.isNotBlank()) " · ${item.variantLabel}" else ""
                        Text(
                            text = "${item.compatibilityLabel}$varSuffix · ${BimonetaryCalculator.formatUsd(item.unitPriceUsd)}",
                            fontSize = 11.5.sp,
                            color = KarsysTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    InlineCartQuantityStepper(
                        quantity = item.quantity,
                        onDecrement = { onUpdateItemQty(index, -1) },
                        onIncrement = { onUpdateItemQty(index, 1) }
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Subtotal estimado",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    Text(
                        text = "Precios base sin impuestos",
                        fontSize = 11.sp,
                        color = KarsysTextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = uiState.formattedTotalCartUsd,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KarsysBlack
                    )
                    val vesTotal = uiState.formattedTotalCartVes
                    val rate = uiState.currentBcvRate
                    if (vesTotal != null && rate != null) {
                        Text(
                            text = "$vesTotal VES · BCV ${BimonetaryCalculator.formatBcvRate(rate)}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KarsysTextSecondary
                        )
                    }
                }
            }
            Text(
                text = "Los impuestos aplicables por repuesto se calculan y desglosan al cotizar o confirmar tu pedido.",
                fontSize = 11.sp,
                color = KarsysTextMuted,
                lineHeight = 14.5.sp
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel("Modalidad de entrega")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeliveryMode.entries.forEach { mode ->
                    val isSelected = uiState.selectedDeliveryMode == mode
                    Surface(
                        onClick = { onSelectDeliveryMode(mode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) KarsysSurfacePrimarySoft else KarsysWhite,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) KarsysTurquoise else KarsysBorderDefault
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectDeliveryMode(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = KarsysTurquoise)
                            )
                            Text(
                                text = mode.displayName,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) KarsysTurquoise else KarsysBlack
                            )
                        }
                    }
                }
            }
        }

        if (uiState.selectedDeliveryMode == DeliveryMode.DISPATCH) {
            Column {
                FieldLabel("Dirección de entrega *")
                OutlinedTextField(
                    value = uiState.deliveryAddress,
                    onValueChange = onDeliveryAddressChange,
                    placeholder = {
                        Text(
                            "Ej. Av. Francisco de Miranda, Chacao",
                            fontSize = 12.sp
                        )
                    },
                    singleLine = true,
                    isError = uiState.deliveryAddressError != null,
                    shape = RoundedCornerShape(10.dp),
                    colors = karsysTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                KarsysFieldErrorText(error = uiState.deliveryAddressError)
            }
        }

        if (uiState.isGuest) {
            OrderInfoNoteBox(
                title = "Inicia sesión para comprar:",
                text = "Conservaremos tus productos mientras accedes o creas tu cuenta en un paso.",
                containerColor = KarsysSurfacePrimarySoft,
                borderColor = KarsysBorderPrimary,
                textColor = KarsysBlack,
                titleColor = KarsysTurquoise
            )
        } else if (uiState.isOffline) {
            OrderInfoNoteBox(
                text = "Sin conexión: tu pedido se guardará con UUIDv7 como Pendiente de envío y se sincronizará automáticamente al recuperar señal.",
                containerColor = KarsysSurfaceSubtle,
                borderColor = KarsysBorderHairline,
                textColor = KarsysTextSecondary
            )
        }

        val submitText = when {
            uiState.isGuest -> "Iniciar sesión para comprar"
            uiState.isOffline -> "Guardar pedido pendiente"
            else -> "Confirmar compra"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text("Seguir viendo", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onSubmitOrder,
                modifier = Modifier.weight(1.8f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                Text(submitText, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Modal 4: Autenticación de Clientes (Login, Registro y Perfiles Rápidos de Demostración).
 */
@Composable
fun AuthModalSheet(
    modalState: KarsysActiveModal.Auth,
    isOffline: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onLogin: (emailOrPhone: String, password: String) -> Unit,
    onRegister: (
        name: String,
        documentId: String,
        email: String,
        password: String
    ) -> Unit,
    onDemoSignIn: (String) -> Unit,
    authNotice: AuthNotice? = null,
    onResendVerification: (email: String) -> Unit = {},
    onRequestPasswordReset: (email: String) -> Unit = {},
    fieldErrors: Map<String, String> = emptyMap(),
    onClearFieldError: (String) -> Unit = {}
) {
    var activeTab by remember(modalState) { mutableStateOf(modalState.initialTab) }
    var loginEmail by remember { mutableStateOf("") }
    var loginPass by remember { mutableStateOf("") }
    var loginPassVisible by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }

    var regName by remember { mutableStateOf("") }
    var regDoc by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPass by remember { mutableStateOf("") }
    var regPassVisible by remember { mutableStateOf(false) }

    val isCheckout = modalState.pendingAction == PendingAuthAction.CHECKOUT

    KarsysSheetContainer(
        title = "Accede a Karsys",
        onDismiss = onDismiss
    ) {
        when (modalState.pendingAction) {
            PendingAuthAction.CHECKOUT -> {
                OrderInfoNoteBox(
                    title = "Último paso:",
                    text = "Inicia sesión para guardar tu pedido. Se enviará cuando los pedidos en línea estén disponibles.",
                    containerColor = KarsysSurfacePrimarySoft,
                    borderColor = KarsysBorderPrimary,
                    textColor = KarsysBlack,
                    titleColor = KarsysTurquoise
                )
            }
            PendingAuthAction.REQUEST_QUOTE -> {
                OrderInfoNoteBox(
                    title = "Cotización:",
                    text = "Inicia sesión para solicitar la cotización. Los precios los pone el servidor.",
                    containerColor = KarsysSurfacePrimarySoft,
                    borderColor = KarsysBorderPrimary,
                    textColor = KarsysBlack,
                    titleColor = KarsysTurquoise
                )
            }
            PendingAuthAction.SAVE_FILTER_VEHICLE,
            PendingAuthAction.ADD_NEW_VEHICLE -> {
                OrderInfoNoteBox(
                    title = "Mis Vehículos:",
                    text = "Inicia sesión para dejar tus carros guardados en tu perfil.",
                    containerColor = KarsysSurfacePrimarySoft,
                    borderColor = KarsysBorderPrimary,
                    textColor = KarsysBlack,
                    titleColor = KarsysTurquoise
                )
            }
            null -> Unit
        }

        when (authNotice) {
            is AuthNotice.VerificationPending -> {
                var resendEmail by remember(authNotice) { mutableStateOf(authNotice.email) }
                val resendEmailError = fieldErrors[KarsysFormValidators.FIELD_EMAIL]
                OrderInfoNoteBox(
                    title = "Confirma tu correo:",
                    text = when {
                        authNotice.email.isBlank() ->
                            "Tu cuenta aún no está confirmada. Escribe tu correo para reenviar el enlace."
                        authNotice.verificationSent ->
                            "Te enviamos un enlace a ${authNotice.email}. Confírmalo y luego inicia sesión."
                        else -> "No pudimos enviar el correo de confirmación. Toca «Reenviar correo»."
                    },
                    containerColor = KarsysSurfacePrimarySoft,
                    borderColor = KarsysBorderPrimary,
                    textColor = KarsysBlack,
                    titleColor = KarsysTurquoise
                )
                if (authNotice.email.isBlank()) {
                    Column {
                        OutlinedTextField(
                            value = resendEmail,
                            onValueChange = {
                                resendEmail = it
                                onClearFieldError(KarsysFormValidators.FIELD_EMAIL)
                            },
                            placeholder = { Text("cliente@correo.com", fontSize = 12.5.sp) },
                            singleLine = true,
                            isError = resendEmailError != null,
                            shape = RoundedCornerShape(10.dp),
                            colors = karsysTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        KarsysFieldErrorText(error = resendEmailError)
                    }
                }
                OutlinedButton(
                    onClick = { onResendVerification(resendEmail) },
                    enabled = !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysTurquoise)
                ) {
                    Text("Reenviar correo", color = KarsysTurquoise, fontWeight = FontWeight.Bold)
                }
            }
            is AuthNotice.PasswordResetSent -> {
                OrderInfoNoteBox(
                    title = "Revisa tu correo:",
                    text = "Si el correo está registrado, recibirás un enlace para restablecer tu contraseña (vence en 30 minutos).",
                    containerColor = KarsysSurfacePrimarySoft,
                    borderColor = KarsysBorderPrimary,
                    textColor = KarsysBlack,
                    titleColor = KarsysTurquoise
                )
            }
            null -> Unit
        }

        SegmentedSelector(
            leftLabel = "Iniciar sesión",
            rightLabel = "Crear cuenta",
            isLeftSelected = activeTab != AuthSheetTab.REGISTER,
            onSelectLeft = {
                activeTab = AuthSheetTab.LOGIN
                onClearError()
            },
            onSelectRight = {
                activeTab = AuthSheetTab.REGISTER
                onClearError()
            }
        )

        if (isOffline) {
            OrderInfoNoteBox(
                text = "Sin conexión a internet. Verifica tu conexión para autenticarte o registrarte.",
                containerColor = KarsysSurfaceSecondarySoft,
                borderColor = KarsysBorderSecondary,
                textColor = KarsysBurgundy
            )
        }

        if (errorMessage != null) {
            KarsysErrorBanner(message = errorMessage)
        }

        if (activeTab == AuthSheetTab.LOGIN) {
            val identifierError = fieldErrors[KarsysFormValidators.FIELD_IDENTIFIER]
            val passwordError = fieldErrors[KarsysFormValidators.FIELD_PASSWORD]
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Column {
                    FieldLabel("Correo electrónico o usuario *")
                    OutlinedTextField(
                        value = loginEmail,
                        onValueChange = {
                            loginEmail = it
                            onClearFieldError(KarsysFormValidators.FIELD_IDENTIFIER)
                        },
                        placeholder = { Text("cliente@correo.com o usuario", fontSize = 12.5.sp) },
                        singleLine = true,
                        isError = identifierError != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = karsysTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    KarsysFieldErrorText(error = identifierError)
                }
                Column {
                    FieldLabel("Contraseña *")
                    PasswordOutlinedTextField(
                        value = loginPass,
                        onValueChange = {
                            loginPass = it
                            onClearFieldError(KarsysFormValidators.FIELD_PASSWORD)
                        },
                        placeholder = "••••••••",
                        visible = loginPassVisible,
                        onToggleVisibility = { loginPassVisible = !loginPassVisible },
                        isError = passwordError != null
                    )
                    KarsysFieldErrorText(error = passwordError)
                }

                Button(
                    onClick = { onLogin(loginEmail, loginPass) },
                    enabled = !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite,
                        disabledContainerColor = KarsysSurfaceSubtle,
                        disabledContentColor = KarsysSilverGray
                    )
                ) {
                    Text(
                        text = if (isCheckout) "Entrar y confirmar compra" else "Iniciar sesión",
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = {
                        resetEmail = loginEmail.takeIf { it.contains("@") }.orEmpty()
                        activeTab = AuthSheetTab.FORGOT_PASSWORD
                        onClearError()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("¿Olvidaste tu contraseña?", color = KarsysTurquoise, fontWeight = FontWeight.SemiBold)
                }

                HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

                Text(
                    text = "PERFILES RÁPIDOS PARA DEMOSTRACIÓN",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = KarsysTextMuted,
                    letterSpacing = 0.4.sp
                )

                DemoAccountRowButton(
                    title = "María Gómez · Particular",
                    subtitle = "2 carros en Mis Vehículos · 1 compra previa",
                    onClick = { onDemoSignIn("particular") }
                )
                DemoAccountRowButton(
                    title = "Taller Mecánico Carlos · Flota",
                    subtitle = "4 vehículos guardados · Recompra frecuente",
                    onClick = { onDemoSignIn("taller") }
                )
            }
        } else if (activeTab == AuthSheetTab.FORGOT_PASSWORD) {
            val resetEmailError = fieldErrors[KarsysFormValidators.FIELD_EMAIL]
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Column {
                    FieldLabel("Correo de tu cuenta *")
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            onClearFieldError(KarsysFormValidators.FIELD_EMAIL)
                        },
                        placeholder = { Text("cliente@correo.com", fontSize = 12.5.sp) },
                        singleLine = true,
                        isError = resetEmailError != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = karsysTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    KarsysFieldErrorText(error = resetEmailError)
                }
                Button(
                    onClick = { onRequestPasswordReset(resetEmail) },
                    enabled = !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite,
                        disabledContainerColor = KarsysSurfaceSubtle,
                        disabledContentColor = KarsysSilverGray
                    )
                ) {
                    Text("Enviar enlace de recuperación", fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = {
                        activeTab = AuthSheetTab.LOGIN
                        onClearError()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Volver a iniciar sesión", color = KarsysTurquoise, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            val nameError = fieldErrors[KarsysFormValidators.FIELD_NAME]
            val taxIdError = fieldErrors[KarsysFormValidators.FIELD_TAX_ID]
            val emailError = fieldErrors[KarsysFormValidators.FIELD_EMAIL]
            val passwordError = fieldErrors[KarsysFormValidators.FIELD_PASSWORD]
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        FieldLabel("Nombre / Razón *")
                        OutlinedTextField(
                            value = regName,
                            onValueChange = {
                                regName = it
                                onClearFieldError(KarsysFormValidators.FIELD_NAME)
                            },
                            placeholder = { Text("Ej. Juan Pérez", fontSize = 12.sp) },
                            singleLine = true,
                            isError = nameError != null,
                            shape = RoundedCornerShape(10.dp),
                            colors = karsysTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        KarsysFieldErrorText(error = nameError)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        FieldLabel("Cédula o RIF *")
                        OutlinedTextField(
                            value = regDoc,
                            onValueChange = {
                                regDoc = it
                                onClearFieldError(KarsysFormValidators.FIELD_TAX_ID)
                            },
                            placeholder = { Text("V-18456789", fontSize = 12.sp) },
                            singleLine = true,
                            isError = taxIdError != null,
                            shape = RoundedCornerShape(10.dp),
                            colors = karsysTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        KarsysFieldErrorText(error = taxIdError)
                    }
                }

                Column {
                    FieldLabel("Correo electrónico *")
                    OutlinedTextField(
                        value = regEmail,
                        onValueChange = {
                            regEmail = it
                            onClearFieldError(KarsysFormValidators.FIELD_EMAIL)
                        },
                        placeholder = { Text("juan@correo.com", fontSize = 12.5.sp) },
                        singleLine = true,
                        isError = emailError != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = karsysTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    KarsysFieldErrorText(error = emailError)
                }

                Column {
                    FieldLabel("Crear contraseña *")
                    PasswordOutlinedTextField(
                        value = regPass,
                        onValueChange = {
                            regPass = it
                            onClearFieldError(KarsysFormValidators.FIELD_PASSWORD)
                        },
                        placeholder = "Mínimo 8 caracteres",
                        visible = regPassVisible,
                        onToggleVisibility = { regPassVisible = !regPassVisible },
                        isError = passwordError != null
                    )
                    KarsysFieldErrorText(error = passwordError)
                }

                Button(
                    onClick = { onRegister(regName, regDoc, regEmail, regPass) },
                    enabled = !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite,
                        disabledContainerColor = KarsysSurfaceSubtle,
                        disabledContentColor = KarsysSilverGray
                    )
                ) {
                    Text(
                        text = "Crear cuenta",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DemoAccountRowButton(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = KarsysSurfaceApp,
        border = BorderStroke(1.dp, KarsysBorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = KarsysBlack)
                Text(text = subtitle, fontSize = 11.sp, color = KarsysTextSecondary)
            }
            Text(
                text = "Entrar →",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = KarsysTurquoise
            )
        }
    }
}

/**
 * Modal 5: Resumen de perfil de cliente autenticado y cierre seguro de sesión.
 */
@Composable
fun AccountProfileModalSheet(
    uiState: KarsysClientUiState,
    onDismiss: () -> Unit,
    onSignOut: () -> Unit,
    onSignOutEverywhere: () -> Unit = {},
    onStartProfileEdit: () -> Unit = {},
    onProfileFormChange: ((ProfileFormState) -> ProfileFormState) -> Unit = {},
    onSaveProfile: () -> Unit = {},
    onCancelProfileEdit: () -> Unit = {},
    onOpenQuotes: () -> Unit = {}
) {
    val customer = uiState.customer ?: return
    val form = uiState.profileForm
    KarsysSheetContainer(
        title = "Perfil del cliente",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(KarsysSurfacePrimarySoft)
                .border(1.dp, KarsysBorderPrimary, RoundedCornerShape(12.dp))
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = customer.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = KarsysBlack
            )
            Text(
                text = "Tipo de cuenta: Cliente ${customer.accountType.displayName}",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KarsysBlack
            )
            Text(
                text = "Documento: ${customer.documentId.ifBlank { "Sin registrar" }}",
                fontSize = 12.sp,
                color = KarsysTextSecondary
            )
            Text(
                text = "Correo de la cuenta: ${customer.email}",
                fontSize = 12.sp,
                color = KarsysTextSecondary
            )
            if (customer.contactEmail.isNotBlank()) {
                Text(
                    text = "Correo de contacto: ${customer.contactEmail}",
                    fontSize = 12.sp,
                    color = KarsysTextSecondary
                )
            }
            if (customer.phone.isNotBlank()) {
                Text(
                    text = "Teléfono: ${customer.phone}",
                    fontSize = 12.sp,
                    color = KarsysTextSecondary
                )
            }
            if (customer.address.isNotBlank()) {
                Text(
                    text = "Dirección: ${customer.address}",
                    fontSize = 12.sp,
                    color = KarsysTextSecondary
                )
            }
            uiState.profileUpdatedAtLabel?.let { label ->
                Text(
                    text = "Actualizado: $label",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysBurgundy,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Text(
                text = "Sesión resguardada con AES-256-GCM (Android Keystore + DataStore)",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KarsysTurquoise,
                modifier = Modifier.padding(top = 3.dp)
            )
            Text(
                text = "${uiState.savedVehicles.size} en Mis Vehículos · ${uiState.orders.size} pedido(s)",
                fontSize = 11.5.sp,
                color = KarsysTextSecondary
            )
        }

        if (form != null) {
            ProfileEditFields(
                accountEmail = customer.email,
                form = form,
                onProfileFormChange = onProfileFormChange
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancelProfileEdit,
                    enabled = !form.isSaving,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KarsysBorderDefault)
                ) {
                    Text("Cancelar", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onSaveProfile,
                    enabled = !form.isSaving && !uiState.isOffline,
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text(if (form.isSaving) "Guardando…" else "Guardar", fontWeight = FontWeight.Bold)
                }
            }
        } else if (customer.demoKey == null) {
            OutlinedButton(
                onClick = onStartProfileEdit,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text("Editar perfil", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text("Listo", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onSignOut,
                modifier = Modifier.weight(1.3f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysBurgundy,
                    contentColor = KarsysWhite
                )
            ) {
                Text("Cerrar sesión", fontWeight = FontWeight.Bold)
            }
        }

        if (uiState.quotesEnabled) {
            OutlinedButton(
                onClick = onOpenQuotes,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Mis cotizaciones", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
        }

        if (customer.demoKey == null) {
            TextButton(
                onClick = onSignOutEverywhere,
                enabled = !uiState.isOffline,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Cerrar sesión en todos los dispositivos",
                    color = KarsysBurgundy,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ProfileEditFields(
    accountEmail: String,
    form: ProfileFormState,
    onProfileFormChange: ((ProfileFormState) -> ProfileFormState) -> Unit
) {
    FieldLabel("Correo de la cuenta")
    OutlinedTextField(
        value = accountEmail,
        onValueChange = {},
        readOnly = true,
        enabled = false,
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = karsysTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
    ProfileFormField(
        label = "RIF / cédula",
        value = form.taxId,
        error = form.fieldErrors["taxId"],
        onValueChange = { value -> onProfileFormChange { it.copy(taxId = value) } }
    )
    ProfileFormField(
        label = "Nombre",
        value = form.name,
        error = form.fieldErrors["name"],
        onValueChange = { value -> onProfileFormChange { it.copy(name = value) } }
    )
    ProfileFormField(
        label = "Correo de contacto",
        value = form.contactEmail,
        error = form.fieldErrors["email"],
        onValueChange = { value -> onProfileFormChange { it.copy(contactEmail = value) } }
    )
    ProfileFormField(
        label = "Teléfono",
        value = form.phone,
        error = form.fieldErrors["phone"],
        onValueChange = { value -> onProfileFormChange { it.copy(phone = value) } }
    )
    ProfileFormField(
        label = "Dirección",
        value = form.address,
        error = form.fieldErrors["address"],
        onValueChange = { value -> onProfileFormChange { it.copy(address = value) } }
    )
}

@Composable
private fun ProfileFormField(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit
) {
    FieldLabel(label)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        isError = error != null,
        shape = RoundedCornerShape(10.dp),
        colors = karsysTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
    KarsysFieldErrorText(error = error)
}

/**
 * Modal 6: Asistente IA (texto contra el backend; voz y foto sintéticas).
 */
@Composable
fun AssistantModalSheet(
    modalState: KarsysActiveModal.Assistant,
    partsCatalog: List<PartItem>,
    bcvRate: String?,
    onDismiss: () -> Unit,
    onFinishCapture: () -> Unit,
    onAddCandidate: (AssistantCandidate) -> Unit,
    onTextChange: (String) -> Unit = {},
    onSubmitText: () -> Unit = {},
    onAnswerClarification: (String) -> Unit = {},
    onChooseCandidate: (AssistantCandidate) -> Unit = {},
    onGoToSearch: (String) -> Unit = {}
) {
    val sheetTitle = when {
        modalState.stage == AssistantStage.RESULTS -> "Sugerencias del asistente"
        modalState.mode == AssistantInputMode.TEXT -> "Describir el repuesto"
        modalState.mode == AssistantInputMode.VOICE -> "Búsqueda por voz"
        else -> "Identificar pieza por foto"
    }

    KarsysSheetContainer(
        title = sheetTitle,
        onDismiss = onDismiss
    ) {
        when (modalState.stage) {
            AssistantStage.CAPTURING -> {
                when (modalState.mode) {
                    AssistantInputMode.TEXT -> TextCaptureStage(
                        draftText = modalState.draftText,
                        validationError = modalState.validationError,
                        onTextChange = onTextChange,
                        onSubmit = onSubmitText
                    )
                    AssistantInputMode.VOICE -> VoiceCaptureStage(onStopCapture = onFinishCapture)
                    AssistantInputMode.PHOTO -> CameraCaptureStage(
                        onClose = onDismiss,
                        onCapturePhoto = onFinishCapture
                    )
                }
            }
            AssistantStage.ANALYZING -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(KarsysSurfaceApp)
                        .border(1.dp, KarsysBorderHairline, RoundedCornerShape(18.dp))
                        .padding(vertical = 28.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = KarsysTurquoise,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = when (modalState.mode) {
                            AssistantInputMode.TEXT -> "Consultando al asistente..."
                            AssistantInputMode.VOICE -> "Consultando catálogo técnico..."
                            AssistantInputMode.PHOTO -> "Analizando geometría y referencia..."
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = KarsysBlack
                    )
                }
            }
            AssistantStage.RESULTS -> {
                val response = modalState.response
                if (response != null && modalState.mode == AssistantInputMode.TEXT) {
                    TextAssistantResults(
                        response = response,
                        validationError = modalState.validationError,
                        onAnswerClarification = onAnswerClarification,
                        onChooseCandidate = onChooseCandidate,
                        onGoToSearch = onGoToSearch
                    )
                } else if (response != null) {
                    val headerPrefix = if (response.mode == AssistantInputMode.PHOTO) {
                        "Pieza detectada:"
                    } else {
                        "Consulta:"
                    }
                    OrderInfoNoteBox(
                        title = "$headerPrefix \"${response.clarification.orEmpty()}\"",
                        text = "${response.interpretation} · Trace: ${response.traceId}",
                        containerColor = KarsysSurfacePrimarySoft,
                        borderColor = KarsysBorderPrimary,
                        textColor = KarsysTextSecondary,
                        titleColor = KarsysBlack
                    )

                    response.candidates.forEach { candidate ->
                        val fullPart = partsCatalog.firstOrNull { it.id == candidate.partId }
                            ?: PartItem(
                                id = candidate.partId,
                                publicId = candidate.partId,
                                category = PartCategory.BRAKES,
                                brand = "",
                                model = "",
                                yearsLabel = "",
                                isUniversal = false,
                                name = candidate.name,
                                oemCode = candidate.oemCode,
                                alternateCode = "",
                                equivalence = "",
                                technicalSource = candidate.technicalSource,
                                requiresVariant = false,
                                priceUsd = candidate.priceUsd,
                                isAvailable = candidate.isAvailable
                            )

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = KarsysWhite,
                            border = BorderStroke(1.dp, KarsysBorderDefault),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(KarsysSurfaceSubtle)
                                            .border(1.dp, KarsysBorderHairline, RoundedCornerShape(14.dp))
                                            .padding(6.dp)
                                    ) {
                                        PartTechnicalArtwork(
                                            part = fullPart,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (response.lowConfidence) {
                                                KarsysSurfaceSecondarySoft
                                            } else {
                                                KarsysSurfacePrimarySoft
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (response.lowConfidence) {
                                                    KarsysBorderSecondary
                                                } else {
                                                    KarsysBorderPrimary
                                                }
                                            )
                                        ) {
                                            Text(
                                                text = "${candidate.confidencePercent}% match",
                                                color = if (response.lowConfidence) {
                                                    KarsysBurgundy
                                                } else {
                                                    KarsysTurquoise
                                                },
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = candidate.name,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = KarsysBlack
                                        )
                                        Text(
                                            text = "${candidate.compatibilityLabel} · OEM ${candidate.oemCode}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = KarsysTextSecondary
                                        )
                                    }
                                }

                                if (response.lowConfidence) {
                                    Text(
                                        text = "Advertencia preventiva: confianza intermedia (0.50–0.70). Verifica modelo antes de comprar.",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = KarsysBurgundy
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    VerifiedShieldIcon(tint = KarsysTurquoise, size = 13.dp)
                                    Text(
                                        text = "Fuente: ${candidate.technicalSource}",
                                        fontSize = 11.sp,
                                        color = KarsysTextSecondary
                                    )
                                }

                                HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = BimonetaryCalculator.formatUsd(candidate.priceUsd),
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = KarsysBlack
                                        )
                                        if (bcvRate != null) {
                                            Text(
                                                text = "${BimonetaryCalculator.formatVes(candidate.priceUsd, bcvRate, 1)} VES",
                                                fontSize = 11.sp,
                                                color = KarsysTextSecondary
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { onAddCandidate(candidate) },
                                        enabled = candidate.isAvailable,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = KarsysTurquoise,
                                            contentColor = KarsysWhite
                                        )
                                    ) {
                                        Text(
                                            text = if (candidate.isAvailable) "+ Agregar" else "Agotado",
                                            fontSize = 12.sp,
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
    }
}

@Composable
private fun TextCaptureStage(
    draftText: String,
    validationError: String?,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            OutlinedTextField(
                value = draftText,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                isError = validationError != null,
                colors = karsysTextFieldColors(),
                shape = RoundedCornerShape(10.dp),
                label = { Text("Describe el repuesto") },
                supportingText = {
                    Text("${draftText.length}/1000")
                }
            )
            KarsysFieldErrorText(error = validationError)
        }
        Button(
            onClick = onSubmit,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KarsysTurquoise,
                contentColor = KarsysWhite
            )
        ) {
            Text("Consultar", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TextAssistantResults(
    response: AssistantQueryResponse,
    validationError: String?,
    onAnswerClarification: (String) -> Unit,
    onChooseCandidate: (AssistantCandidate) -> Unit,
    onGoToSearch: (String) -> Unit
) {
    var clarificationReply by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            response.fallback -> {
                Text(
                    text = response.message.orEmpty(),
                    color = KarsysBlack,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Button(
                    onClick = { onGoToSearch("searchByCode") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text("Buscar por código", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onGoToSearch("searchByVehicle") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Buscar por vehículo", fontWeight = FontWeight.Bold, color = KarsysTurquoise)
                }
            }
            response.status == AssistantResponseStatus.CLARIFY -> {
                Text(
                    text = response.clarification.orEmpty(),
                    color = KarsysBlack,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Column {
                    OutlinedTextField(
                        value = clarificationReply,
                        onValueChange = { clarificationReply = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        isError = validationError != null,
                        colors = karsysTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        label = { Text("Tu respuesta") }
                    )
                    KarsysFieldErrorText(error = validationError)
                }
                Button(
                    onClick = { onAnswerClarification(clarificationReply) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsysTurquoise,
                        contentColor = KarsysWhite
                    )
                ) {
                    Text("Responder", fontWeight = FontWeight.Bold)
                }
            }
            response.status == AssistantResponseStatus.ABSTAIN -> {
                Text(
                    text = response.message.orEmpty(),
                    color = KarsysBlack,
                    fontSize = 14.sp
                )
            }
            else -> {
                if (response.lowConfidence) {
                    Text(
                        text = "Confianza baja: verifica la compatibilidad antes de comprar.",
                        color = KarsysBurgundy,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                response.candidates.forEach { candidate ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = KarsysWhite,
                        border = BorderStroke(1.dp, KarsysBorderDefault),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Sugerencia",
                                color = KarsysTurquoise,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = candidate.name,
                                color = KarsysBlack,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${candidate.compatibilityLabel} · OEM ${candidate.oemCode}",
                                color = KarsysTextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${candidate.confidencePercent}% de confianza",
                                color = KarsysTextSecondary,
                                fontSize = 12.sp
                            )
                            candidate.sources.forEach { source ->
                                Text(
                                    text = source,
                                    color = KarsysTextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Button(
                                onClick = { onChooseCandidate(candidate) },
                                enabled = candidate.isAvailable,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KarsysTurquoise,
                                    contentColor = KarsysWhite
                                )
                            ) {
                                Text("Elegir esta pieza", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceCaptureStage(onStopCapture: () -> Unit) {
    val words = remember { KarsysSyntheticCatalog.VOICE_SAMPLE_TRANSCRIPT.split(" ") }
    var visibleWords by remember { mutableIntStateOf(0) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        launch {
            while (elapsedSeconds < 10) {
                delay(1000L)
                elapsedSeconds += 1
            }
        }
        for (i in 1..words.size) {
            delay(250L)
            visibleWords = i
        }
        delay(600L)
        onStopCapture()
    }

    val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringScale"
    )
    val eqScale by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqScale"
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(KarsysSurfaceApp)
                .border(1.dp, KarsysBorderHairline, RoundedCornerShape(18.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(68.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .scale(ringScale)
                        .clip(CircleShape)
                        .background(KarsysTurquoise.copy(alpha = 0.24f))
                )
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(KarsysTurquoise),
                    contentAlignment = Alignment.Center
                ) {
                    MicrophoneVectorIcon(tint = KarsysWhite, size = 24.dp)
                }
            }

            Row(
                modifier = Modifier.height(26.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val baseHeights = listOf(10.dp, 22.dp, 16.dp, 26.dp, 14.dp, 24.dp, 12.dp)
                baseHeights.forEachIndexed { idx, h ->
                    val factor = if (idx % 2 == 0) eqScale else (1.35f - eqScale).coerceIn(0.35f, 1f)
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(h * factor)
                            .clip(RoundedCornerShape(4.dp))
                            .background(KarsysTurquoise)
                    )
                }
            }

            Text(
                text = "00:%02d".format(elapsedSeconds),
                color = KarsysBurgundy,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KarsysWhite)
                    .border(1.dp, KarsysBorderDefault, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                val transcript = if (visibleWords == 0) {
                    "Escuchando..."
                } else {
                    words.take(visibleWords).joinToString(" ")
                }
                Text(
                    text = transcript,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysBlack
                )
            }
        }

        Button(
            onClick = onStopCapture,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KarsysTurquoise,
                contentColor = KarsysWhite
            )
        ) {
            Text("Detener y buscar repuesto", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CameraCaptureStage(
    onClose: () -> Unit,
    onCapturePhoto: () -> Unit
) {
    var flashOn by remember { mutableStateOf(false) }
    var isFlashing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(232.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(KarsysBlack)
        ) {
            // Retícula técnica y silueta guía
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                val cornerLen = 22.dp.toPx()
                val strokeW = 3.dp.toPx()

                // Esquinas turquesa
                drawLine(KarsysTurquoise, Offset(0f, 0f), Offset(cornerLen, 0f), strokeW, StrokeCap.Round)
                drawLine(KarsysTurquoise, Offset(0f, 0f), Offset(0f, cornerLen), strokeW, StrokeCap.Round)

                drawLine(KarsysTurquoise, Offset(size.width, 0f), Offset(size.width - cornerLen, 0f), strokeW, StrokeCap.Round)
                drawLine(KarsysTurquoise, Offset(size.width, 0f), Offset(size.width, cornerLen), strokeW, StrokeCap.Round)

                drawLine(KarsysTurquoise, Offset(0f, size.height), Offset(cornerLen, size.height), strokeW, StrokeCap.Round)
                drawLine(KarsysTurquoise, Offset(0f, size.height), Offset(0f, size.height - cornerLen), strokeW, StrokeCap.Round)

                drawLine(KarsysTurquoise, Offset(size.width, size.height), Offset(size.width - cornerLen, size.height), strokeW, StrokeCap.Round)
                drawLine(KarsysTurquoise, Offset(size.width, size.height), Offset(size.width, size.height - cornerLen), strokeW, StrokeCap.Round)

                // Guía central de repuesto
                val guideW = size.width * 0.52f
                val guideH = size.height * 0.36f
                drawRoundRect(
                    color = KarsysTurquoise,
                    topLeft = Offset((size.width - guideW) / 2f, (size.height - guideH) / 2f),
                    size = Size(guideW, guideH),
                    cornerRadius = CornerRadius(24f, 24f),
                    style = Stroke(width = 2.4.dp.toPx())
                )
            }

            // Controles superiores de HUD
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = { flashOn = !flashOn },
                    shape = RoundedCornerShape(999.dp),
                    color = if (flashOn) KarsysTurquoise else KarsysBlack.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, KarsysWhite.copy(alpha = 0.38f))
                ) {
                    Text(
                        text = if (flashOn) "Flash: On" else "Flash: Off",
                        color = KarsysWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    onClick = onClose,
                    shape = RoundedCornerShape(999.dp),
                    color = KarsysBlack.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, KarsysWhite.copy(alpha = 0.38f))
                ) {
                    Text(
                        text = "Cerrar",
                        color = KarsysWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Centra el repuesto o su código grabado (sin EXIF sensible)",
                color = KarsysSilverGray,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            )

            if (isFlashing) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(KarsysWhite.copy(alpha = 0.92f))
                )
            }
        }

        // Disparador de cámara
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(KarsysWhite)
                .border(4.dp, KarsysTurquoise, CircleShape)
                .clickable {
                    scope.launch {
                        isFlashing = true
                        delay(160L)
                        isFlashing = false
                        onCapturePhoto()
                    }
                }
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(KarsysTurquoise)
            )
        }
    }
}

/**
 * Modal 7: Confirmación de cancelación de pedido.
 */
@Composable
fun CancelOrderModalSheet(
    sequenceNumber: Int,
    onDismiss: () -> Unit,
    onConfirmCancel: (sequenceNumber: Int, reason: String) -> Unit
) {
    var cancelReason by remember { mutableStateOf("") }

    KarsysSheetContainer(
        title = "Cancelar pedido",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Puedes cancelar este pedido mientras no tenga un pago verificado. Las unidades reservadas se liberarán.",
            fontSize = 12.5.sp,
            color = KarsysTextSecondary,
            lineHeight = 18.sp
        )

        Column {
            FieldLabel("Motivo (opcional)")
            OutlinedTextField(
                value = cancelReason,
                onValueChange = { cancelReason = it },
                placeholder = { Text("Ej. Cambio de repuesto / ya no lo necesito", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = karsysTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text("Volver", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = { onConfirmCancel(sequenceNumber, cancelReason) },
                modifier = Modifier.weight(1.8f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysBurgundy,
                    contentColor = KarsysWhite
                )
            ) {
                Text("Sí, cancelar pedido", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// =============================================================================
// Controles auxiliares reutilizables dentro de los Bottom Sheets
// =============================================================================

@Composable
private fun SegmentedSelector(
    leftLabel: String,
    rightLabel: String,
    isLeftSelected: Boolean,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(KarsysSurfaceSubtle)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SegmentedTabItem(
            label = leftLabel,
            isSelected = isLeftSelected,
            onClick = onSelectLeft,
            modifier = Modifier.weight(1f)
        )
        SegmentedTabItem(
            label = rightLabel,
            isSelected = !isLeftSelected,
            onClick = onSelectRight,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SegmentedTabItem(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) KarsysWhite else KarsysSurfaceSubtle,
        shadowElevation = if (isSelected) 1.dp else 0.dp,
        modifier = modifier
    ) {
        Text(
            text = label,
            color = if (isSelected) KarsysTurquoise else KarsysTextSecondary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun DropdownSelectorField(
    label: String,
    selectedText: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        FieldLabel(label)
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                color = if (isError) KarsysSurfaceSecondarySoft else KarsysSurfaceApp,
                border = BorderStroke(
                    width = if (isError) 1.5.dp else 1.dp,
                    color = if (isError) KarsysBurgundy else KarsysBorderDefault
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysBlack,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = KarsysTextSecondary,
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
                                fontWeight = FontWeight.Medium,
                                color = KarsysBlack
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Campo de contraseña con ojo para mostrarla u ocultarla.
 */
@Composable
private fun PasswordOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    isError: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 12.5.sp) },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        isError = isError,
        shape = RoundedCornerShape(10.dp),
        colors = karsysTextFieldColors(),
        trailingIcon = {
            IconButton(onClick = onToggleVisibility) {
                Icon(
                    painter = painterResource(
                        if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility
                    ),
                    contentDescription = if (visible) "Ocultar contraseña" else "Mostrar contraseña",
                    tint = KarsysTextSecondary
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        color = KarsysBlack,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun karsysTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = KarsysWhite,
    unfocusedContainerColor = KarsysSurfaceApp,
    errorContainerColor = KarsysWhite,
    focusedBorderColor = KarsysTurquoise,
    unfocusedBorderColor = KarsysBorderDefault,
    errorBorderColor = KarsysBurgundy,
    focusedTextColor = KarsysBlack,
    unfocusedTextColor = KarsysBlack,
    errorTextColor = KarsysBlack,
    cursorColor = KarsysTurquoise,
    errorCursorColor = KarsysBurgundy
)

/**
 * Modal 8: Configuración de URL del servidor backend NestJS + verificación `/ready`.
 */
@Composable
fun ServerConfigModalSheet(
    currentUrl: String,
    isChecking: Boolean,
    serverReachable: Boolean?,
    onDismiss: () -> Unit,
    onSaveAndTest: (String) -> Unit,
    urlError: String? = null,
    onClearUrlError: () -> Unit = {}
) {
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }

    KarsysSheetContainer(
        title = "Conexión con Backend Karsys",
        onDismiss = onDismiss
    ) {
        val statusText = when (serverReachable) {
            true -> "Conectado · Endpoint /ready respondió correctamente."
            false -> "Sin respuesta · Verifica que el servidor esté activo y accesible desde el dispositivo."
            null -> "Ingresa la URL base del servidor GraphQL (sin /graphql)."
        }
        OrderInfoNoteBox(
            title = "Estado del servidor (${BuildConfig.ENVIRONMENT_NAME})",
            text = statusText,
            containerColor = when (serverReachable) {
                true -> KarsysSurfacePrimarySoft
                false -> KarsysSurfaceSecondarySoft
                null -> KarsysSurfaceSubtle
            },
            borderColor = when (serverReachable) {
                true -> KarsysBorderPrimary
                false -> KarsysBorderSecondary
                null -> KarsysBorderHairline
            },
            textColor = if (serverReachable == false) KarsysBurgundy else KarsysTextSecondary,
            titleColor = when (serverReachable) {
                true -> KarsysTurquoise
                false -> KarsysBurgundy
                null -> KarsysBlack
            }
        )

        Column {
            FieldLabel("URL base del servidor *")
            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    onClearUrlError()
                },
                placeholder = { Text(BuildConfig.API_BASE_URL, fontSize = 12.5.sp) },
                singleLine = true,
                enabled = !isChecking,
                isError = urlError != null,
                shape = RoundedCornerShape(10.dp),
                colors = karsysTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            KarsysFieldErrorText(error = urlError)
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = {
                    if (!isChecking) {
                        urlInput = BuildConfig.REMOTE_API_BASE_URL
                        onClearUrlError()
                    }
                },
                shape = RoundedCornerShape(999.dp),
                color = KarsysSurfacePrimarySoft,
                border = BorderStroke(1.dp, KarsysBorderPrimary)
            ) {
                Text(
                    text = "Remoto (promo70api)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysTurquoise,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Surface(
                onClick = {
                    if (!isChecking) {
                        urlInput = "http://10.0.2.2:3000"
                        onClearUrlError()
                    }
                },
                shape = RoundedCornerShape(999.dp),
                color = KarsysSurfaceApp,
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text(
                    text = "Emulador (10.0.2.2)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysBlack,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Surface(
                onClick = {
                    if (!isChecking) {
                        urlInput = "http://127.0.0.1:3000"
                        onClearUrlError()
                    }
                },
                shape = RoundedCornerShape(999.dp),
                color = KarsysSurfaceApp,
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text(
                    text = "Localhost (adb reverse)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysBlack,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isChecking,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Text("Cancelar", color = KarsysBlack, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = { onSaveAndTest(urlInput) },
                enabled = !isChecking,
                modifier = Modifier.weight(1.7f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KarsysTurquoise,
                    contentColor = KarsysWhite
                )
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        color = KarsysWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isChecking) "Probando..." else "Probar y guardar",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Modal 9: Detalle público de producto con verificación explícita de compatibilidad vehicular,
 * códigos técnicos (OEM, SKU, alternos y equivalencias), fuente técnica verificada (RN-02)
 * y precio público bimonetario (RN-04, RN-19, RN-24).
 */
@Composable
fun PartDetailModalSheet(
    part: PartItem,
    bcvRate: String?,
    partPrice: PartPriceState? = null,
    onQuantityChange: (Int) -> Unit = {},
    isOffline: Boolean,
    compatibilityStatus: PartCompatibilityStatus,
    activeVehicleLabel: String?,
    onSelectVehicle: () -> Unit,
    onDismiss: () -> Unit,
    quotesEnabled: Boolean = false,
    onRequestQuote: () -> Unit = {},
    onAddToCart: () -> Unit = {}
) {
    KarsysSheetContainer(
        title = "Detalle del repuesto",
        onDismiss = onDismiss
    ) {
        // Cabecera de imagen del producto (o espacio en blanco limpio) con badges de categoría y disponibilidad
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = KarsysWhite,
            border = BorderStroke(1.dp, KarsysBorderHairline)
        ) {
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
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = part.name,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = KarsysBlack,
                lineHeight = 22.sp
            )
            if (part.manufacturerBrand.isNotBlank()) {
                Text(
                    text = "Fabricante: ${part.manufacturerBrand}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KarsysTextSecondary
                )
            }
        }

        if (compatibilityStatus != PartCompatibilityStatus.NO_VEHICLE_SELECTED) {
            CompatibilityStatusBanner(
                status = compatibilityStatus,
                activeVehicleLabel = activeVehicleLabel.orEmpty(),
                fallbackApplication = part.compatibleApplications.firstOrNull()
                    ?: part.compatibleVehiclesLabel.takeIf { it.isNotBlank() }?.let {
                        "$it (${part.yearsLabel})"
                    }
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = KarsysSurfaceApp,
                border = BorderStroke(1.dp, KarsysBorderDefault)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Selecciona un vehículo para validar si esta pieza es compatible.",
                        fontSize = 11.5.sp,
                        color = KarsysTextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = onSelectVehicle,
                        shape = RoundedCornerShape(8.dp),
                        color = KarsysWhite,
                        border = BorderStroke(1.dp, KarsysBorderPrimary)
                    ) {
                        Text(
                            text = "Elegir",
                            color = KarsysTurquoise,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = KarsysSurfaceApp,
            border = BorderStroke(1.dp, KarsysBorderHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "REFERENCIAS TÉCNICAS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysTextMuted,
                    letterSpacing = 0.5.sp
                )
                DetailKeyValueRow(label = "Código OEM", value = part.oemCode)
                if (part.internalSku.isNotBlank()) {
                    DetailKeyValueRow(label = "SKU", value = part.internalSku)
                }
                if (part.alternateCode.isNotBlank()) {
                    DetailKeyValueRow(label = "Código alterno", value = part.alternateCode)
                }
                if (part.equivalence.isNotBlank()) {
                    DetailKeyValueRow(label = "Equivalencia", value = part.equivalence)
                }
                val detOpt = part.determinantOptions.firstOrNull()
                if (!part.determinantVariableName.isNullOrBlank() && !detOpt.isNullOrBlank()) {
                    DetailKeyValueRow(label = part.determinantVariableName, value = detOpt)
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = KarsysWhite,
            border = BorderStroke(1.dp, KarsysBorderHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "APLICACIONES VERIFICADAS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysTextMuted,
                    letterSpacing = 0.5.sp
                )
                val applications = when {
                    part.isUniversal -> listOf("Aplicación universal · Compatible con todos los vehículos")
                    part.compatibleApplications.isNotEmpty() -> part.compatibleApplications
                    part.compatibleVehiclesLabel.isNotBlank() -> listOf("${part.compatibleVehiclesLabel} (${part.yearsLabel})")
                    else -> listOf("${part.brand} ${part.model} (${part.yearsLabel})")
                }
                applications.forEach { app ->
                    Text(
                        text = "• $app",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysBlack,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VerifiedShieldIcon(tint = KarsysTurquoise, size = 15.dp)
            Text(
                text = "Fuente verificada: ${part.technicalSource}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KarsysTextSecondary
            )
        }

        HorizontalDivider(thickness = 1.dp, color = KarsysBorderHairline)

        partPrice?.errorMessage?.let { priceError ->
            KarsysErrorBanner(message = priceError)
        }

        val livePrice = partPrice?.price
        val quoteRequired = livePrice?.quoteRequired ?: part.quoteRequired
        if (quoteRequired) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Precio por cotizar",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                Text(
                    text = livePrice?.quoteMessage ?: "Monto sujeto a cotización vigente",
                    fontSize = 11.5.sp,
                    color = KarsysTextSecondary
                )
            }
        } else {
            val usd = livePrice?.usd ?: part.priceUsd
            val ves = livePrice?.ves
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = BimonetaryCalculator.formatUsd(usd),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KarsysBlack
                )
                val vesLabel = when {
                    ves != null -> "$ves VES (tasa BCV)"
                    bcvRate != null -> "${BimonetaryCalculator.formatVes(usd, bcvRate, partPrice?.quantity ?: 1)} VES (tasa BCV)"
                    else -> null
                }
                if (vesLabel != null) {
                    Text(
                        text = vesLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KarsysTextSecondary
                    )
                }
                Text(
                    text = "Precio base sin impuestos · el impuesto aplicable se desglosa al cotizar o confirmar.",
                    fontSize = 11.sp,
                    color = KarsysTextMuted,
                    lineHeight = 14.5.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cantidad",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = KarsysBlack
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onQuantityChange(-1) }) {
                    Text("−", color = KarsysBlack, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "${partPrice?.quantity ?: 1}",
                    modifier = Modifier.padding(horizontal = 12.dp),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = KarsysBlack
                )
                OutlinedButton(onClick = { onQuantityChange(1) }) {
                    Text("+", color = KarsysBlack, fontWeight = FontWeight.Bold)
                }
            }
        }

        Button(
            onClick = onAddToCart,
            enabled = part.isAvailable,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KarsysTurquoise,
                contentColor = KarsysWhite
            )
        ) {
            Text(
                text = if (part.isAvailable) "Agregar al carrito" else "Agotado",
                fontWeight = FontWeight.Bold
            )
        }

        QuoteRequestButton(
            quotesEnabled = quotesEnabled,
            isOffline = isOffline,
            onRequestQuote = onRequestQuote
        )
    }
}

@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = KarsysTextSecondary,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            fontSize = 12.5.sp,
            color = KarsysBlack,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End
        )
    }
}
