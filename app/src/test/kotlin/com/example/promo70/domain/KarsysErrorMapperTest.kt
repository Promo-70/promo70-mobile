package com.example.promo70.domain

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pruebas unitarias para [KarsysErrorMapper], verificando homologación de códigos con el servidor
 * y sanitización de mensajes técnicos o en inglés.
 */
class KarsysErrorMapperTest {

    private val caracasZone: TimeZone = TimeZone.getTimeZone("America/Caracas")

    @Test
    fun val001Required_mapsToStandardRequiredMessageAndPreservesField() {
        val error = KarsysGraphQlException(
            message = "Field email is required",
            code = "VAL-001",
            field = "email",
            reason = "REQUIRED",
            traceId = "trace-101"
        )

        val mapped = KarsysErrorMapper.map(error, caracasZone)

        assertEquals("VAL-001", mapped.code)
        assertEquals(KarsysErrorMapper.MESSAGE_REQUIRED, mapped.message)
        assertEquals("email", mapped.field)
        assertEquals("trace-101", mapped.traceId)
    }

    @Test
    fun val001Invalid_preservesCleanSpanishMessageAndSanitizesTechnicalText() {
        val cleanError = KarsysGraphQlException(
            message = "El formato del correo electrónico no es válido.",
            code = "VAL-001",
            field = "email",
            reason = "INVALID"
        )
        val technicalError = KarsysGraphQlException(
            message = "Invalid BigInt value for productId",
            code = "VAL-001",
            field = "productId",
            reason = "INVALID"
        )

        assertEquals(
            "El formato del correo electrónico no es válido.",
            KarsysErrorMapper.map(cleanError, caracasZone).message
        )
        assertEquals(
            KarsysErrorMapper.MESSAGE_INVALID,
            KarsysErrorMapper.map(technicalError, caracasZone).message
        )
    }

    @Test
    fun unauthenticated_mapsAllSessionReasonsHomologated() {
        val cases = listOf(
            "REUSED" to KarsysErrorMapper.MESSAGE_SESSION_REUSED,
            "SESSION_IDLE" to KarsysErrorMapper.MESSAGE_SESSION_IDLE,
            "EXPIRED" to KarsysErrorMapper.MESSAGE_SESSION_EXPIRED,
            "REFRESH_EXPIRED" to KarsysErrorMapper.MESSAGE_SESSION_EXPIRED,
            null to KarsysErrorMapper.MESSAGE_UNAUTHENTICATED
        )

        cases.forEach { (extReason, expected) ->
            val err = KarsysGraphQlException(
                message = "Malformed authorization header",
                code = "UNAUTHENTICATED",
                extensionReason = extReason
            )
            assertEquals(expected, KarsysErrorMapper.map(err, caracasZone).message)
        }
    }

    @Test
    fun unauthenticated_duringLoginAttempt_returnsInvalidCredentialsAndSanitizesEnglish() {
        val englishUnauthorized = KarsysGraphQlException(
            message = "Unauthorized",
            code = "UNAUTHENTICATED"
        )
        val englishInvalidCredentials = KarsysGraphQlException(
            message = "Invalid credentials",
            code = "UNAUTHENTICATED"
        )
        val spanishBackendMessage = KarsysGraphQlException(
            message = "Usuario o contraseña incorrectos.",
            code = "UNAUTHENTICATED"
        )

        assertEquals(
            KarsysErrorMapper.MSG_INVALID_CREDENTIALS,
            KarsysErrorMapper.map(englishUnauthorized, caracasZone, isLoginAttempt = true).message
        )
        assertEquals(
            KarsysErrorMapper.MSG_INVALID_CREDENTIALS,
            KarsysErrorMapper.formatUserMessage(englishInvalidCredentials, caracasZone, isLoginAttempt = true)
        )
        assertEquals(
            KarsysErrorMapper.MSG_INVALID_CREDENTIALS,
            KarsysErrorMapper.formatUserMessage(spanishBackendMessage, caracasZone, isLoginAttempt = true)
        )

        // Fuera de login (isLoginAttempt = false) debe seguir indicando que requiere iniciar sesión
        assertEquals(
            KarsysErrorMapper.MESSAGE_UNAUTHENTICATED,
            KarsysErrorMapper.formatUserMessage(englishUnauthorized, caracasZone, isLoginAttempt = false)
        )

        // Razones de sesión específicas mantienen su mensaje incluso si isLoginAttempt = true
        val sessionIdle = KarsysGraphQlException(
            message = "Session idle",
            code = "UNAUTHENTICATED",
            extensionReason = "SESSION_IDLE"
        )
        val reused = KarsysGraphQlException(
            message = "Token reused",
            code = "UNAUTHENTICATED",
            extensionReason = "REUSED"
        )
        assertEquals(
            KarsysErrorMapper.MESSAGE_SESSION_IDLE,
            KarsysErrorMapper.formatUserMessage(sessionIdle, caracasZone, isLoginAttempt = true)
        )
        assertEquals(
            KarsysErrorMapper.MESSAGE_SESSION_REUSED,
            KarsysErrorMapper.formatUserMessage(reused, caracasZone, isLoginAttempt = true)
        )
    }

    @Test
    fun forbiddenNotFoundAndServiceUnavailable_alwaysUseCatalogMessages() {
        val forbidden = KarsysGraphQlException("Forbidden resource", code = "FORBIDDEN")
        val notFound = KarsysGraphQlException("Record not found in prisma", code = "NOT_FOUND")
        val unavailable = KarsysGraphQlException("503 Service Unavailable", code = "SERVICE_UNAVAILABLE")

        assertEquals(KarsysErrorMapper.MESSAGE_FORBIDDEN, KarsysErrorMapper.formatUserMessage(forbidden))
        assertEquals(KarsysErrorMapper.MESSAGE_NOT_FOUND, KarsysErrorMapper.formatUserMessage(notFound))
        assertEquals(KarsysErrorMapper.MESSAGE_SERVICE_UNAVAILABLE, KarsysErrorMapper.formatUserMessage(unavailable))
    }

