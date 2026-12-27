package com.example.promo70.domain

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Representación homogénea de error lista para mostrarse en la interfaz móvil de Karsys Motriz.
 *
 * Garantiza mensajes en español neutro sin detalles técnicos crudos ni trazas en inglés.
 */
data class KarsysUiError(
    val code: String?,
    val message: String,
    val field: String? = null,
    val traceId: String? = null
)

/**
 * Traductor centralizado de errores de red, validación y negocio hacia el catálogo homologado
 * en español neutro alineado con el servidor (`x-lang: es`).
 */
object KarsysErrorMapper {

    const val MESSAGE_REQUIRED = "Este campo es obligatorio."
    const val MESSAGE_INVALID = "El valor indicado no es válido."
    const val MSG_INVALID_CREDENTIALS = "Usuario o contraseña incorrectos."
    const val MESSAGE_UNAUTHENTICATED = "Debes iniciar sesión para realizar esta acción."
    const val MESSAGE_SESSION_REUSED =
        "Se detectó un problema de seguridad con tu sesión. Inicia sesión de nuevo."
    const val MESSAGE_SESSION_IDLE = "Tu sesión expiró por inactividad. Inicia sesión de nuevo."
    const val MESSAGE_SESSION_EXPIRED = "Tu sesión expiró. Inicia sesión de nuevo."
    const val MESSAGE_FORBIDDEN = "No tienes permiso para realizar esta acción."
    const val MESSAGE_NOT_FOUND = "El registro solicitado no existe."
    const val MESSAGE_CONFLICT =
        "Ya existe un registro con esos datos o la operación entró en conflicto. Revisa e intenta de nuevo."
    const val MESSAGE_EMAIL_NOT_VERIFIED =
        "Tu correo electrónico aún no ha sido confirmado. Revisa tu bandeja de entrada o solicita un nuevo enlace de confirmación."
    const val MESSAGE_ACCOUNT_LOCKED_FALLBACK =
        "La cuenta está bloqueada por demasiados intentos fallidos. Intenta más tarde."
    const val MESSAGE_SERVICE_UNAVAILABLE =
        "El servicio no está disponible temporalmente. Intenta más tarde."
    const val MESSAGE_NETWORK =
        "No pudimos conectar con el servidor. Verifica tu conexión a internet e intenta de nuevo."
    const val MESSAGE_GENERIC =
        "No pudimos completar la operación. Intenta de nuevo más tarde."

    private val TECHNICAL_OR_ENGLISH_PATTERNS = listOf(
        "malformed authorization header",
        "invalid bigint",
        "cannot query field",
        "http://",
        "https://",
        "<html",
        "<!doctype",
        "exception",
        "stacktrace",
        "sockettimeout",
        "unable to resolve host",
        "failed to connect",
        "connection refused",
        "connection reset",
        "econnrefused",
        "etimedout",
        "enotfound",
        "unauthorized",
        "invalid credentials",
        "wrong password",
        "incorrect password",
        "forbidden resource",
        "bad request",
        "internal server error",
        "service unavailable",
        "bad gateway",
        "gateway timeout",
        "prisma",
        "graphql",
        "syntax error",
        "unexpected token",
        "cannot read propert",
        "unique constraint",
        "foreign key constraint",
        "null pointer",
        "jwt expired",
        "invalid token",
        "token expired",
        "error http",
        "respuesta http"
    )

    private val UTC_TIMESTAMP_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    /**
     * Convierte cualquier excepción recibida en un [KarsysUiError] homologado en español neutro.
     */
    fun map(
        error: Throwable,
        timeZone: TimeZone = TimeZone.getDefault(),
        isLoginAttempt: Boolean = false
    ): KarsysUiError {
        return when (error) {
            is KarsysGraphQlException -> mapGraphQlException(error, timeZone, isLoginAttempt)
            is KarsysNetworkException, is IOException -> KarsysUiError(
                code = DomainErrorCode.BACKEND_UNAVAILABLE.code,
                message = MESSAGE_NETWORK
            )
            else -> KarsysUiError(
                code = DomainErrorCode.BACKEND_REQUEST_FAILED.code,
                message = MESSAGE_GENERIC
            )
        }
    }

