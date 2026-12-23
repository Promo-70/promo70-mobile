package com.example.promo70.data.remote.profile

import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.data.remote.auth.MeDto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Perfil del cliente autenticado: `me`, su ficha de partner y sus permisos efectivos.
 */
class KarsysProfileApi(
    private val client: KarsysGraphQlClient = KarsysGraphQlClient()
) {

    suspend fun me(baseUrl: String, accessToken: String): MeDto {
        return client.execute(
            baseUrl = baseUrl,
            query = ME_QUERY,
            accessToken = accessToken,
            deserializer = MeData.serializer()
        ).me
    }

    suspend fun myPartner(baseUrl: String, accessToken: String): MyPartnerDto? {
        return client.execute(
            baseUrl = baseUrl,
            query = MY_PARTNER_QUERY,
            accessToken = accessToken,
            deserializer = MyPartnerData.serializer()
        ).myPartner
    }

    suspend fun updateMyPartner(
        baseUrl: String,
        accessToken: String,
        update: MyPartnerUpdate
    ): MyPartnerDto {
        val vars = buildJsonObject { put("input", update.toInput()) }
        return client.execute(
            baseUrl = baseUrl,
            query = UPDATE_MY_PARTNER_MUTATION,
            variables = vars,
            accessToken = accessToken,
            deserializer = UpdateMyPartnerData.serializer()
        ).updateMyPartner
    }

    suspend fun myPermissions(baseUrl: String, accessToken: String): List<String> {
        return client.execute(
            baseUrl = baseUrl,
            query = MY_PERMISSIONS_QUERY,
            accessToken = accessToken,
            deserializer = MyPermissionsData.serializer()
        ).myPermissions
    }

    private fun MyPartnerUpdate.toInput(): JsonObject = buildJsonObject {
        taxId?.let { put("taxId", it) }
        name?.let { put("name", it) }
        email?.let { put("email", it) }
        phone?.let { put("phone", it) }
        address?.let { put("address", it) }
    }

    companion object {
        private const val PARTNER_FIELDS =
            "id publicId taxId name email phone address partnerType customerCategory acceptsMarketingContact"

        private const val ME_QUERY = """
            query Me {
              me { id username email fullName emailVerified roles partnerId }
            }
        """

        private const val MY_PARTNER_QUERY = """
            query MyPartner {
              myPartner { $PARTNER_FIELDS }
            }
        """

        private const val UPDATE_MY_PARTNER_MUTATION = """
            mutation UpdateMyPartner(${"$"}input: MyPartnerUpdateInput!) {
              updateMyPartner(input: ${"$"}input) { $PARTNER_FIELDS }
            }
        """

        private const val MY_PERMISSIONS_QUERY = """
            query MyPermissions { myPermissions }
        """
    }
}
