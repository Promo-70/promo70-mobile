package com.example.promo70.data.repository

import androidx.datastore.core.DataStore
import com.example.promo70.model.AuthSession
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Contrato de acceso reactivo y transaccional a la sesión del usuario.
 */
interface SessionRepository {
    val sessionFlow: Flow<AuthSession>
    val accessTokenFlow: Flow<String?>
    val isAuthenticatedFlow: Flow<Boolean>

    suspend fun saveSession(session: AuthSession)
    suspend fun updateTokens(
        accessToken: String,
        refreshToken: String? = null,
        expiresAtEpochMillis: Long? = null,
        refreshExpiresAtEpochMillis: Long? = null
    )
    suspend fun clearSession()
}

/**
 * Implementación de [SessionRepository] respaldada por Jetpack DataStore cifrado.
 */
class DataStoreSessionRepository(
    private val dataStore: DataStore<AuthSession>
) : SessionRepository {

    override val sessionFlow: Flow<AuthSession> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(AuthSession())
            } else {
                throw exception
            }
        }

    override val accessTokenFlow: Flow<String?> = sessionFlow
        .map { it.accessToken }
        .distinctUntilChanged()

    override val isAuthenticatedFlow: Flow<Boolean> = sessionFlow
        .map { it.isAuthenticated }
        .distinctUntilChanged()

    override suspend fun saveSession(session: AuthSession) {
        dataStore.updateData { session }
    }

    override suspend fun updateTokens(
        accessToken: String,
        refreshToken: String?,
        expiresAtEpochMillis: Long?,
        refreshExpiresAtEpochMillis: Long?
    ) {
        dataStore.updateData { current ->
            current.copy(
                accessToken = accessToken,
                refreshToken = refreshToken ?: current.refreshToken,
                expiresAtEpochMillis = expiresAtEpochMillis ?: current.expiresAtEpochMillis,
                refreshExpiresAtEpochMillis = refreshExpiresAtEpochMillis ?: current.refreshExpiresAtEpochMillis
            )
        }
    }

    override suspend fun clearSession() {
        dataStore.updateData { AuthSession() }
    }
}
