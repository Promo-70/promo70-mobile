package com.example.promo70.data.remote.auth

import com.example.promo70.data.remote.KarsysGraphQlClient
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Operaciones de autenticación del backend Karsys (registro, inicio de sesión, rotación de
 * refresh tokens, cierre de sesión y recuperación de contraseña).
 */
class KarsysAuthApi(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun login(baseUrl: String, login: String, password: String): AuthPayloadDto {
        val vars = buildJsonObject {
            put("input", buildJsonObject {
                put("login", login.trim())
                put("password", password)
                put("client", CLIENT_MOBILE)
            })
        }
        return client.execute(baseUrl, LOGIN_MUTATION, vars, deserializer = LoginData.serializer()).login
    }

    suspend fun register(
        baseUrl: String,
        username: String,
        email: String,
        fullName: String,
        password: String
    ): RegisterResultDto {
        val vars = buildJsonObject {
            put("input", buildJsonObject {
                put("username", username.trim().lowercase())
                put("email", email.trim().lowercase())
                put("fullName", fullName.trim())
                put("password", password)
            })
        }
        return client.execute(baseUrl, REGISTER_MUTATION, vars, deserializer = RegisterData.serializer()).register
    }

    suspend fun refresh(baseUrl: String, refreshToken: String): AuthPayloadDto {
        val vars = buildJsonObject { put("token", refreshToken) }
        return client.execute(baseUrl, REFRESH_MUTATION, vars, deserializer = RefreshData.serializer()).refreshToken
    }

    suspend fun logout(baseUrl: String, accessToken: String, refreshToken: String): Boolean {
        val vars = buildJsonObject { put("refreshToken", refreshToken) }
        return client.execute(
            baseUrl,
            LOGOUT_MUTATION,
            vars,
            accessToken = accessToken,
            deserializer = LogoutData.serializer()
        ).logout
    }

    suspend fun logoutAll(baseUrl: String, accessToken: String): Boolean {
        return client.execute(
            baseUrl,
            LOGOUT_ALL_MUTATION,
            accessToken = accessToken,
            deserializer = LogoutAllData.serializer()
        ).logoutAll
    }

    suspend fun resendVerificationEmail(baseUrl: String, email: String): Boolean {
        val vars = buildJsonObject { put("email", email.trim().lowercase()) }
        return client.execute(
            baseUrl,
            RESEND_VERIFICATION_MUTATION,
            vars,
            deserializer = ResendVerificationData.serializer()
        ).resendVerificationEmail
    }

    suspend fun requestPasswordReset(baseUrl: String, email: String): Boolean {
        val vars = buildJsonObject { put("email", email.trim().lowercase()) }
        return client.execute(
            baseUrl,
            REQUEST_PASSWORD_RESET_MUTATION,
            vars,
            deserializer = RequestPasswordResetData.serializer()
        ).requestPasswordReset
    }

    companion object {
        const val CLIENT_MOBILE = "MOBILE"

        private const val ME_FIELDS = "id username email fullName emailVerified roles partnerId"

        private const val AUTH_PAYLOAD_FIELDS =
            "accessToken expiresIn refreshToken refreshExpiresIn user { $ME_FIELDS }"

        private const val LOGIN_MUTATION = """
            mutation Login(${"$"}input: LoginInput!) {
              login(input: ${"$"}input) { $AUTH_PAYLOAD_FIELDS }
            }
        """

        private const val REGISTER_MUTATION = """
            mutation Register(${"$"}input: RegisterInput!) {
              register(input: ${"$"}input) { verificationSent user { $ME_FIELDS } }
            }
        """

        private const val REFRESH_MUTATION = """
            mutation RefreshToken(${"$"}token: String!) {
              refreshToken(token: ${"$"}token) { $AUTH_PAYLOAD_FIELDS }
            }
        """

        private const val LOGOUT_MUTATION = """
            mutation Logout(${"$"}refreshToken: String!) {
              logout(refreshToken: ${"$"}refreshToken)
            }
        """

        private const val LOGOUT_ALL_MUTATION = """
            mutation LogoutAll { logoutAll }
        """

        private const val RESEND_VERIFICATION_MUTATION = """
            mutation ResendVerificationEmail(${"$"}email: String!) {
              resendVerificationEmail(email: ${"$"}email)
            }
        """

        private const val REQUEST_PASSWORD_RESET_MUTATION = """
            mutation RequestPasswordReset(${"$"}email: String!) {
              requestPasswordReset(email: ${"$"}email)
            }
        """
    }
}
