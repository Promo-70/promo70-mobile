package com.example.promo70.model

import com.example.promo70.domain.PermissionSet
import kotlinx.serialization.Serializable

/**
 * Resultado del registro: la cuenta queda pendiente de confirmar el correo y no abre sesión.
 */
data class RegistrationOutcome(
    val email: String,
    val verificationSent: Boolean
)

/**
 * Datos del formulario de registro que el backend no recibe en `register` y que se aplican a la
 * ficha de partner con `updateMyPartner` en el primer inicio de sesión.
 */
@Serializable
data class PendingPartnerDetails(
    val email: String,
    val taxId: String
)

/**
 * Perfil del cliente junto con sus permisos y la fecha de la última carga desde el backend.
 * [fromCache] indica que se sirvió la copia local porque no hubo conexión.
 */
data class ProfileSnapshot(
    val profile: CustomerProfile,
    val permissions: PermissionSet,
    val updatedAtEpochMillis: Long,
    val fromCache: Boolean
)

/**
 * Tasa BCV vigente guardada en el dispositivo.
 * [fromCache] indica que se sirvió la copia local porque no hubo conexión.
 */
@Serializable
data class RateSnapshot(
    val rateValue: String,
    val effectiveDate: String,
    val fetchedAtEpochMillis: Long,
    val fromCache: Boolean
)
