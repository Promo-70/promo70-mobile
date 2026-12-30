package com.example.promo70.data.remote

import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Comprobación de disponibilidad del backend y utilidades de imagen pública.
 *
 * Cumple RN-19 y RN-24: nunca solicita ni almacena `costUsd`, márgenes ni ubicaciones de almacén.
 */
class KarsysRemoteDataSource(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun checkReadiness(baseUrl: String): Boolean = client.checkReadiness(baseUrl)

    companion object {
        private val IMAGE_SPEC_KEYS = setOf("imageurl", "image_url", "image", "photourl", "photo_url")

        internal fun normalizeValidImageUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            return if (parsed.scheme == "http" || parsed.scheme == "https") {
                parsed.toString()
            } else {
                null
            }
        }

        internal fun extractImageUrlFromTechnicalSpecs(specs: JsonElement?): String? {
            val obj = runCatching { specs?.jsonObject }.getOrNull() ?: return null
            for ((key, value) in obj.entries) {
                if (key.lowercase(Locale.ROOT) in IMAGE_SPEC_KEYS) {
                    val raw = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                    normalizeValidImageUrl(raw)?.let { return it }
                }
            }
            return null
        }
    }
}
