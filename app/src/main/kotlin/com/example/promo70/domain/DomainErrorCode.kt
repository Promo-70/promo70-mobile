package com.example.promo70.domain

/**
 * Catálogo único de códigos de error normalizados en formato `ÁREA-NNN`
 * con mensajes homogéneos en español neutro (Manual de Software v1.1, RNF-05).
 */
enum class DomainErrorCode(
    val code: String,
    val defaultMessage: String
) {
    MISSING_LOGIN_CREDENTIALS(
        code = "VAL-001",
        defaultMessage = "Ingresa tu correo/teléfono y contraseña."
    ),
    INVALID_REGISTRATION_FIELDS(
        code = "VAL-002",
        defaultMessage = "Completa todos los campos obligatorios para registrarte (contraseña mín. 8 caracteres)."
    ),
    AUTH_OFFLINE_UNAVAILABLE(
        code = "AUTH-001",
        defaultMessage = "Sin conexión activa. Activa En línea en la barra superior para autenticarte o registrarte."
    ),
    DETERMINANT_VARIANT_REQUIRED(
        code = "CAT-001",
        defaultMessage = "Selecciona la variable técnica determinante para confirmar compatibilidad."
    ),
    SYNC_STOCK_OR_RATE_CONFLICT(
        code = "SE-002",
        defaultMessage = "Variación en stock disponible o en la tasa BCV vigente (48,20 VES / USD)."
    ),
    ASSISTANT_OFFLINE_PAUSED(
        code = "IA-001",
        defaultMessage = "Sin conexión: el asistente IA se pausa, pero la búsqueda por vehículo y código sigue activa."
    ),
    BACKEND_UNAVAILABLE(
        code = "NET-001",
        defaultMessage = "No se pudo contactar con el servidor Karsys. Verifica la URL o la conexión."
    ),
    BACKEND_REQUEST_FAILED(
        code = "SRV-001",
        defaultMessage = "El servidor rechazó la operación solicitada."
    );

    fun formatWithDetail(customMessage: String? = null): String {
        val message = customMessage ?: defaultMessage
        return "[$code] $message"
    }
}
