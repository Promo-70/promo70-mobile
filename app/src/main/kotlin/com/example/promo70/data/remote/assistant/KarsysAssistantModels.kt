package com.example.promo70.data.remote.assistant

import com.example.promo70.data.remote.catalog.PublicProductSummaryDto
import com.example.promo70.data.remote.catalog.toPartItem
import com.example.promo70.model.AssistantCandidate
import com.example.promo70.model.AssistantInputMode
import com.example.promo70.model.AssistantQueryResponse
import com.example.promo70.model.AssistantResponseStatus
import kotlinx.serialization.Serializable

@Serializable
data class AssistantSourceDto(
    val title: String,
    val version: String,
    val page: Double? = null,
    val section: String? = null
)

@Serializable
data class AssistantCandidateDto(
    val confidence: Double,
    val suggestion: Boolean = true,
    val product: PublicProductSummaryDto,
    val sources: List<AssistantSourceDto> = emptyList()
)

@Serializable
data class AssistantAnswerDto(
    val queryId: String,
    val status: String,
    val clarification: String? = null,
    val message: String? = null,
    val lowConfidence: Boolean = false,
    val fallback: Boolean = false,
    val fallbackOperations: List<String> = emptyList(),
    val candidates: List<AssistantCandidateDto> = emptyList()
)

@Serializable
data class AssistantConfirmationDto(
    val queryId: String,
    val productId: String,
    val confirmed: Boolean
)

@Serializable
data class AskAssistantData(val askAssistant: AssistantAnswerDto)

@Serializable
data class ConfirmAssistantData(val confirmAssistantCandidate: AssistantConfirmationDto)

/**
 * Traduce la respuesta del backend al modelo de la app.
 * La fuente se muestra como `"<title> v<version>"` y, si hay página, `" · p. <page>"`.
 */
fun AssistantAnswerDto.toResponse(mode: AssistantInputMode): AssistantQueryResponse {
    val mappedCandidates = candidates.map { candidate ->
        val sources = candidate.sources.map { it.displayLabel() }
        AssistantCandidate(
            partId = candidate.product.id,
            name = candidate.product.name,
            compatibilityLabel = candidate.product.manufacturerBrand,
            oemCode = candidate.product.oemCode,
            technicalSource = sources.firstOrNull() ?: "Sugerencia del asistente",
            priceUsd = candidate.product.price.usd ?: "0.00",
            isAvailable = candidate.product.availability == "AVAILABLE",
            confidenceScore = candidate.confidence,
            sources = sources,
            isSuggestion = candidate.suggestion
        )
    }
    val parts = candidates.mapIndexed { index, candidate ->
        candidate.product.toPartItem(mappedCandidates[index].technicalSource)
    }
    val status = runCatching { AssistantResponseStatus.valueOf(status) }
        .getOrDefault(AssistantResponseStatus.ABSTAIN)
    return AssistantQueryResponse(
        mode = mode,
        status = status,
        clarification = clarification,
        candidates = mappedCandidates,
        interpretation = message.orEmpty(),
        traceId = queryId,
        queryId = queryId,
        message = message,
        lowConfidence = lowConfidence,
        fallback = fallback,
        fallbackOperations = fallbackOperations,
        candidateParts = parts
    )
}

internal fun AssistantSourceDto.displayLabel(): String {
    val base = "$title v$version"
    val pageValue = page ?: return base
    val pageText = if (pageValue % 1.0 == 0.0) pageValue.toInt().toString() else pageValue.toString()
    return "$base · p. $pageText"
}
