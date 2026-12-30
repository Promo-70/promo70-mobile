package com.example.promo70.model

import kotlinx.serialization.Serializable

/**
 * Entidad pública de repuesto automotriz para clientes externos.
 *
 * Respeta estrictamente RN-19 y RN-24: jamás incluye costos internos, márgenes de ganancia
 * ni ubicaciones físicas de almacén; únicamente disponibilidad comercial, códigos técnicos,
 * fuente documentada (RN-02) y precio público en texto decimal exacto (`Decimal`).
 */
@Serializable
data class PartItem(
    val id: String,
    val publicId: String,
    val category: PartCategory,
    val brand: String,
    val model: String,
    val yearsLabel: String,
    val isUniversal: Boolean,
    val name: String,
    val oemCode: String,
    val alternateCode: String,
    val equivalence: String,
    val technicalSource: String,
    val requiresVariant: Boolean,
    val priceUsd: String,
    val isAvailable: Boolean,
    val backendId: String? = null,
    val manufacturerBrand: String = "",
    val categorySlug: String = "",
    val determinantVariableName: String? = null,
    val determinantOptions: List<String> = emptyList(),
    val quoteRequired: Boolean = false,
    val priceVesSnapshot: String? = null,
    val compatibilityLevel: String? = null,
    val compatibleCarIds: List<String> = emptyList(),
    val compatibleEngineIds: List<String> = emptyList(),
    val compatibleVehiclesLabel: String = "",
    val compatibleApplications: List<String> = emptyList(),
    val internalSku: String = "",
    val hasExplicitCompatibilityData: Boolean = false,
    val imageUrl: String? = null
)
