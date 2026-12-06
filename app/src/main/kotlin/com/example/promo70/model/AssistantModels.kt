package com.example.promo70.model

/**
 * Modalidad de entrada multimodal hacia la pasarela de IA (`promo70-ai`).
 */
enum class AssistantInputMode {
    VOICE,
    PHOTO
}

/**
 * Estado contractual de respuesta del asistente (Manual de Software v1.1, Sección 5):
 * - `ANSWER`: confianza >= 0.70
 * - `CLARIFY`: confianza en [0.50, 0.70), incluye advertencia preventiva
 * - `ABSTAIN`: confianza < 0.50, jamás inventa piezas
 */
enum class AssistantResponseStatus {
    ANSWER,
    CLARIFY,
    ABSTAIN
}

/**
 * Candidato de repuesto sugerido por el asistente con trazabilidad de fuente técnica (RN-02, RN-03).
 */
data class AssistantCandidate(
    val partId: String,
    val name: String,
    val compatibilityLabel: String,
    val oemCode: String,
    val technicalSource: String,
    val priceUsd: String,
    val isAvailable: Boolean,
    val confidenceScore: Double,
    val suggestedVariant: String = ""
) {
    val confidencePercent: Int
        get() = (confidenceScore * 100.0).toInt()

    val requiresPreventiveWarning: Boolean
        get() = confidenceScore in 0.50..<0.70
}

/**
 * Contrato estructurado de respuesta del asistente `{ status, question, candidates[], interpretation, traceId }`.
 */
data class AssistantQueryResponse(
    val mode: AssistantInputMode,
    val status: AssistantResponseStatus,
    val question: String,
    val candidates: List<AssistantCandidate>,
    val interpretation: String,
    val traceId: String
)
