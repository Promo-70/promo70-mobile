package com.example.promo70.model

/**
 * Entidad pública de repuesto automotriz para clientes externos.
 *
 * Respeta estrictamente RN-19 y RN-24: jamás incluye costos internos, márgenes de ganancia
 * ni ubicaciones físicas de almacén; únicamente disponibilidad comercial, códigos técnicos,
 * fuente documentada (RN-02) y precio público en texto decimal exacto (`Decimal`).
 */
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
    val isAvailable: Boolean
)
