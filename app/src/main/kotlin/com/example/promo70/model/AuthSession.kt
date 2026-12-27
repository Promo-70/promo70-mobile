package com.example.promo70.model

import kotlinx.serialization.Serializable

/**
 * Modelo inmutable de sesión de usuario persistido de forma cifrada en Jetpack DataStore
 * respaldado por Android Keystore.
 */
@Serializable
data class AuthSession(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val userId: String? = null,
    val expiresAtEpochMillis: Long? = null,
    val customerName: String? = null,
    val accountType: String? = null,
    val documentId: String? = null,
    val email: String? = null,
    val demoProfileKey: String? = null,
    val userNumericId: String? = null,
    val partnerId: String? = null,
    val username: String? = null,
    val refreshExpiresAtEpochMillis: Long? = null
) {
    val isAuthenticated: Boolean
        get() = !accessToken.isNullOrBlank()

    /**
     * Indica si la sesión tiene tokens emitidos por el backend (las sesiones demo locales usan
     * el prefijo [DEMO_ACCESS_TOKEN_PREFIX] y no se pueden refrescar).
     */
    val hasRemoteTokens: Boolean
        get() = !accessToken.isNullOrBlank() &&
            !refreshToken.isNullOrBlank() &&
            !accessToken.startsWith(DEMO_ACCESS_TOKEN_PREFIX)

    companion object {
        const val DEMO_ACCESS_TOKEN_PREFIX = "karsys_jwt_"
    }
}
