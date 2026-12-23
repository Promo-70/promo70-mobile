package com.example.promo70.data.remote.auth

import com.example.promo70.data.remote.ScalarString
import kotlinx.serialization.Serializable

/**
 * Usuario autenticado (`Me`). `id` es el identificador público UUIDv7 y `partnerId` la ficha
 * de cliente que el backend crea automáticamente para cada usuario.
 */
@Serializable
data class MeDto(
    val id: String,
    val username: String,
    val email: String,
    val fullName: String,
    val emailVerified: Boolean = false,
    val roles: List<String> = emptyList(),
    val partnerId: ScalarString? = null
)

/**
 * Par de tokens emitido por `login` y `refreshToken`. Los vencimientos vienen en segundos.
 */
@Serializable
data class AuthPayloadDto(
    val accessToken: String,
    val expiresIn: Int,
    val refreshToken: String,
    val refreshExpiresIn: Int,
    val user: MeDto
)

/**
 * Resultado de `register`: la cuenta queda pendiente de confirmar el correo y no recibe tokens.
 */
@Serializable
data class RegisterResultDto(
    val user: MeDto,
    val verificationSent: Boolean
)

@Serializable
internal data class LoginData(val login: AuthPayloadDto)

@Serializable
internal data class RegisterData(val register: RegisterResultDto)

@Serializable
internal data class RefreshData(val refreshToken: AuthPayloadDto)

@Serializable
internal data class LogoutData(val logout: Boolean)

@Serializable
internal data class LogoutAllData(val logoutAll: Boolean)

@Serializable
internal data class ResendVerificationData(val resendVerificationEmail: Boolean)

@Serializable
internal data class RequestPasswordResetData(val requestPasswordReset: Boolean)
