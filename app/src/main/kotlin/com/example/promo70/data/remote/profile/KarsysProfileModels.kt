package com.example.promo70.data.remote.profile

import com.example.promo70.data.remote.ScalarString
import com.example.promo70.data.remote.auth.MeDto
import kotlinx.serialization.Serializable

/**
 * Ficha de partner del usuario autenticado (`myPartner`). Solo incluye los campos que el cliente
 * puede ver y editar: nunca crédito, lista de precios ni saldo.
 */
@Serializable
data class MyPartnerDto(
    val id: ScalarString,
    val publicId: String,
    val taxId: String? = null,
    val name: String,
    val email: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val partnerType: String,
    val customerCategory: String? = null,
    val acceptsMarketingContact: Boolean = false
)

/**
 * Cambios de la ficha. Solo se envían los campos no nulos; el backend deja intacto el resto.
 */
data class MyPartnerUpdate(
    val taxId: String? = null,
    val name: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val address: String? = null
)

@Serializable
internal data class MeData(val me: MeDto)

@Serializable
internal data class MyPartnerData(val myPartner: MyPartnerDto?)

@Serializable
internal data class UpdateMyPartnerData(val updateMyPartner: MyPartnerDto)

@Serializable
internal data class MyPermissionsData(val myPermissions: List<String> = emptyList())
