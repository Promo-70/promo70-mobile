package com.example.promo70.data.remote

import com.example.promo70.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class GraphQlErrorLocation(
    val line: Int = 0,
    val column: Int = 0
)

@Serializable
data class GraphQlErrorDetail(
    val field: String? = null,
    val reason: String? = null,
    val requote: Boolean? = null
)

@Serializable
data class GraphQlErrorExtensions(
    val code: String? = null,
    val details: GraphQlErrorDetail? = null,
    val traceId: String? = null,
    val lockedUntil: String? = null,
    val field: String? = null,
    val reason: String? = null
)

@Serializable
data class GraphQlErrorDto(
    val message: String,
    val locations: List<GraphQlErrorLocation> = emptyList(),
    val extensions: GraphQlErrorExtensions? = null
)

@Serializable
data class GraphQlEnvelope(
    val data: JsonObject? = null,
    val errors: List<GraphQlErrorDto>? = null
)

/**
 * Error de negocio del contrato PL-04.
 *
 * [reason] es `extensions.details.reason` (`REQUIRED` / `INVALID`); [extensionReason] es
 * `extensions.reason` (`REUSED`, `SESSION_IDLE`, `RESET_LINK_INVALID`).
 */
class KarsysGraphQlException(
    override val message: String,
    val code: String? = null,
    val field: String? = null,
    val reason: String? = null,
    val lockedUntil: String? = null,
    val traceId: String? = null,
    val extensionReason: String? = null,
    val requote: Boolean = false
) : Exception(message)

class KarsysNetworkException(
    override val message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Cliente HTTP/GraphQL sobre OkHttp configurado para los contratos PL-04 e i18n (`x-lang: es`)
 * del backend Karsys NestJS.
 */
class KarsysGraphQlClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    val json: Json = defaultJson()
) {

    suspend fun <T> execute(
        baseUrl: String,
        query: String,
        variables: JsonObject = buildJsonObject {},
        accessToken: String? = null,
        deserializer: DeserializationStrategy<T>
    ): T = withContext(Dispatchers.IO) {
        val normalizedBase = normalizeBaseUrl(baseUrl)
        val endpoint = "$normalizedBase/graphql"
        val payload = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }
        val body = json.encodeToString(JsonObject.serializer(), payload)
            .toRequestBody(JSON_MEDIA_TYPE)

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("x-lang", "es")

        if (!accessToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $accessToken")
        }

        val response = try {
            httpClient.newCall(requestBuilder.build()).execute()
        } catch (io: IOException) {
            throw KarsysNetworkException("Sin conexión con $normalizedBase: ${io.message ?: "error de red"}", io)
        }

        response.use { res ->
            val rawBody = res.body.string()
            if (rawBody.isBlank()) {
                if (!res.isSuccessful) {
                    throw KarsysNetworkException("Respuesta HTTP ${res.code} vacía del servidor.")
                }
                throw KarsysNetworkException("El servidor devolvió una respuesta vacía.")
            }

            val envelope = runCatching {
                json.decodeFromString(GraphQlEnvelope.serializer(), rawBody)
            }.getOrElse { parseErr ->
                if (!res.isSuccessful) {
                    throw KarsysNetworkException("Error HTTP ${res.code}: $rawBody", parseErr)
                }
                throw KarsysNetworkException("Formato JSON inesperado del servidor.", parseErr)
            }

            val firstError = envelope.errors?.firstOrNull()
            if (firstError != null) {
                throw KarsysGraphQlException(
                    message = firstError.message,
                    code = firstError.extensions?.code,
                    field = firstError.extensions?.details?.field ?: firstError.extensions?.field,
                    reason = firstError.extensions?.details?.reason,
                    lockedUntil = firstError.extensions?.lockedUntil,
                    traceId = firstError.extensions?.traceId,
                    extensionReason = firstError.extensions?.reason,
                    requote = firstError.extensions?.details?.requote == true
                )
            }

            val dataObj = envelope.data
                ?: throw KarsysNetworkException("Respuesta GraphQL sin campo 'data' (HTTP ${res.code}).")

            json.decodeFromJsonElement(deserializer, dataObj)
        }
    }

    suspend fun checkReadiness(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val normalizedBase = normalizeBaseUrl(baseUrl)
        val request = Request.Builder()
            .url("$normalizedBase/ready")
            .get()
            .header("Accept", "application/json")
            .header("x-lang", "es")
            .build()

        try {
            httpClient.newCall(request).execute().use { res ->
                res.isSuccessful
            }
        } catch (io: IOException) {
            throw KarsysNetworkException("No se pudo alcanzar $normalizedBase/ready: ${io.message}", io)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Normaliza la URL base del servidor removiendo barras finales y sufijos de endpoints
         * conocidos (`/health`, `/ready`, `/graphql`) para evitar rutas duplicadas.
         */
        fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            val withScheme = when {
                trimmed.isEmpty() -> BuildConfig.API_BASE_URL.trim().trimEnd('/')
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                else -> "http://$trimmed"
            }
            return stripKnownEndpointSuffix(withScheme)
        }

        private fun stripKnownEndpointSuffix(url: String): String {
            val suffixes = listOf("/graphql", "/health", "/ready")
            var current = url.trimEnd('/')
            var changed = true
            while (changed) {
                changed = false
                for (suffix in suffixes) {
                    if (current.endsWith(suffix, ignoreCase = true)) {
                        current = current.dropLast(suffix.length).trimEnd('/')
                        changed = true
                    }
                }
            }
            return current
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
            explicitNulls = false
        }
    }
}
