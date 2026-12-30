package com.example.promo70.model

/**
 * Modalidad de entrada del asistente.
 * `TEXT` consulta el backend; voz y foto siguen sintéticas.
 */
enum class AssistantInputMode {
    TEXT,
    VOICE,
    PHOTO
}

/**
 * Estado contractual de respuesta del asistente:
 * - `ANSWER`: propone candidatos
 * - `CLARIFY`: el asistente pregunta antes de proponer piezas
 * - `ABSTAIN`: no hay información suficiente
 *
 * La banda de confianza 0,50–0,70 se indica con [AssistantQueryResponse.lowConfidence], no con `CLARIFY`.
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
    val suggestedVariant: String = "",
    val sources: List<String> = emptyList(),
    val isSuggestion: Boolean = true
) {
    val confidencePercent: Int
        get() = (confidenceScore * 100.0).toInt()
}

/**
 * Respuesta del asistente alineada con `askAssistant`.
 */
data class AssistantQueryResponse(
    val mode: AssistantInputMode,
    val status: AssistantResponseStatus,
    val clarification: String? = null,
    val candidates: List<AssistantCandidate>,
    val interpretation: String,
    val traceId: String,
    val queryId: String? = null,
    val message: String? = null,
    val lowConfidence: Boolean = false,
    val fallback: Boolean = false,
    val fallbackOperations: List<String> = emptyList(),
    val candidateParts: List<PartItem> = emptyList()
)