    /**
     * Devuelve únicamente el mensaje en español neutro homologado para el usuario.
     */
    fun formatUserMessage(
        error: Throwable,
        timeZone: TimeZone = TimeZone.getDefault(),
        isLoginAttempt: Boolean = false
    ): String = map(error, timeZone, isLoginAttempt).message

    /**
     * Formatea el mensaje de cuenta bloqueada convirtiendo la marca ISO UTC a la hora local
     * del dispositivo cuando está disponible.
     */
    fun formatAccountLockedMessage(
        lockedUntilIso: String?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val lockedAt = lockedUntilIso?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            UTC_TIMESTAMP_PATTERNS.firstNotNullOfOrNull { pattern ->
                runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        this.timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(raw)
                }.getOrNull()
            }
        } ?: return MESSAGE_ACCOUNT_LOCKED_FALLBACK

        val localTime = SimpleDateFormat("HH:mm", Locale.US).apply {
            this.timeZone = timeZone
        }.format(lockedAt)
        return "Cuenta bloqueada por intentos fallidos hasta las $localTime."
    }

    private fun mapGraphQlException(
        error: KarsysGraphQlException,
        timeZone: TimeZone,
        isLoginAttempt: Boolean
    ): KarsysUiError {
        val code = error.code?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val reason = error.reason?.trim()?.uppercase(Locale.ROOT)
        val extensionReason = error.extensionReason?.trim()?.uppercase(Locale.ROOT)
        val cleanServerMessage = sanitizeServerMessage(error.message)

        val message = when (code) {
            "VAL-001" -> when (reason) {
                "REQUIRED" -> MESSAGE_REQUIRED
                "INVALID" -> cleanServerMessage ?: MESSAGE_INVALID
                else -> cleanServerMessage ?: MESSAGE_INVALID
            }
            "UNAUTHENTICATED" -> when (extensionReason) {
                "REUSED" -> MESSAGE_SESSION_REUSED
                "SESSION_IDLE" -> MESSAGE_SESSION_IDLE
                "EXPIRED", "REFRESH_EXPIRED" -> MESSAGE_SESSION_EXPIRED
                else -> if (isLoginAttempt) {
                    cleanServerMessage ?: MSG_INVALID_CREDENTIALS
                } else {
                    MESSAGE_UNAUTHENTICATED
                }
            }
            "FORBIDDEN" -> MESSAGE_FORBIDDEN
            "NOT_FOUND" -> MESSAGE_NOT_FOUND
            "CONFLICT" -> cleanServerMessage ?: MESSAGE_CONFLICT
            "EMAIL_NOT_VERIFIED" -> cleanServerMessage ?: MESSAGE_EMAIL_NOT_VERIFIED
            "ACCOUNT_LOCKED" -> formatAccountLockedMessage(error.lockedUntil, timeZone)
            "SERVICE_UNAVAILABLE" -> MESSAGE_SERVICE_UNAVAILABLE
            "GRAPHQL_VALIDATION_FAILED",
            "INTERNAL_SERVER_ERROR" -> MESSAGE_GENERIC
            else -> cleanServerMessage ?: MESSAGE_GENERIC
        }

        return KarsysUiError(
            code = code,
            message = message,
            field = error.field?.trim()?.takeIf { it.isNotEmpty() },
            traceId = error.traceId?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Filtra mensajes técnicos, trazas o textos crudos en inglés para no exponerlos al usuario.
     */
    internal fun sanitizeServerMessage(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        if (TECHNICAL_OR_ENGLISH_PATTERNS.any { pattern -> lower.contains(pattern) }) {
            return null
        }
        return trimmed
    }
}