    @Test
    fun conflictAndEmailNotVerified_preserveCleanSpanishOrFallbackWhenTechnical() {
        val cleanConflict = KarsysGraphQlException("Ya confirmaste otro candidato.", code = "CONFLICT")
        val rawConflict = KarsysGraphQlException("Unique constraint failed on taxId", code = "CONFLICT")
        val cleanVerify = KarsysGraphQlException("Confirma tu correo antes de iniciar sesión.", code = "EMAIL_NOT_VERIFIED")
        val rawVerify = KarsysGraphQlException("Unauthorized: email not verified", code = "EMAIL_NOT_VERIFIED")

        assertEquals("Ya confirmaste otro candidato.", KarsysErrorMapper.formatUserMessage(cleanConflict))
        assertEquals(KarsysErrorMapper.MESSAGE_CONFLICT, KarsysErrorMapper.formatUserMessage(rawConflict))
        assertEquals("Confirma tu correo antes de iniciar sesión.", KarsysErrorMapper.formatUserMessage(cleanVerify))
        assertEquals(KarsysErrorMapper.MESSAGE_EMAIL_NOT_VERIFIED, KarsysErrorMapper.formatUserMessage(rawVerify))
    }

    @Test
    fun accountLocked_convertsUtcToLocalTimeOrFallsBackWhenMissing() {
        val lockedWithTime = KarsysGraphQlException(
            message = "Account locked",
            code = "ACCOUNT_LOCKED",
            lockedUntil = "2026-12-22T18:30:00.000Z"
        )
        val lockedWithoutMillis = KarsysGraphQlException(
            message = "Account locked",
            code = "ACCOUNT_LOCKED",
            lockedUntil = "2026-12-22T18:45:00Z"
        )
        val lockedInvalid = KarsysGraphQlException(
            message = "Account locked",
            code = "ACCOUNT_LOCKED",
            lockedUntil = "not-a-date"
        )

        assertEquals(
            "Cuenta bloqueada por intentos fallidos hasta las 14:30.",
            KarsysErrorMapper.formatUserMessage(lockedWithTime, caracasZone)
        )
        assertEquals(
            "Cuenta bloqueada por intentos fallidos hasta las 14:45.",
            KarsysErrorMapper.formatUserMessage(lockedWithoutMillis, caracasZone)
        )
        assertEquals(
            KarsysErrorMapper.MESSAGE_ACCOUNT_LOCKED_FALLBACK,
            KarsysErrorMapper.formatUserMessage(lockedInvalid, caracasZone)
        )
    }

    @Test
    fun graphQlValidationAndInternalServerErrors_neverExposeTechnicalDetails() {
        val gqlValidation = KarsysGraphQlException(
            message = "Cannot query field \"manufacturerBrand\" on type \"Product\".",
            code = "GRAPHQL_VALIDATION_FAILED"
        )
        val internal = KarsysGraphQlException(
            message = "PrismaClientKnownRequestError: http://10.0.2.2:3000/graphql",
            code = "INTERNAL_SERVER_ERROR"
        )

        assertEquals(KarsysErrorMapper.MESSAGE_GENERIC, KarsysErrorMapper.formatUserMessage(gqlValidation))
        assertEquals(KarsysErrorMapper.MESSAGE_GENERIC, KarsysErrorMapper.formatUserMessage(internal))
    }

    @Test
    fun networkAndUnknownExceptions_hideRawUrlsHtmlAndOkHttpMessages() {
        val networkErr = KarsysNetworkException(
            "Error HTTP 502 en https://promo70api.example.com/graphql: <html>Bad Gateway</html>"
        )
        val timeoutErr = SocketTimeoutException("failed to connect to /10.0.2.2 (port 3000)")
        val ioErr = IOException("Unable to resolve host \"promo70api.example.com\"")
        val unknownErr = IllegalStateException("NullPointerException at GraphQL line 42")

        val networkMapped = KarsysErrorMapper.map(networkErr)
        assertEquals(KarsysErrorMapper.MESSAGE_NETWORK, networkMapped.message)
        assertFalse(networkMapped.message.contains("http"))
        assertFalse(networkMapped.message.contains("502"))
        assertFalse(networkMapped.message.contains("<html"))

        assertEquals(KarsysErrorMapper.MESSAGE_NETWORK, KarsysErrorMapper.formatUserMessage(timeoutErr))
        assertEquals(KarsysErrorMapper.MESSAGE_NETWORK, KarsysErrorMapper.formatUserMessage(ioErr))
        assertEquals(KarsysErrorMapper.MESSAGE_GENERIC, KarsysErrorMapper.formatUserMessage(unknownErr))
    }

    @Test
    fun sanitizeServerMessage_filtersEnglishTechnicalStringsAndAcceptsNeutralSpanish() {
        assertNull(KarsysErrorMapper.sanitizeServerMessage("Malformed authorization header"))
        assertNull(KarsysErrorMapper.sanitizeServerMessage("Cannot query field foo"))
        assertNull(KarsysErrorMapper.sanitizeServerMessage("https://internal.local/graphql"))
        assertNull(KarsysErrorMapper.sanitizeServerMessage("<html><body>500</body></html>"))
        assertNull(KarsysErrorMapper.sanitizeServerMessage("   "))
        assertEquals(
            "El código ingresado no existe en el catálogo.",
            KarsysErrorMapper.sanitizeServerMessage("El código ingresado no existe en el catálogo.")
        )
    }
}
