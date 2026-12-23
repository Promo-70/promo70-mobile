package com.example.promo70.data.repository

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.model.AuthSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Fuente única del access token de la sesión remota.
 *
 * El refresh token del backend es de un solo uso: presentar uno ya usado revoca toda la familia
 * de sesiones (`reason: REUSED`). Por eso los refrescos se serializan con un [Mutex] y quien
 * espera reutiliza el token que obtuvo el primero en lugar de refrescar otra vez.
 */
class SessionTokenProvider(
    private val sessionRepository: SessionRepository,
    private val authApi: KarsysAuthApi,
    private val baseUrlProvider: suspend () -> String,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val refreshSkewMillis: Long = 60_000L
) {
    private val refreshMutex = Mutex()
    private val expiredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emite cuando la sesión se cerró porque el backend rechazó el refresh token. */
    val sessionExpired: SharedFlow<Unit> = expiredEvents.asSharedFlow()

    /**
     * Devuelve un access token vigente, refrescándolo si vence en menos de [refreshSkewMillis].
     * Devuelve `null` para invitados y sesiones demo locales.
     */
    suspend fun currentAccessToken(): String? {
        val session = sessionRepository.sessionFlow.first()
        if (!session.hasRemoteTokens) return null
        val token = session.accessToken!!
        return if (isNearExpiry(session.expiresAtEpochMillis)) refresh(staleAccessToken = token) else token
    }

    /**
     * Indica si la sesión guardada ya no puede recuperarse sin volver a iniciar sesión: el refresh
     * token venció, o es una sesión remota de una versión anterior que no guardaba refresh token.
     */
    suspend fun isSessionUnrecoverable(): Boolean {
        val session = sessionRepository.sessionFlow.first()
        if (!session.isAuthenticated) return false
        val accessToken = session.accessToken.orEmpty()
        if (accessToken.startsWith(AuthSession.DEMO_ACCESS_TOKEN_PREFIX)) return false
        if (session.refreshToken.isNullOrBlank()) return true
        val refreshExpiresAt = session.refreshExpiresAtEpochMillis ?: return false
        return refreshExpiresAt <= nowMillis()
    }

    /**
     * Ejecuta [block] con el token actual. Si el backend responde `UNAUTHENTICATED`, refresca una
     * sola vez y reintenta una sola vez.
     */
    suspend fun <T> withAccessToken(block: suspend (accessToken: String?) -> T): T {
        val token = currentAccessToken()
        return try {
            block(token)
        } catch (ex: KarsysGraphQlException) {
            if (token == null || ex.code != UNAUTHENTICATED) throw ex
            block(refresh(staleAccessToken = token))
        }
    }

    private suspend fun refresh(staleAccessToken: String): String = refreshMutex.withLock {
        val session = sessionRepository.sessionFlow.first()
        val current = session.accessToken
        if (current != null && current != staleAccessToken && !isNearExpiry(session.expiresAtEpochMillis)) {
            return@withLock current
        }
        val refreshToken = session.refreshToken
            ?: throw KarsysGraphQlException("Sesión sin refresh token.", code = UNAUTHENTICATED)

        val payload = try {
            authApi.refresh(baseUrlProvider(), refreshToken)
        } catch (ex: KarsysGraphQlException) {
            if (ex.code == UNAUTHENTICATED) {
                sessionRepository.clearSession()
                expiredEvents.tryEmit(Unit)
            }
            throw ex
        }

        val now = nowMillis()
        sessionRepository.updateTokens(
            accessToken = payload.accessToken,
            refreshToken = payload.refreshToken,
            expiresAtEpochMillis = now + payload.expiresIn * 1000L,
            refreshExpiresAtEpochMillis = now + payload.refreshExpiresIn * 1000L
        )
        payload.accessToken
    }

    private fun isNearExpiry(expiresAtEpochMillis: Long?): Boolean {
        val expiresAt = expiresAtEpochMillis ?: return false
        return expiresAt - nowMillis() <= refreshSkewMillis
    }

    private companion object {
        const val UNAUTHENTICATED = "UNAUTHENTICATED"
    }
}
