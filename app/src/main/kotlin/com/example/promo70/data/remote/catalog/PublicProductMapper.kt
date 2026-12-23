package com.example.promo70.data.remote.catalog

import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.model.PartCategory
import com.example.promo70.model.PartItem
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Convierte un [PublicProductDto] de búsqueda pública en [PartItem] de la app.
 * Conserva el comportamiento previo de `mapPublicProductToPartItem`.
 */
fun PublicProductDto.toPartItem(
    brandHint: String = "",
    modelHint: String = "",
    yearHint: Int? = null,
    existingPart: PartItem? = null
): PartItem {
    val isUniversal = compatibility?.level == "UNIVERSAL" ||
        (existingPart?.isUniversal ?: category.slug.startsWith("lubricantes")) ||
        category.slug.startsWith("electrico") ||
        category.slug.startsWith("iluminacion")
    val mappedCategory = PartCategory.fromSlugOrName(category.slug, category.name)

    val altCode = alternateCodes.joinToString(" / ")
        .ifBlank { existingPart?.alternateCode.orEmpty() }
    val equiv = equivalents.joinToString(", ") { "${it.manufacturerBrand} ${it.oemCode}".trim() }
        .ifBlank { existingPart?.equivalence ?: description.orEmpty().ifBlank { "Repuesto $manufacturerBrand" } }

    val sources = compatibility?.sources.orEmpty().map { "${it.title} v${it.version}" }
    val technicalSource = sources.firstOrNull()
        ?: existingPart?.technicalSource
        ?: "Catálogo Técnico Karsys 2026"

    val priceDecimal = price.usd?.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val quoteRequired = price.quoteRequired || priceDecimal <= BigDecimal.ZERO
    val determinantVal = compatibility?.determinantValue

    val resolvedImageUrl = KarsysRemoteDataSource.normalizeValidImageUrl(
        imageUrl
            ?: KarsysRemoteDataSource.extractImageUrlFromTechnicalSpecs(technicalSpecs)
            ?: existingPart?.imageUrl
    )

    return PartItem(
        id = id,
        publicId = id,
        category = mappedCategory,
        brand = brandHint.ifBlank { existingPart?.brand ?: manufacturerBrand },
        model = modelHint.ifBlank { existingPart?.model ?: if (isUniversal) "Universal" else category.name },
        yearsLabel = yearHint?.toString()
            ?: existingPart?.yearsLabel
            ?: formatTechnicalSpecsSummary(technicalSpecs).ifBlank { "Universal" },
        isUniversal = isUniversal,
        name = name,
        oemCode = oemCode,
        alternateCode = altCode,
        equivalence = equiv,
        technicalSource = technicalSource,
        requiresVariant = existingPart?.requiresVariant ?: false,
        priceUsd = priceDecimal.setScale(2, RoundingMode.HALF_UP).toPlainString(),
        isAvailable = availability == "AVAILABLE",
        backendId = existingPart?.backendId,
        manufacturerBrand = manufacturerBrand,
        categorySlug = category.slug,
        determinantVariableName = existingPart?.determinantVariableName,
        determinantOptions = listOfNotNull(determinantVal).ifEmpty { existingPart?.determinantOptions.orEmpty() },
        quoteRequired = quoteRequired,
        priceVesSnapshot = price.ves,
        compatibilityLevel = compatibility?.level,
        compatibleCarIds = existingPart?.compatibleCarIds.orEmpty(),
        compatibleEngineIds = existingPart?.compatibleEngineIds.orEmpty(),
        compatibleVehiclesLabel = existingPart?.compatibleVehiclesLabel.orEmpty(),
        compatibleApplications = existingPart?.compatibleApplications.orEmpty(),
        internalSku = existingPart?.internalSku.orEmpty(),
        hasExplicitCompatibilityData = existingPart?.hasExplicitCompatibilityData ?: true,
        imageUrl = resolvedImageUrl
    )
}

/**
 * Convierte un resumen público (candidato del asistente) en [PartItem].
 * Sin categoría: [PartCategory.ALL]. La fuente técnica es la del candidato o "Sugerencia del asistente".
 */
fun PublicProductSummaryDto.toPartItem(technicalSource: String? = null): PartItem {
    val priceDecimal = price.usd?.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val quoteRequired = price.quoteRequired || priceDecimal <= BigDecimal.ZERO
    return PartItem(
        id = id,
        publicId = id,
        category = PartCategory.ALL,
        brand = manufacturerBrand,
        model = "",
        yearsLabel = "",
        isUniversal = false,
        name = name,
        oemCode = oemCode,
        alternateCode = "",
        equivalence = "",
        technicalSource = technicalSource?.ifBlank { null } ?: "Sugerencia del asistente",
        requiresVariant = false,
        priceUsd = priceDecimal.setScale(2, RoundingMode.HALF_UP).toPlainString(),
        isAvailable = availability == "AVAILABLE",
        manufacturerBrand = manufacturerBrand,
        quoteRequired = quoteRequired,
        priceVesSnapshot = price.ves
    )
}

private val IMAGE_SPEC_KEYS = setOf("imageurl", "image_url", "image", "photourl", "photo_url")

private fun formatTechnicalSpecsSummary(specs: JsonElement?): String {
    val obj = runCatching { specs?.jsonObject }.getOrNull() ?: return ""
    return obj.entries
        .filterNot { (k, _) -> k.lowercase(Locale.ROOT) in IMAGE_SPEC_KEYS }
        .joinToString(" · ") { (k, v) ->
            val valStr = runCatching { v.jsonPrimitive.content }.getOrElse { v.toString() }
            "${k.replace('_', ' ')}: $valStr"
        }
}
